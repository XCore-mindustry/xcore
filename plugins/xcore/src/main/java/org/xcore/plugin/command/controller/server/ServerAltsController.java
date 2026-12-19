package org.xcore.plugin.command.controller.server;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotation.specifier.Greedy;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.CommandDescription;
import org.incendo.cloud.annotations.Default;
import org.incendo.cloud.annotations.Flag;
import org.xcore.cloud.mindustry.selector.annotation.DenySelectors;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudServerController;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.security.alts.AltLookupService;
import org.xcore.plugin.security.alts.AltMark;
import org.xcore.plugin.security.alts.AltsFormat;
import org.xcore.plugin.security.alts.AltsReport;
import org.xcore.plugin.security.alts.AltsSettings;
import org.xcore.plugin.security.alts.AltsStore;
import org.xcore.plugin.security.alts.ConnectionRepository;
import org.xcore.plugin.security.alts.IdentityKeys;
import org.xcore.plugin.service.FindService;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

/** The console's side of the alts ledger: lookups, staff marks and the calibration report. */
@Singleton
@RequiredArgsConstructor
public class ServerAltsController implements CloudServerController {
    private final AltsSettings settings;
    private final AltLookupService lookup;
    private final AltsStore store;
    private final AltsReport report;
    private final ConnectionRepository connections;
    private final IdentityKeys keys;
    private final FindService find;
    private final Async async;

    @DenySelectors
    @Command("alts <target>")
    @CommandDescription("Lists the accounts linked to a player by device, address or Discord. Every lookup is logged.")
    public void alts(XCoreSender sender,
                     @Argument(value = "target", description = "Player Name/@Username/#ID/UUID") String target,
                     @Flag(value = "all", description = "Also show weak (same subnet) links") boolean all) {
        if (!enabled()) return;
        String actor = sender.actor().auditName();
        async.onMain(find.resolvePlayerDataAsync(target), (subject, error) -> {
            if (error != null || subject == null) {
                Log.info(error != null ? "Alts: the lookup of '" + target + "' failed" : "Player '" + target + "' not found");
                return;
            }
            async.supply(() -> lookup.lookup(subject, all,
                            new AltLookupService.Viewer("console", actor, null, "console", null),
                            settings.server(), Instant.now()))
                    .thenMain((result, failure) -> {
                        if (failure != null) {
                            Log.err("Alts: the lookup failed", failure);
                            return;
                        }
                        AltsFormat.console(result, Instant.now()).forEach(Log::info);
                    });
        });
    }

    @DenySelectors
    @Command("alts-mark <first> <second> <kind> [reason]")
    @CommandDescription("Marks two accounts as one person (confirm), as unrelated (dismiss), or removes the mark (clear).")
    public void mark(XCoreSender sender,
                     @Argument(value = "first", description = "Player #ID/UUID/@Username") String first,
                     @Argument(value = "second", description = "Player #ID/UUID/@Username") String second,
                     @Argument(value = "kind", description = "confirm, dismiss or clear") String kind,
                     @Argument(value = "reason", description = "Why") @Greedy String reason) {
        if (!enabled()) return;
        AltMark.Kind parsed = switch (kind.toLowerCase()) {
            case "confirm", "confirmed" -> AltMark.Kind.CONFIRMED;
            case "dismiss", "dismissed" -> AltMark.Kind.DISMISSED;
            case "clear" -> null;
            default -> {
                Log.info("Usage: alts-mark <first> <second> confirm|dismiss|clear [reason]");
                yield null;
            }
        };
        if (parsed == null && !"clear".equalsIgnoreCase(kind)) return;
        String actor = sender.actor().auditName();
        CompletableFuture<PlayerData> a = find.resolvePlayerDataAsync(first).toCompletableFuture();
        CompletableFuture<PlayerData> b = find.resolvePlayerDataAsync(second).toCompletableFuture();
        async.onMain(a.thenCombine(b, (x, y) -> new PlayerData[]{x, y}), (pair, error) -> {
            if (error != null || pair[0] == null || pair[1] == null || pair[0].uuid.equals(pair[1].uuid)) {
                Log.info("Alts: give two different players that exist");
                return;
            }
            String low = pair[0].uuid;
            String high = pair[1].uuid;
            async.supply(() -> {
                if (parsed == null) return store.unmark(low, high);
                store.mark(low, high, parsed, actor, reason, Instant.now());
                return true;
            }).thenMain((done, failure) -> {
                if (failure != null) {
                    Log.err("Alts: the mark was not saved", failure);
                } else {
                    Log.info("Alts: @ #@ and #@", parsed == null ? (done ? "cleared the mark of" : "no mark on")
                            : parsed.key, pair[0].pid, pair[1].pid);
                }
            });
        });
    }

    @Command("alts-report [days]")
    @CommandDescription("Shows what the alts ledger links and would do under enforce, to pick a mode.")
    public void report(XCoreSender sender,
                       @Argument(value = "days", description = "Period in days") @Default("30") int days) {
        int period = Math.clamp(days, 1, 365);
        async.supply(() -> report.build(period, Instant.now())).thenMain((lines, error) -> {
            if (error != null) {
                Log.err("Alts: the report failed", error);
                return;
            }
            lines.forEach(Log::info);
        });
    }

    @Command("alts-status")
    @CommandDescription("Shows whether the alts ledger runs on this server and how.")
    public void status(XCoreSender sender) {
        var config = settings.config();
        Log.info("Alts: @, mode @, enforce @, key @, retention @ day(s), shared address limit @, new account < @ min",
                settings.enabled() ? "on" : "off" + (config.enabled ? (keys.available() ? " (disabled at run time)" : " (no key)") : ""),
                config.mode().key, settings.enforceAllowed() ? "allowed" : "disabled", keys.available() ? keys.kid() : "-",
                config.retentionDays, config.sharedIpAccounts, config.newAccountMinutes);
        async.supply(connections::count).thenMain((count, error) -> {
            if (error == null) Log.info("Alts: @ connection record(s)", count);
        });
    }

    private boolean enabled() {
        if (settings.enabled()) return true;
        Log.info("The alts ledger is off on this server: see alts-status.");
        return false;
    }
}
