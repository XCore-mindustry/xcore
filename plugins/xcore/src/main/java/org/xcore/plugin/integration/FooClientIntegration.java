package org.xcore.plugin.integration;

import io.avaje.inject.PreDestroy;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.plugin.startup.ShutdownOrder;
import arc.struct.IntMap;
import arc.util.Ratekeeper;
import arc.util.serialization.Jval;
import io.avaje.inject.PostConstruct;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Call;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import org.xcore.cloud.mindustry.MindustryCloudCommand;
import org.xcore.cloud.mindustry.MindustrySender;
import org.xcore.plugin.cloud.CloudService;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.service.SecurityService;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server-side integration with Foo's Client protocol (and compatible client mods).
 * <p>
 * Handles the {@code fooCheck} handshake, enables client transmission forwarding (team pings/chat),
 * and dynamically synchronizes the server's command list (with exact Cloud and legacy parameter signatures)
 * to client-side autocompletion via {@code commandList}.
 */
@Singleton
@RequiredArgsConstructor
public class FooClientIntegration {
    private final EventSubscriptions subscriptions = new EventSubscriptions();

    public static final String PROTOCOL_VERSION = "2.0";

    // Positions in the client's Packets.registeredTransmissionTypes.
    private static final int BUILD_QUEUE = 3;
    private static final int SIGNATURE = 7;
    private static final int SYNCER = 11;
    // Sequence count, sequence number, expiration time and transmission id come before the type.
    private static final int TYPE_OFFSET = Integer.BYTES * 2 + Long.BYTES * 2;
    // Base64 of the first 30 bytes, which hold the whole header.
    private static final int HEADER_CHARS = 40;

    private final CloudService cloudService;
    private final SecurityService security;
    private final IntMap<Ratekeeper> playerTransmissions = new IntMap<>();

    @PostConstruct
    public void init() {
        if (Vars.netServer == null) return;

        Vars.netServer.addPacketHandler("fooCheck", (player, content) -> {
            if (player == null || player.con == null) return;
            PLog.info("Player @ (@) synced with Foo's Client protocol", player.plainName(), player.uuid());

            Call.clientPacketReliable(player.con, "fooCheck", PROTOCOL_VERSION);
            Call.clientPacketReliable(player.con, "fooTransmissionEnabled", "true");
            syncCommands(player);
        });

        Vars.netServer.addPacketHandler("fooTransmission", (player, content) -> {
            if (player == null || player.con == null || content == null) return;

            Ratekeeper rate = playerTransmissions.get(player.id);
            if (rate == null) {
                rate = new Ratekeeper();
                playerTransmissions.put(player.id, rate);
            }

            // Cap at 20 packets/sec per player to prevent client flood attacks
            if (!rate.allow(1000, 20)) {
                return;
            }

            if (mayCarryMessage(content) && security.checkAndNotifyMuted(player)) return;

            String payload = player.id + " " + content;
            if (Groups.player != null) {
                for (Player other : Groups.player) {
                    if (other != player && other.con != null) {
                        Call.clientPacketReliable(other.con, "fooTransmission", payload);
                    }
                }
            }
        });

        subscriptions.on(EventType.PlayerLeave.class, event -> {
            if (event.player != null) {
                playerTransmissions.remove(event.player.id);
            }
        });
    }

    /**
     * Whether a transmission can hold a chat message, private message or picture. Building together keeps
     * working for a muted player, and a type this server does not know counts as a message.
     */
    static boolean mayCarryMessage(String content) {
        if (content.length() < HEADER_CHARS) return true;
        try {
            byte[] header = Base64.getDecoder().decode(content.substring(0, HEADER_CHARS));
            return switch (ByteBuffer.wrap(header).getInt(TYPE_OFFSET)) {
                case BUILD_QUEUE, SIGNATURE, SYNCER -> false;
                default -> true;
            };
        } catch (IllegalArgumentException | IndexOutOfBoundsException malformed) {
            return true;
        }
    }

    /**
     * Serializes and dispatches the command registry to the player's client via {@code commandList}.
     */
    public void syncCommands(Player player) {
        if (player == null || player.con == null) return;
        String json = buildCommandListJson(player);
        Call.clientPacketReliable(player.con, "commandList", json);
    }

    /**
     * Builds the JSON command payload parsed by Foo's Client {@code CommandCompletion}:
     * <pre>{@code
     * {
     *   "prefix": "/",
     *   "commands": {
     *     "help": "[page]",
     *     "profile": "[player]",
     *     "settings": ""
     *   }
     * }
     * }</pre>
     */
    public String buildCommandListJson(Player player) {
        Map<String, String> commands = collectCommands(player);

        String prefix = (Vars.netServer != null && Vars.netServer.clientCommands != null)
                ? Vars.netServer.clientCommands.getPrefix()
                : "/";
        if (prefix == null || prefix.isEmpty()) {
            prefix = "/";
        }

        Jval json = Jval.newObject();
        json.add("prefix", prefix);

        Jval cmdObj = Jval.newObject();
        commands.forEach(cmdObj::add);
        json.add("commands", cmdObj);

        return json.toString(Jval.Jformat.plain);
    }

    Map<String, String> collectCommands(Player player) {
        Map<String, String> commands = new LinkedHashMap<>();

        if (cloudService.getClientManager() != null) {
            MindustrySender rawSender = player != null
                    ? new MindustrySender.PlayerSender(player)
                    : new MindustrySender.ConsoleSender();
            XCoreSender sender = cloudService.getClientManager().senderMapper().map(rawSender);

            var helpHandler = cloudService.getHelpHandler();
            if (helpHandler != null) {
                var rootIndex = helpHandler.queryRootIndex(sender);
                if (rootIndex != null && rootIndex.entries() != null) {
                    for (var entry : rootIndex.entries()) {
                        if (cloudService.isCommandDisabled(entry.command())) {
                            continue;
                        }

                        var root = entry.command().rootComponent();
                        String rootName = root.name();
                        String syntax = entry.syntax();
                        String params = extractParams(rootName, syntax);

                        commands.merge(rootName, params, this::mergeParams);
                        for (String alias : root.aliases()) {
                            commands.merge(alias, params, this::mergeParams);
                        }
                    }
                }
            }
        }

        // Add legacy Mindustry commands (excluding Cloud bridge wrappers and disabled commands)
        if (Vars.netServer != null && Vars.netServer.clientCommands != null) {
            for (var cmd : Vars.netServer.clientCommands.getCommandList()) {
                if (cmd instanceof MindustryCloudCommand) continue;
                if (cloudService.isCommandDisabled(cmd.text)) continue;

                String params = cmd.paramText != null ? cmd.paramText.trim() : "";
                commands.putIfAbsent(cmd.text, params);
            }
        }

        return commands;
    }

    private String extractParams(String rootName, String syntax) {
        if (syntax == null || syntax.isBlank()) return "";
        syntax = syntax.trim();
        if (syntax.startsWith("/")) syntax = syntax.substring(1).trim();
        if (syntax.startsWith(rootName)) {
            return syntax.substring(rootName.length()).trim();
        }
        return syntax;
    }

    private String mergeParams(String existing, String candidate) {
        if (existing == null || existing.isEmpty()) return candidate;
        if (existing.equals("[args...]") && candidate != null && !candidate.isEmpty()) return candidate;
        return existing;
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void shutdownEventSubscriptions() {
        subscriptions.close();
    }
}
