package org.xcore.plugin.security.ingress;

import arc.Events;
import arc.func.Cons2;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Reflect;
import com.ospx.flubundle.Bundle;
import mindustry.Vars;
import mindustry.core.NetServer;
import mindustry.core.Version;
import mindustry.game.EventType.ConnectPacketEvent;
import mindustry.game.EventType.PlayerConnect;
import mindustry.gen.ConnectConfirmCallPacket;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.mod.Mods;
import mindustry.net.Administration.Config;
import mindustry.net.Net;
import mindustry.net.NetConnection;
import mindustry.net.Packets.ConnectPacket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.GameThread;
import org.xcore.plugin.concurrent.RealStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.event.net.connect.ConnectionAccessHandler;
import org.xcore.plugin.metrics.MetricsService;
import org.xcore.plugin.model.enums.Feature;
import org.xcore.plugin.security.ingress.checks.BasicValidationCheck;
import org.xcore.plugin.security.ingress.checks.DuplicateCheck;
import org.xcore.plugin.security.ingress.checks.KickTimeoutCheck;
import org.xcore.plugin.security.ingress.checks.PlayerLimitCheck;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockNet;
import org.xcore.testkit.fixtures.MockNetConnection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Mindustry's own {@code ConnectPacket} handler behind the screening, with a ban lookup the test answers. */
@Timeout(20)
class ConnectScreeningTest {

    private static final AccessResult ALLOWED = AccessResult.Allowed.INSTANCE;
    private static final AccessResult BANNED = new AccessResult.Denied("you are banned", false, 0);

    private final TomlXcoreConfig config = new TomlXcoreConfig();
    private final Lookup lookup = new Lookup();
    private final Observer observer = new Observer();
    private final LinkedBlockingQueue<Runnable> posted = new LinkedBlockingQueue<>();
    private final Mods previousMods = Vars.mods;
    private final String previousType = Version.type;
    private HeadlessWorld world;
    private IngressService ingress;
    private ConnectScreening screening;

    @BeforeEach
    void setUp() {
        GameThread.setGameThreadOverride(Thread.currentThread());
        world = HeadlessWorld.create(10, 10);
        Vars.mods = mock(Mods.class);
        when(Vars.mods.getIncompatibility(any())).thenReturn(new Seq<>());
        Version.type = "official";
        Vars.netServer = new NetServer() {
            @Override
            public void sendWorldAndAssets(Player player) {
            }
        };
        Config.strict.set(true);
        config.server.ingressHandshakeBudgetMillis = 20_000;
        start();
    }

    /** The plugin with its real gate; {@code config} may be changed before it. */
    private void start() {
        ingress = new IngressService(List.of(new BasicValidationCheck(), new DuplicateCheck(),
                new KickTimeoutCheck(plainBundle()), new PlayerLimitCheck(config), observer, lookup),
                mock(MetricsService.class), config);
        screening = new ConnectScreening(ingress, new Async(RealStorageExecutor.create(), posted::add), config);
        var access = new ConnectionAccessHandler(screening);
        Events.clear();
        Events.on(ConnectPacketEvent.class, e -> access.allow(e.connection, e.packet));
    }

    @AfterEach
    void tearDown() {
        lookup.answers.values().forEach(answer -> answer.complete(BANNED));
        ingress.shutdown();
        Events.clear();
        Vars.mods = previousMods;
        Version.type = previousType;
        world.close();
        GameThread.setGameThreadOverride(null);
    }

    @Test
    @DisplayName("the game goes on while the ban is looked up, and the player comes in with the verdict")
    void doesNotHoldTheGameThread() throws Exception {
        screening.install();
        var con = connect("a");

        lookup.awaitStarted("a"); // the lookup has no answer yet, and this thread is free
        assertThat(con.player).isNull();
        assertThat(con.answer()).isEqualTo("nothing");

        lookup.answer("a", ALLOWED);
        tick();
        assertThat(con.answer()).isEqualTo("joined");
    }

    @ParameterizedTest(name = "{0}, ingress_failure_mode={1}")
    @CsvSource({"allowed,closed", "banned,closed", "silent,closed", "throws,closed", "dies,closed", "hangs,closed",
            "allowed,open", "banned,open", "silent,open", "throws,open", "dies,open", "hangs,open"})
    @DisplayName("every outcome of the lookup gives the player what the checks on the game thread give")
    void sameOutcomeAsOnTheGameThread(String outcome, String mode) throws Exception {
        config.server.ingressFailureMode = mode;
        config.server.ingressHandshakeBudgetMillis = 200;
        start();
        lookup.fixed = switch (outcome) {
            case "allowed" -> () -> ALLOWED;
            case "banned" -> () -> BANNED;
            case "silent" -> () -> new AccessResult.Denied("wave", true, 0);
            case "throws" -> () -> {
                throw new IllegalStateException("the database is down");
            };
            case "dies" -> () -> {
                throw new NoClassDefFoundError("boom");
            };
            default -> () -> {
                Thread.sleep(60_000);
                return ALLOWED;
            };
        };

        String before = connect("before", "1.1.1.1").answer();
        assertThat(before).as("answered on the spot").isNotEqualTo("nothing");
        screening.install();
        var con = connect("after", "1.1.1.2");
        tick();

        assertThat(con.answer()).isEqualTo(before);
        if (mode.equals("closed") && !outcome.equals("allowed")) assertThat(con.player).isNull();
    }

    @Test
    @DisplayName("a second ConnectPacket on a held connection ends it, whatever the first check says")
    void secondPacket() throws Exception {
        screening.install();
        var con = connect("a");
        receive(con, packet("b"));
        assertThat(con.answer()).isEqualTo("kicked: idInUse");

        lookup.answer("a", ALLOWED);
        tick();
        assertThat(con.player).isNull();
        assertThat(lookup.started).doesNotContainKey("b");
    }

    @Test
    @DisplayName("a second ConnectPacket of a player who is in kicks them without another lookup")
    void secondPacketAfterwards() throws Exception {
        screening.install();
        var con = connect("a");
        lookup.answer("a", ALLOWED);
        tick();

        receive(con, packet("b"));
        assertThat(con.answer()).isEqualTo("kicked: idInUse");
        assertThat(lookup.started).doesNotContainKey("b");
    }

    @Test
    @DisplayName("a client that says it has loaded the world before the verdict is not in the game")
    void packetsBeforeTheVerdict() throws Exception {
        screening.install();
        var con = connect("a");
        Vars.net.handleServerReceived(con, new ConnectConfirmCallPacket());

        assertThat(con.player).isNull();
        assertThat(con.hasConnected).isFalse();
        assertThat(Groups.player.size()).isZero();

        lookup.answer("a", BANNED);
        tick();
        assertThat(con.answer()).isEqualTo("kicked: you are banned");
    }

    @Test
    @DisplayName("a verdict does not outlive its connection: whoever reconnects is checked again")
    void reconnect() throws Exception {
        screening.install();
        var first = connect("a");
        lookup.awaitStarted("a");
        var firstLookup = lookup.answers.remove("a");
        lookup.started.remove("a");
        first.close();
        var given = new ArrayList<NetConnection>();
        Events.on(ConnectPacketEvent.class, e -> given.add(e.connection));

        var second = connect("a");
        firstLookup.complete(ALLOWED);
        tick();
        assertThat(first.player).isNull();
        assertThat(second.answer()).isEqualTo("nothing");

        lookup.answer("a", BANNED);
        tick();
        assertThat(second.answer()).isEqualTo("kicked: you are banned");
        assertThat(given).as("Mindustry never hears of the first one").containsExactly(second);
    }

    @Test
    @DisplayName("two connections of one account: the second to be accepted is refused")
    void sameAccountTwice() throws Exception {
        screening.install();
        var first = connect("a", "1.1.1.1");
        var second = connect("a", "1.1.1.2");
        lookup.answer("a", ALLOWED);
        settle(first, second);

        assertThat(List.of(first.answer(), second.answer())).containsExactlyInAnyOrder("joined", "kicked: idInUse");
    }

    @ParameterizedTest
    @CsvSource({"account", "address", "registry account", "registry address", "registry subnet"})
    @DisplayName("a ban given while the lookup runs keeps the player out, though the lookup allows them")
    void bannedMeanwhile(String kind) throws Exception {
        screening.install();
        var con = connect("a", "1.1.1.1");
        var other = connect("b", "2.2.2.2");
        switch (kind) {
            case "account" -> screening.kickBanned("a", null);
            case "address" -> screening.kickBanned(null, "1.1.1.1");
            case "registry account" -> Vars.netServer.admins.banPlayerID("a");
            case "registry address" -> Vars.netServer.admins.banPlayerIP("1.1.1.1");
            default -> Vars.netServer.admins.addSubnetBan("1.1.");
        }
        lookup.answer("a", ALLOWED);
        lookup.answer("b", ALLOWED);
        settle(con, other);

        assertThat(con.player).isNull();
        assertThat(con.answer()).isEqualTo("kicked: banned");
        assertThat(other.answer()).isEqualTo("joined");
    }

    @ParameterizedTest
    @ValueSource(strings = {"on", "off", "off and on again"})
    @DisplayName("who is kicked by a ban while held is not handed on, however the switch stands when the verdict comes")
    void kickedWhileHeld(String flipped) throws Exception {
        var handedOn = new ArrayList<NetConnection>();
        var mindustry = handlers().get(ConnectPacket.class);
        handlers().put(ConnectPacket.class, (con, packet) -> {
            handedOn.add(con);
            mindustry.get(con, packet);
        });
        screening.install();
        var entered = new ArrayList<String>();
        Events.on(PlayerConnect.class, e -> entered.add(e.player.uuid()));
        Connection con = new Connection("1.1.1.1") {
            @Override
            public boolean isConnected() {
                return true; // closing takes a moment
            }
        };
        ((MockNet) Vars.net).register(con);
        receive(con, packet("a"));
        lookup.awaitStarted("a");

        if (!flipped.equals("on")) config.runtime.disabledFeatures.add(Feature.BACKGROUND_JOIN_CHECKS.key());
        screening.kickBanned("a", null);
        if (flipped.equals("off and on again")) config.runtime.disabledFeatures.clear();
        lookup.answer("a", ALLOWED);
        tick();

        assertThat(con.answer()).isEqualTo("kicked: banned");
        assertThat(con.player).isNull();
        assertThat(entered).isEmpty();
        assertThat(handedOn).isEmpty();
    }

    @Test
    @DisplayName("a ban also reaches a player who is in the game or still loads the world, and nobody else")
    void bannedAfterwards() {
        screening.install();
        config.runtime.disabledFeatures.add(Feature.BACKGROUND_JOIN_CHECKS.key());
        var loading = connect("a", "1.1.1.1", ALLOWED);
        var playing = connect("b", "2.2.2.2", ALLOWED);
        playing.player.add();
        var sameAddress = connect("c", "1.1.1.1", ALLOWED);
        var other = connect("d", "3.3.3.3", ALLOWED);

        screening.kickBanned("b", null);
        screening.kickBanned("somebody", "1.1.1.1");

        assertThat(loading.answer()).isEqualTo("kicked: banned");
        assertThat(playing.answer()).isEqualTo("kicked: banned");
        assertThat(sameAddress.answer()).isEqualTo("kicked: banned");
        assertThat(other.answer()).isEqualTo("joined");
    }

    @Test
    @DisplayName("a kick or a full server that comes about during the lookup counts")
    void changesDuringTheLookup() throws Exception {
        config.server.playerLimit = 3;
        screening.install();
        var kicked = connect("kicked", "1.1.1.1");
        var late = connect("late", "1.1.1.2");
        Vars.netServer.admins.getInfo("kicked").lastKicked = System.currentTimeMillis() + 60_000;
        lookup.answer("kicked", ALLOWED);
        tick();
        assertThat(kicked.answer()).isEqualTo("kicked: kick-recently-kicked");

        for (int i = 0; i < 3; i++) world.addPlayer("player" + i, mindustry.game.Team.sharded);
        lookup.answer("late", ALLOWED);
        tick();
        assertThat(late.answer()).isEqualTo("kicked: playerLimit");
    }

    @Test
    @DisplayName("of 30 that connect at once, no more get in than there are places")
    void limitWithThirtyAtOnce() throws Exception {
        config.server.playerLimit = 10;
        screening.install();
        var cons = IntStream.range(0, 30).mapToObj(i -> connect("u" + i, "1.1.1." + i)).toList();
        lookup.fixed = () -> ALLOWED;
        lookup.answers.values().forEach(answer -> answer.complete(ALLOWED));
        while (cons.stream().anyMatch(con -> con.answer().equals("nothing"))) {
            next().run();
            // Their worlds arrive at once: each is in the game before the next one is accepted.
            for (var con : cons) if (con.player != null && !con.player.isAdded()) con.player.add();
        }

        assertThat(cons).filteredOn(con -> con.answer().equals("joined")).hasSize(10);
        assertThat(cons).filteredOn(con -> con.answer().equals("kicked: playerLimit")).hasSize(20);
    }

    @Test
    @DisplayName("a plugin under the screening that changes the packet gets the changed one checked")
    void verdictIsForOnePacket() throws Exception {
        var mindustry = handlers().get(ConnectPacket.class);
        handlers().put(ConnectPacket.class, (con, packet) -> mindustry.get(con, packet("banned")));
        screening.install();
        lookup.answers.put("banned", CompletableFuture.completedFuture(BANNED));

        var con = connect("a");
        lookup.answer("a", ALLOWED);
        tick();
        assertThat(con.answer()).isEqualTo("kicked: you are banned");
    }

    @Test
    @DisplayName("a verdict counts once: a listener that asks again gets the checks themselves")
    void verdictCountsOnce() throws Exception {
        screening.install();
        var again = new ArrayList<AccessResult>();
        Events.on(ConnectPacketEvent.class, e -> {
            lookup.answers.put("a", CompletableFuture.completedFuture(BANNED));
            again.add(screening.verdict(e.connection, e.packet));
        });
        connect("a");
        lookup.answer("a", ALLOWED);
        tick();
        assertThat(again).containsExactly(BANNED);
    }

    @Test
    @DisplayName("a plugin that puts its own handler in place later still gets every check")
    void replacedHandler() {
        var mindustry = handlers().get(ConnectPacket.class);
        screening.install();
        handlers().put(ConnectPacket.class, wrap(mindustry));
        lookup.answers.put("a", CompletableFuture.completedFuture(BANNED));

        var con = connect("a");
        assertThat(con.answer()).as("on the spot, without a tick").isEqualTo("kicked: you are banned");
    }

    @Test
    @DisplayName("without Mindustry's handler to take over, every connection is checked on the spot")
    void nothingToTakeOver() {
        var mindustry = handlers().remove(ConnectPacket.class);
        screening.install();
        assertThat(handlers().get(ConnectPacket.class)).isNull();
        handlers().put(ConnectPacket.class, mindustry);
        lookup.answers.put("a", CompletableFuture.completedFuture(BANNED));
        assertThat(connect("a").answer()).isEqualTo("kicked: you are banned");
    }

    @Test
    @DisplayName("a check of another plugin runs once, on the game thread; a slow one reads the game there")
    void threadsOfTheChecks() throws Exception {
        screening.install();
        connect("a");
        lookup.answer("a", ALLOWED);
        tick();

        assertThat(observer.threads).containsExactly(Thread.currentThread());
        assertThat(lookup.preparedOn).containsExactly(Thread.currentThread());
        assertThat(lookup.started.get("a").join()).isNotSameAs(Thread.currentThread());
    }

    @Test
    @DisplayName("a fast check that refuses does so at once and starts no lookup")
    void fastRefusal() {
        screening.install();
        observer.answer = BANNED;
        assertThat(connect("a").answer()).isEqualTo("kicked: you are banned");
        assertThat(lookup.preparedOn).isEmpty();
        assertThat(posted).isEmpty();
    }

    @Test
    @DisplayName("32 connections are held; the game waits for the ones above, as without the screening")
    void crowd() throws Exception {
        screening.install();
        var crowd = IntStream.range(0, ConnectScreening.MAX_HELD).mapToObj(i -> connect("u" + i, "9.9.9." + i)).toList();
        assertThat(crowd).allMatch(con -> con.answer().equals("nothing"));
        for (int i = 0; i < crowd.size(); i++) lookup.awaitStarted("u" + i);

        lookup.answers.put("banned", CompletableFuture.completedFuture(BANNED));
        lookup.answers.put("player", CompletableFuture.completedFuture(ALLOWED));
        assertThat(connect("banned", "3.3.3.3").answer()).isEqualTo("kicked: you are banned");
        assertThat(connect("player", "3.3.3.4").answer()).isEqualTo("joined");
        crowd.getFirst().close();
        assertThat(connect("player2", "3.3.3.5", ALLOWED).answer())
                .as("the check of a closed connection still runs and keeps its place").isEqualTo("joined");

        lookup.answers.values().forEach(answer -> answer.complete(ALLOWED));
        settle(crowd.toArray(Connection[]::new));
        assertThat(crowd.subList(1, crowd.size())).allMatch(con -> con.answer().equals("joined"));
        assertThat(connect("late", "3.3.3.6").answer()).as("places are free again").isEqualTo("nothing");
        assertThat(lookup.mostAtOnce.get()).isEqualTo(ConnectScreening.MAX_HELD + 1);
    }

    @Test
    @DisplayName("switched off, connections are checked on the spot, and switched on again beside the game")
    void switchedOff() throws Exception {
        screening.install();
        config.runtime.disabledFeatures.add(Feature.BACKGROUND_JOIN_CHECKS.key());
        assertThat(connect("a", "1.1.1.1", BANNED).answer()).isEqualTo("kicked: you are banned");
        var in = connect("b", "1.1.1.2", ALLOWED);
        assertThat(in.answer()).isEqualTo("joined");
        assertThat(posted).isEmpty();

        config.runtime.disabledFeatures.clear();
        var held = connect("c", "1.1.1.3");
        assertThat(held.answer()).isEqualTo("nothing");
        lookup.answer("c", ALLOWED);
        tick();
        assertThat(held.answer()).isEqualTo("joined");
    }

    @Test
    @DisplayName("switched off while connections are held, their verdicts are dropped and they are checked on the spot")
    void switchedOffWhileHeld() throws Exception {
        screening.install();
        var allowedBefore = connect("a", "1.1.1.1");
        var bannedBefore = connect("b", "1.1.1.2");
        var bannedMeanwhile = connect("c", "1.1.1.3");
        lookup.awaitStarted("a");
        lookup.awaitStarted("b");
        config.runtime.disabledFeatures.add(Feature.BACKGROUND_JOIN_CHECKS.key());
        screening.kickBanned("c", null);

        var firstOfA = lookup.answers.put("a", CompletableFuture.completedFuture(BANNED));
        var firstOfB = lookup.answers.put("b", CompletableFuture.completedFuture(ALLOWED));
        firstOfA.complete(ALLOWED);
        firstOfB.complete(BANNED);
        settle(allowedBefore, bannedBefore);

        assertThat(allowedBefore.answer()).isEqualTo("kicked: you are banned");
        assertThat(bannedBefore.answer()).isEqualTo("joined");
        assertThat(bannedMeanwhile.answer()).isEqualTo("kicked: banned");
    }

    @Test
    @DisplayName("a check that could not even start is made on the spot, with the outcome it has there")
    void noVerdict() throws Exception {
        ingress.shutdown(); // takes no more tasks
        assertThatThrownBy(() -> connect("before")).isInstanceOf(RejectedExecutionException.class);
        screening.install();
        var con = connect("after");
        assertThatThrownBy(this::tick).isInstanceOf(RejectedExecutionException.class);
        assertThat(con.player).isNull();
    }

    private static Cons2<NetConnection, Object> wrap(Cons2<NetConnection, Object> handler) {
        return handler::get;
    }

    private static ObjectMap<Class<?>, Cons2<NetConnection, Object>> handlers() {
        return Reflect.get(Net.class, Vars.net, "serverListeners");
    }

    private Runnable next() throws InterruptedException {
        var task = posted.poll(10, TimeUnit.SECONDS);
        assertThat(task).as("a verdict").isNotNull();
        return task;
    }

    /** Waits for the next verdict and takes in everything that is there. */
    private void tick() throws InterruptedException {
        for (Runnable task = next(); task != null; task = posted.poll(20, TimeUnit.MILLISECONDS)) task.run();
    }

    private void settle(Connection... cons) throws InterruptedException {
        while (Stream.of(cons).anyMatch(con -> con.answer().equals("nothing"))) next().run();
    }

    private Connection connect(String uuid) {
        return connect(uuid, "1.1.1.1");
    }

    /** With an answer that is there before the lookup is. */
    private Connection connect(String uuid, String address, AccessResult answer) {
        lookup.answers.put(uuid, CompletableFuture.completedFuture(answer));
        return connect(uuid, address);
    }

    private Connection connect(String uuid, String address) {
        var con = new Connection(address);
        ((MockNet) Vars.net).register(con);
        receive(con, packet(uuid));
        return con;
    }

    private static void receive(NetConnection con, ConnectPacket packet) {
        Vars.net.handleServerReceived(con, packet);
    }

    private static ConnectPacket packet(String uuid) {
        var packet = new ConnectPacket();
        packet.uuid = uuid;
        packet.usid = "usid-" + uuid;
        packet.name = "Player " + uuid;
        packet.locale = "en";
        packet.versionType = "official";
        packet.version = Version.build;
        packet.mods = new Seq<>();
        return packet;
    }

    private static Bundle plainBundle() {
        return new Bundle(Locale.ENGLISH) {
            @Override
            public String format(Locale locale, String id, Map<String, Object> args) {
                return id;
            }
        };
    }

    private static class Connection extends MockNetConnection {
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

    /** A check of another plugin that has side effects. */
    private static final class Observer implements IngressCheck {
        private final List<Thread> threads = new ArrayList<>();
        private AccessResult answer = ALLOWED;

        @Override
        public AccessResult check(NetConnection con, ConnectPacket packet) {
            threads.add(Thread.currentThread());
            return answer;
        }

        @Override
        public int priority() {
            return -85;
        }
    }

    private static final class Lookup implements IngressCheck {
        private final Map<String, CompletableFuture<AccessResult>> answers = new ConcurrentHashMap<>();
        private final Map<String, CompletableFuture<Thread>> started = new ConcurrentHashMap<>();
        private final List<Thread> preparedOn = new ArrayList<>();
        private final AtomicInteger atOnce = new AtomicInteger();
        private final AtomicInteger mostAtOnce = new AtomicInteger();
        private volatile Callable<AccessResult> fixed;

        @Override
        public Callable<AccessResult> prepare(NetConnection con, ConnectPacket packet) {
            preparedOn.add(Thread.currentThread());
            var answer = answers.computeIfAbsent(packet.uuid, _ -> new CompletableFuture<>());
            return () -> {
                mostAtOnce.accumulateAndGet(atOnce.incrementAndGet(), Math::max);
                started.computeIfAbsent(packet.uuid, _ -> new CompletableFuture<>()).complete(Thread.currentThread());
                try {
                    return fixed != null ? fixed.call() : answer.get();
                } finally {
                    atOnce.decrementAndGet();
                }
            };
        }

        @Override
        public AccessResult check(NetConnection con, ConnectPacket packet) {
            throw new AssertionError("only the prepared check is run");
        }

        private void awaitStarted(String uuid) throws Exception {
            started.computeIfAbsent(uuid, _ -> new CompletableFuture<>()).get(5, TimeUnit.SECONDS);
        }

        private void answer(String uuid, AccessResult answer) {
            answers.get(uuid).complete(answer);
        }
    }
}
