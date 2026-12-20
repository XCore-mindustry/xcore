package admintools.portal;

import admintools.client.ui.PanelSize;
import admintools.portal.PortalDiscovery.Server;
import mindustry.ui.builder.MenuResult;
import mindustry.ui.builder.UiBuilder;
import org.junit.jupiter.api.Test;
import org.xcore.ui.LocalizerResolver;
import org.xcore.ui.UiPackets;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiSession;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

final class PortalTest implements UiSession.DeliveryGateway, ControllerContext {
    private final Map<Integer, Consumer<Server>> found = new HashMap<>();
    private final Map<Integer, Runnable> failed = new HashMap<>();
    private final PortalDiscovery discovery = new PortalDiscovery((address, ok, error) -> {
        found.put(address.port(), ok);
        failed.put(address.port(), error);
    }, () -> java.util.stream.IntStream.rangeClosed(7000, 7025)
            .mapToObj(port -> new admintools.client.Servers.Address("host", port)).toList());
    private final List<Integer> connected = new ArrayList<>();
    private PanelSize size = new PanelSize(460f, 340f);
    private final UiSession<PortalDiscovery.Snapshot, PortalController.Event> session = UiSession.start(
            new PortalController(() -> size, discovery::refresh, connected::add), discovery.snapshot(),
            this, this, LocalizerResolver.IDENTITY);

    @Override public String playerId() { return "local"; }
    @Override public void close() {}
    @Override public void show(String player, long token, UiBuilder.NodeBuilder<?> tree) {
        assertTrue(UiPackets.fits(tree));
    }
    @Override public void update(String player, long token, String id, UiBuilder.NodeBuilder<?> tree) {
        assertTrue(UiPackets.fits(tree));
    }
    @Override public void hide(String player) {}

    private void answer(int port, String name) {
        found.get(port).accept(new Server(port, name, 3, 40));
    }

    private void failAll() {
        new ArrayList<>(failed.values()).forEach(Runnable::run);
    }

    private List<Integer> ports() {
        return discovery.snapshot().servers().stream().map(Server::port).toList();
    }

    @Test
    void searchingUntilEveryPortAnswersThenEmpty() {
        assertTrue(discovery.snapshot().searching(), "nothing asked yet still reads as searching");
        discovery.refresh();
        assertEquals(26, found.size());
        assertTrue(discovery.snapshot().searching());
        failAll();
        assertFalse(discovery.snapshot().searching());
        assertTrue(ports().isEmpty());
        session.open();
    }

    @Test
    void repeatedAnswerFromOnePortIsCountedOnce() {
        discovery.refresh();
        answer(7003, "first");
        answer(7003, "second");
        failed.get(7003).run();
        assertEquals(List.of(7003), ports());
        assertEquals("first", discovery.snapshot().servers().get(0).name());
        assertTrue(discovery.snapshot().searching());
    }

    @Test
    void answersFromAnEarlierRefreshAreDropped() {
        discovery.refresh();
        var stale = found.get(7001);
        discovery.refresh();
        stale.accept(new Server(7001, "old", 0, 0));
        assertTrue(ports().isEmpty());
        answer(7002, "new");
        assertEquals(List.of(7002), ports());
    }

    @Test
    void refreshButtonAsksAgainAndRowsConnectByPort() {
        session.open();
        session.handle(new MenuResult("portal.refresh"));
        assertTrue(discovery.started());
        answer(7010, "pvp");
        answer(7002, "survival");
        session.dispatch(new PortalController.Refresh(discovery.snapshot()));
        assertEquals(List.of(7002, 7010), ports());

        session.handle(new MenuResult("portal.connect.7010"));
        session.handle(new MenuResult("portal.connect.7999"));
        session.handle(new MenuResult("portal.connect.x"));
        assertEquals(List.of(7010), connected);
        assertEquals(new admintools.client.Servers.Address("host", 7010), discovery.address(7010));
    }

    @Test
    void narrowRowsRender() {
        discovery.refresh();
        answer(7000, "a very long server name that will not fit in one narrow line at all");
        size = new PanelSize(280f, 300f);
        session.dispatch(new PortalController.Refresh(discovery.snapshot()));
        session.open();
    }

    @Test
    void namesLoseNetworkPrefixColorsAndIcons() {
        assertEquals("Survival", PortalDiscovery.name("[red]XCore[]  » Survival"));
        assertEquals("", PortalDiscovery.name(null));
    }
}
