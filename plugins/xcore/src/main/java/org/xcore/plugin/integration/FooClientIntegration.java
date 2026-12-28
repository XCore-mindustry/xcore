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
    private static final int MESSAGE = 6;
    private static final int SIGNATURE = 7;
    private static final int CLIENT_MESSAGE = 9;
    private static final int IMAGE = 10;
    private static final int SYNCER = 11;
    private static final int SCHEMATIC = 12;
    // The header: sequence count, sequence number, expiration time, transmission id, type.
    private static final int SEQUENCE_NUMBER_OFFSET = Integer.BYTES;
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

            if (isStoppedByMute(player, content)) return;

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
     * Whether the player is muted and the transmission can hold a message. Building together keeps working,
     * and a type this server does not know counts as a message.
     * <p>
     * The player is told once per message they sent. The client sends encrypted data by itself, to answer
     * others and to keep a connection open, so that is dropped without a word.
     */
    private boolean isStoppedByMute(Player player, String content) {
        ByteBuffer header = readHeader(content);
        if (header == null) return security.isMuted(player);
        return switch (header.getInt(TYPE_OFFSET)) {
            case BUILD_QUEUE, SIGNATURE, SYNCER -> false;
            case MESSAGE, CLIENT_MESSAGE, IMAGE, SCHEMATIC -> header.getInt(SEQUENCE_NUMBER_OFFSET) == 0
                    ? security.checkAndNotifyMuted(player)
                    : security.isMuted(player);
            default -> security.isMuted(player);
        };
    }

    private static ByteBuffer readHeader(String content) {
        if (content.length() < HEADER_CHARS) return null;
        try {
            var header = ByteBuffer.wrap(Base64.getDecoder().decode(content.substring(0, HEADER_CHARS)));
            return header.remaining() < TYPE_OFFSET + Integer.BYTES ? null : header;
        } catch (IllegalArgumentException malformed) {
            return null;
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
