package org.xcore.plugin.security.ingress;

import arc.Events;
import arc.struct.Seq;
import arc.util.Reflect;
import com.ospx.flubundle.Bundle;
import mindustry.Vars;
import mindustry.core.NetServer;
import mindustry.core.Version;
import mindustry.game.EventType.ConnectPacketEvent;
import mindustry.game.EventType.PlayerConnect;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.mod.Mods;
import mindustry.net.Administration;
import mindustry.net.Administration.Config;
import mindustry.net.NetConnection;
import mindustry.net.Packets.ConnectPacket;
import mindustry.net.Packets.KickReason;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.GameThread;
import org.xcore.plugin.concurrent.RealStorageExecutor;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.event.net.connect.ConnectionAccessHandler;
import org.xcore.plugin.metrics.MetricsService;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.enums.Feature;
import org.xcore.plugin.security.alts.AltsGuard;
import org.xcore.plugin.security.ingress.checks.BanCheck;
import org.xcore.plugin.security.ingress.checks.BasicValidationCheck;
import org.xcore.plugin.security.ingress.checks.DuplicateCheck;
import org.xcore.plugin.security.ingress.checks.KickTimeoutCheck;
import org.xcore.plugin.security.ingress.checks.ModCompatibilityCheck;
import org.xcore.plugin.security.ingress.checks.NameValidationCheck;
import org.xcore.plugin.security.ingress.checks.PlayerLimitCheck;
import org.xcore.plugin.security.ingress.checks.VersionCheck;
import org.xcore.plugin.security.ingress.checks.WhitelistCheck;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockNet;
import org.xcore.testkit.fixtures.MockNetConnection;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * Random joins against Mindustry's own handler and the real checks. Left out of the comparison are the
 * two cases without one right answer: two slow checks that refuse at once, where the faster one speaks,
 * and an expired ban still on Mindustry's own list, which used to fail the first attempt.
 */
@Timeout(120)
class ConnectScreeningComparisonTest {

    private static final int JOINS = 800;
    private static final int CROWDS = 60;

    @ParameterizedTest(name = "seed {0}")
    @ValueSource(longs = {1, 2, 3, 4})
    @DisplayName("one join after another, every player gets the decision and the text of the checks on the game thread")
    void sameDecisions(long seed) throws Exception {
        List<String> onTheGameThread;
        try (var server = new Server(seed, false, 600)) {
            onTheGameThread = server.playJoins();
        }
        List<String> beside;
        try (var server = new Server(seed, true, 600)) {
            beside = server.playJoins();
        }
        for (int i = 0; i < onTheGameThread.size(); i++) {
            assertThat(beside.get(i)).as("after %s", i == 0 ? "the start" : beside.get(i - 1)).isEqualTo(onTheGameThread.get(i));
        }
        assertThat(beside).hasSameSizeAs(onTheGameThread);

        String all = String.join("\n", onTheGameThread);
        assertThat(all).contains("joined", "tempban-content", "ban-content", "kick-recently-kicked", "playerLimit",
                "idInUse", "nameInUse", "nameEmpty", "kick-pirated-game", "clientOutdated", "Incompatible mods",
                "bad address", "closed", "reason=flagged");
    }

    @ParameterizedTest(name = "seed {0}")
    @ValueSource(longs = {1, 2, 3, 4})
    @DisplayName("many at once, with bans, kicks and disconnects meanwhile: nobody banned gets in, nobody else is left out")
    void crowds(long seed) throws Exception {
        for (int i = 0; i < CROWDS; i++) {
            try (var server = new Server(seed * 1_000 + i, true, 20_000)) {
                server.playCrowd();
            }
        }
    }

    /** A server whose state and players follow from the seed alone. */
    private static final class Server implements AutoCloseable {
        private static final AccessResult ALLOWED = AccessResult.Allowed.INSTANCE;
        private static final Instant ENDED = Instant.parse("2020-01-01T00:00:00Z");
        private static final Instant FAR = Instant.parse("2100-01-01T00:00:00Z");
        private static final List<String> NAMES = List.of("Player", " [red]Player[] ", "Player\u0000 two", "valve", "",
                "[]", "Anuke", "a name that is much longer than the forty bytes Mindustry leaves a player");

        private final Random random;
        private final Mods previousMods = Vars.mods;
        private final String previousType = Version.type;
        private final int previousBuild = Version.build;
        private final HeadlessWorld world;
        private final TomlXcoreConfig config = new TomlXcoreConfig();
        private final StorageExecutor storage = RealStorageExecutor.create();
        private final LinkedBlockingQueue<Runnable> posted = new LinkedBlockingQueue<>();
        private final IngressService ingress;
        private final ConnectScreening screening;
        private final BanStore bans = new BanStore();
        private final OtherPlugin guard = new OtherPlugin(-85);
        private final OtherPlugin reputation = new OtherPlugin(10);
        private final List<String> recorded = new CopyOnWriteArrayList<>();
        private final Map<String, BanData> flagged = new ConcurrentHashMap<>();
        private final List<Connection> online = new ArrayList<>();
        private final List<BanData> holding = new ArrayList<>();
        private int hangs = 1;

        private Server(long seed, boolean beside, int budgetMillis) {
            random = new Random(seed);
            GameThread.setGameThreadOverride(Thread.currentThread());
            world = HeadlessWorld.create(10, 10);
            Vars.mods = mock(Mods.class, withSettings().stubOnly());
            when(Vars.mods.getIncompatibility(any())).thenReturn(new Seq<>());
            Version.type = "official";
            Version.build = 160;
            Vars.netServer = new NetServer() {
                @Override
                public void sendWorldAndAssets(Player player) {
                }
            };
            Config.strict.set(true);
            Config.uuidChangeLimit.set(1_000_000);
            admins().setPlayerLimit(0); // the plugin has a limit of its own
            config.server.ingressHandshakeBudgetMillis = budgetMillis;
            config.server.ingressFailureMode = seed % 2 == 0 ? "open" : "closed";

            var altsGuard = mock(AltsGuard.class, withSettings().stubOnly());
            when(altsGuard.enforcing()).thenReturn(true);
            when(altsGuard.heldBy(any(), any())).thenAnswer(call -> flagged.get(call.<String>getArgument(0)));
            doAnswer(call -> recorded.add(call.getArgument(0) + " " + call.getArgument(2)))
                    .when(altsGuard).recordRefused(any(), any(), any(), any());
            var async = new Async(storage, posted::add);
            var bundle = plainBundle();
            ingress = new IngressService(List.of(new BasicValidationCheck(), new VersionCheck(),
                    new NameValidationCheck(bundle), new DuplicateCheck(), new KickTimeoutCheck(bundle),
                    new PlayerLimitCheck(config), new WhitelistCheck(), new ModCompatibilityCheck(), guard, reputation,
                    new BanCheck(bans.repository(), bundle, new TomlSecretsConfig(), async, altsGuard, config)),
                    mock(MetricsService.class, withSettings().stubOnly()), config);
            screening = new ConnectScreening(ingress, async, config);
            var access = new ConnectionAccessHandler(screening);
            Events.clear();
            Events.on(ConnectPacketEvent.class, e -> access.allow(e.connection, e.packet));
            if (beside) screening.install();
        }

        @Override
        public void close() {
            bans.release();
            ingress.shutdown();
            storage.shutdown();
            Events.clear();
            Vars.mods = previousMods;
            Version.type = previousType;
            Version.build = previousBuild;
            world.close();
            GameThread.setGameThreadOverride(null);
        }

        // One after another

        private List<String> playJoins() throws Exception {
            var log = new ArrayList<String>();
            for (int i = 0; i < JOINS; i++) {
                for (int changes = random.nextInt(3); changes > 0; changes--) change();
                log.add(i + ": " + join() + state());
            }
            storage.shutdown();
            Collections.sort(recorded);
            log.addAll(recorded);
            return log;
        }

        private String join() throws Exception {
            var con = new Connection(address());
            var packet = packet(account());
            String uuid = String.valueOf(packet.uuid);
            var ban = bans.lookup(uuid, con.address);
            while (ban != null && ban.expired() && inRegistry(uuid, con.address)) {
                bans.rows.remove(ban);
                ban = bans.lookup(uuid, con.address);
            }

            bans.fault = random.nextInt(10) > 0 ? "none" : List.of("throws", "dies", "slow", "hangs").get(random.nextInt(4));
            if (bans.fault.equals("hangs") && hangs-- <= 0) bans.fault = "none";
            guard.answer = answer(12);
            boolean known = ban != null || inRegistry(uuid, con.address)
                    || flagged.containsKey(uuid);
            var asked = bans.asked = new CompletableFuture<>();
            var verdict = answer(5);
            reputation.answer = known || !bans.fault.equals("none") && !bans.fault.equals("slow") ? () -> ALLOWED : () -> {
                asked.join(); // or the ban lookup of this join might see the bans of the next one
                return verdict.get();
            };

            guard.calls = 0;
            int limit = Groups.player.size();
            receive(con, packet);
            settle();
            // Mindustry leaves a banned address that got past the lookup without an answer.
            if (con.answer().equals("nothing")) con.kick(KickReason.banned);
            String answer = con.answer();
            if (random.nextInt(20) == 0) {
                reputation.answer = () -> ALLOWED; // whether that account is banned is not known here
                receive(con, packet(account()));
                settle();
                answer += ", again: " + con.answer();
            }
            if (con.answer().equals("joined")) {
                online.add(con);
                if (random.nextInt(5) > 0) con.player.add();
            } else {
                net().unregister(con);
            }
            return packet.uuid + " " + con.address + " '" + packet.name + "' of " + limit + " -> " + answer
                    + (con.player == null ? "" : " as " + con.player.name) + ", guard asked " + guard.calls;
        }

        private void change() {
            String account = account();
            String address = address();
            switch (random.nextInt(16)) {
                case 0 -> bans.rows.add(ban(account, null, FAR));
                case 1 -> bans.rows.add(ban("someone else", address, null));
                case 2 -> bans.rows.add(ban(account, address, ENDED));
                case 3, 4, 5 -> {
                    if (!bans.rows.isEmpty()) bans.rows.remove(random.nextInt(bans.rows.size()));
                }
                case 6 -> admins().banPlayerID(account);
                case 7 -> admins().banPlayerIP(address);
                case 8 -> admins().addSubnetBan("10.0." + random.nextInt(4) + ".");
                case 9, 10 -> {
                    for (int i = 0; i < 12; i++) admins().unbanPlayerID("u" + i);
                    for (String ip : List.copyOf(admins().bannedIPs.list())) admins().unbanPlayerIP(ip);
                    for (String ip : List.copyOf(admins().subnetBans.list())) admins().removeSubnetBan(ip);
                }
                case 11 -> admins().handleKicked(account, address, 3_600_000);
                case 12 -> clearKicks();
                case 13 -> config.server.playerLimit = random.nextInt(3) == 0 ? 1 + random.nextInt(6) : 0;
                case 14 -> {
                    if (flagged.remove(account) == null) flagged.put(account, ban(account, null, FAR, "flagged"));
                }
                default -> leave();
            }
            if (online.size() > 8) leave();
        }

        private void clearKicks() {
            admins().kickedIPs.clear();
            for (int i = 0; i < 12; i++) admins().getInfo("u" + i).lastKicked = 0;
        }

        private void leave() {
            if (online.isEmpty()) return;
            var con = online.remove(random.nextInt(online.size()));
            con.close();
            con.player.remove();
            net().unregister(con);
        }

        private Supplier<AccessResult> answer(int oneIn) {
            if (random.nextInt(oneIn) > 0) return () -> ALLOWED;
            return switch (random.nextInt(3)) {
                case 0 -> () -> new AccessResult.Denied("bad address", false, 0);
                case 1 -> () -> new AccessResult.Denied("wave", true, 0);
                default -> () -> {
                    throw new IllegalStateException("broken");
                };
            };
        }

        private String state() {
            var kicked = new TreeSet<String>();
            for (var kick : admins().kickedIPs) kicked.add(kick.key);
            var names = new TreeSet<String>();
            for (Player player : Groups.player) names.add(player.uuid());
            return " | in " + names + " kicked " + kicked + " banned " + new TreeSet<>(admins().bannedIPs.list())
                    + " rows " + bans.rows.stream().map(ban -> ban.uuid + "/" + ban.ip).collect(Collectors.joining(" "));
        }

        // Many at once

        private void playCrowd() throws Exception {
            for (int i = 0; i < 8; i++) change();
            for (int i = 0; i < 4; i++) bans.rows.add(0, ban(account(), address(), ENDED));
            config.server.ingressFailureMode = "closed";
            config.server.playerLimit = random.nextInt(3) == 0 ? 1 + random.nextInt(8) : 0;
            clearKicks();
            guard.answer = () -> ALLOWED;
            reputation.answer = () -> ALLOWED;
            bans.holding = true;
            var wrongly = new ArrayList<String>();
            Events.on(PlayerConnect.class, e -> {
                String why = refusal(e.player);
                if (why != null) wrongly.add(e.player.uuid() + " is in, but " + why);
                if (random.nextBoolean()) e.player.add(); // the others are still loading the world
            });

            holding.addAll(bans.rows.stream().filter(ban -> !ban.expired()).toList());
            var crowd = new ArrayList<Connection>();
            Set<String> touched = new HashSet<>();
            boolean allBeside = true;
            int left = 1 + random.nextInt(random.nextInt(3) == 0 ? 45 : 12);
            while (left > 0) {
                switch (random.nextInt(14)) {
                    case 0, 1, 2, 3, 4, 5 -> {
                        left--;
                        String account = random.nextInt(4) == 0 ? account() : "new" + left;
                        var con = new Connection(random.nextInt(4) == 0 ? address() : "10.1.0." + left);
                        if (account.startsWith("u")) touched.add(account);
                        con.account = account;
                        crowd.add(con);
                        var packet = packet(account);
                        packet.name = "Player " + left;
                        packet.versionType = Version.type;
                        packet.version = Version.build;
                        packet.mods = new Seq<>();
                        packet.uuid = account;
                        packet.usid = "usid-" + account;
                        // Who has no place is checked on the spot: this thread cannot answer then.
                        bans.holding = enabled() && held().size() < ConnectScreening.MAX_HELD;
                        allBeside &= bans.holding;
                        con.listed = inRegistry(account, con.address);
                        receive(con, packet);
                        bans.holding = enabled();
                    }
                    case 6 -> banNow(crowd, touched);
                    case 7 -> {
                        var con = pick(crowd);
                        if (con != null) {
                            touched.add(con.account);
                            admins().handleKicked(con.account, con.address, 3_600_000);
                            crowd.stream().filter(c -> c.address.equals(con.address)).forEach(c -> touched.add(c.account));
                        }
                    }
                    case 8 -> {
                        var con = pick(crowd);
                        if (con != null && con.player == null) {
                            touched.add(con.account);
                            con.gone = true;
                            con.close();
                        }
                    }
                    case 9 -> {
                        var con = pick(crowd);
                        if (con != null && held().containsKey(con)) {
                            touched.add(con.account);
                            con.gone = true;
                            receive(con, packet("second"));
                        }
                    }
                    case 10 -> {
                        if (random.nextInt(4) == 0) {
                            if (!config.runtime.disabledFeatures.remove(Feature.BACKGROUND_JOIN_CHECKS.key()))
                                config.runtime.disabledFeatures.add(Feature.BACKGROUND_JOIN_CHECKS.key());
                            bans.holding = enabled();
                            allBeside = false;
                        }
                    }
                    case 11, 12 -> bans.releaseOne(random);
                    default -> drain();
                }
            }
            bans.release();
            settle();

            assertThat(wrongly).isEmpty();
            assertThat(bans.rows).as("no ban that holds is ever deleted").containsAll(holding);
            for (var con : crowd) {
                if (con.gone) assertThat(con.player).as("%s left or asked twice", con.account).isNull();
                var ban = bans.lookup(con.account, con.address);
                boolean banned = ban != null && !ban.expired();
                if (banned) assertThat(con.answer()).as("%s is banned", con.account).isNotEqualTo("joined");
                // On the spot, Mindustry itself leaves an address on its list without an answer.
                if (!con.gone && (allBeside || !con.listed)) assertThat(con.answer()).as(con.account).isNotIn("nothing", "closed");
                if (config.server.playerLimit == 0 && !touched.contains(con.account) && !con.listed
                        && ban == null && con.address.startsWith("10.1.")) {
                    assertThat(con.answer()).as(con.account).isEqualTo("joined");
                }
            }
        }

        /** Stored first and then told to the servers, like every ban, or made in Mindustry's own list. */
        private void banNow(List<Connection> crowd, Set<String> touched) {
            var con = pick(crowd);
            if (con == null) return;
            boolean account = random.nextBoolean();
            crowd.stream().filter(c -> c.address.equals(con.address)).forEach(c -> touched.add(c.account));
            touched.add(con.account);
            switch (random.nextInt(3)) {
                case 0 -> {
                    if (account) admins().banPlayerID(con.account);
                    else admins().banPlayerIP(con.address);
                }
                case 1 -> admins().addSubnetBan(con.address);
                default -> {
                    var ban = account ? ban(con.account, null, FAR) : ban("someone else", con.address, null);
                    bans.rows.add(ban);
                    holding.add(ban);
                    screening.kickBanned(account ? con.account : "someone else", account ? null : con.address);
                }
            }
            for (var each : crowd) each.listed |= inRegistry(each.account, each.address);
        }

        /** Why this player must not be here. Asked at the moment Mindustry lets them in. */
        private String refusal(Player player) {
            String account = player.uuid();
            var ban = bans.lookup(account, player.con.address);
            if (ban != null && !ban.expired()) return "banned";
            if (inRegistry(account, player.con.address)) return "on Mindustry's list";
            if (admins().getKickTime(account, player.con.address) > System.currentTimeMillis()) return "kicked";
            if (config.server.playerLimit > 0 && Groups.player.size() >= config.server.playerLimit) return "the server is full";
            if (Groups.player.contains(p -> p.uuid().equals(account))) return "is in already";
            return null;
        }

        private Map<NetConnection, ?> held() {
            return Reflect.get(screening, "held");
        }

        private boolean enabled() {
            return !config.runtime.disabledFeatures.contains(Feature.BACKGROUND_JOIN_CHECKS.key());
        }

        private Connection pick(List<Connection> crowd) {
            return crowd.isEmpty() ? null : crowd.get(random.nextInt(crowd.size()));
        }

        private static boolean inRegistry(String uuid, String ip) {
            return admins().isIPBanned(ip) || admins().isSubnetBanned(ip) || admins().isIDBanned(uuid);
        }

        private static Administration admins() {
            return Vars.netServer.admins;
        }

        private static MockNet net() {
            return (MockNet) Vars.net;
        }

        private void receive(Connection con, ConnectPacket packet) {
            if (!net().connections().contains(con)) net().register(con);
            net().handleServerReceived(con, packet);
        }

        /** Until every verdict is in and has been acted on. */
        private void settle() throws InterruptedException {
            while (!held().isEmpty()) next().run();
            drain();
        }

        private Runnable next() throws InterruptedException {
            return Objects.requireNonNull(posted.poll(20, TimeUnit.SECONDS), "no verdict came");
        }

        private void drain() {
            for (Runnable task = posted.poll(); task != null; task = posted.poll()) task.run();
        }

        private String account() {
            return "u" + random.nextInt(12);
        }

        private String address() {
            return "10.0." + random.nextInt(4) + "." + random.nextInt(4);
        }

        private ConnectPacket packet(String account) {
            var packet = new ConnectPacket();
            packet.uuid = random.nextInt(60) == 0 ? null : account;
            packet.usid = random.nextInt(60) == 0 ? null : "usid-" + account;
            packet.name = random.nextInt(3) > 0 ? "Player " + account : NAMES.get(random.nextInt(NAMES.size()));
            packet.locale = random.nextInt(10) == 0 ? null : "en";
            packet.versionType = random.nextInt(40) == 0 ? "bleeding-edge" : "official";
            packet.version = random.nextInt(40) == 0 ? 159 : Version.build;
            packet.mods = random.nextInt(40) == 0 ? Seq.with("cheats") : new Seq<>();
            return packet;
        }
    }

    private static BanData ban(String uuid, String ip, Instant until) {
        return ban(uuid, ip, until, "griefing");
    }

    private static BanData ban(String uuid, String ip, Instant until, String reason) {
        return BanData.builder().uuid(uuid).ip(ip).name("Banned " + uuid).adminName("Admin").reason(reason)
                .expireDate(until).build();
    }

    /** The bans in the database, and a database that can be slow, broken or waiting for the test. */
    private static final class BanStore {
        private final List<BanData> rows = new CopyOnWriteArrayList<>();
        private final List<CompletableFuture<Void>> waiting = new ArrayList<>();
        private volatile String fault = "none";
        private volatile boolean holding;
        private volatile CompletableFuture<Void> asked = new CompletableFuture<>();

        /** A ban that holds goes before an expired one. */
        private BanData lookup(String uuid, String ip) {
            return rows.stream().filter(ban -> matches(ban, uuid, ip)).min(Comparator.comparing(BanData::expired)).orElse(null);
        }

        private static boolean matches(BanData ban, String uuid, String ip) {
            return ban.uuid.equals(uuid) || ban.ip != null && ban.ip.equals(ip);
        }

        private BanDataRepository repository() {
            var repository = mock(BanDataRepository.class, withSettings().stubOnly());
            when(repository.find(any(), any())).thenAnswer(call -> find(call.getArgument(0), call.getArgument(1)));
            when(repository.findPlayerPid(any())).thenReturn(7);
            when(repository.findActive(any(), any())).thenAnswer(call -> {
                BanData ban = lookup(call.getArgument(0), call.getArgument(1));
                return ban == null || ban.expired() ? null : ban;
            });
            doAnswer(call -> rows.removeIf(ban -> matches(ban, call.getArgument(0), call.getArgument(1)) && ban.expired()))
                    .when(repository).deleteExpired(any(), any());
            return repository;
        }

        private BanData find(String uuid, String ip) throws Exception {
            switch (fault) {
                case "throws" -> throw new IllegalStateException("the database is down");
                case "dies" -> throw new NoClassDefFoundError("boom");
                case "slow" -> Thread.sleep(3);
                case "hangs" -> Thread.sleep(60_000);
                default -> {
                }
            }
            // The answer is as old as the question: whatever is stored while it is on its way is not in it.
            // MongoDB may return any row that matches, so an expired ban can hide one that holds.
            BanData answer = rows.stream().filter(ban -> matches(ban, uuid, ip)).findFirst().orElse(null);
            asked.complete(null);
            CompletableFuture<Void> ticket = null;
            synchronized (waiting) {
                if (holding) waiting.add(ticket = new CompletableFuture<>());
            }
            if (ticket != null) ticket.get();
            return answer;
        }

        private void releaseOne(Random random) {
            synchronized (waiting) {
                if (!waiting.isEmpty()) waiting.remove(random.nextInt(waiting.size())).complete(null);
            }
        }

        private void release() {
            synchronized (waiting) {
                holding = false;
                waiting.forEach(ticket -> ticket.complete(null));
                waiting.clear();
            }
        }
    }

    private static final class OtherPlugin implements IngressCheck {
        private final int priority;
        private volatile Supplier<AccessResult> answer = () -> AccessResult.Allowed.INSTANCE;
        private int calls;

        private OtherPlugin(int priority) {
            this.priority = priority;
        }

        @Override
        public AccessResult check(NetConnection con, ConnectPacket packet) {
            calls++;
            return answer.get();
        }

        @Override
        public int priority() {
            return priority;
        }
    }

    /** Writes a text's name and arguments, without the ones that depend on the time of day. */
    private static Bundle plainBundle() {
        return new Bundle(Locale.ENGLISH) {
            @Override
            public String format(Locale locale, String id, Map<String, Object> args) {
                var shown = new TreeMap<String, Object>(args == null ? Map.of() : args);
                shown.remove("duration");
                shown.remove("remaining");
                return id + shown;
            }
        };
    }

    private static final class Connection extends MockNetConnection {
        private String account;
        /** It left, or asked twice. */
        private boolean gone;
        /** It was on Mindustry's own ban list. An expired ban may have been lifted since. */
        private boolean listed;

        private Connection(String address) {
            super(address);
            hasConnected = false;
        }

        @Override
        public boolean isConnected() {
            return !isClosed();
        }

        private String answer() {
            if (kickReason() != null) return "kicked: " + kickReason();
            if (isClosed()) return "closed";
            return player != null ? "joined" : "nothing";
        }
    }
}
