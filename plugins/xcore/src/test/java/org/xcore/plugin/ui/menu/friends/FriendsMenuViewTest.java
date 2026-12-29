package org.xcore.plugin.ui.menu.friends;

import com.ospx.flubundle.Bundle;
import mindustry.gen.Player;
import mindustry.ui.builder.UiDslWriter;
import mindustry.net.NetConnection;
import mindustry.ui.builder.MenuResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.ServerRegistryService.Category;
import org.xcore.plugin.service.ServerRegistryService.ServerStatus;
import org.xcore.plugin.service.ServerRegistryService.ServerTemplate;
import org.xcore.plugin.service.ServerTransferService.Check;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionFixture;
import org.xcore.plugin.social.friends.FriendActions;
import org.xcore.plugin.social.friends.FriendActions.Outcome;
import org.xcore.plugin.social.friends.Notices;
import org.xcore.plugin.social.presence.Presence;
import org.xcore.plugin.social.presence.Visibility;
import org.xcore.plugin.ui.kit.LayoutAssert;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Request;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Settings;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Tab;
import org.xcore.plugin.ui.menu.friends.FriendsUiController.FriendsEvent;
import org.xcore.ui.VNode;
import org.xcore.ui.VNodeCompiler;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.ControllerContext;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FriendsMenuViewTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final Clock CLOCK = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC);

    private final ServerStatus pvp = status("pvp", "PvP Arena", 10, 12);
    private final ServerStatus full = status("hexed", "Hexed", 16, 16);
    private final FriendActions actions = mock(FriendActions.class);
    private Session session;
    private FriendsView view;
    private FriendsUiController controller;

    @BeforeEach
    void setUp() {
        Player player = Player.create();
        player.con = mock(NetConnection.class);
        PlayerData data = new PlayerData("uuid-viewer", true);
        data.nickname = "Viewer";
        session = SessionFixture.withBundle(mock(Bundle.class), player, data, null);
        session.localization = LayoutAssert.localization("en");
        view = new FriendsView(CLOCK);
        controller = new FriendsUiController(mock(FriendsMenu.class), actions, view,
                new Async(InlineStorageExecutor.create(), Runnable::run), session);
    }

    @Test
    void aRowShowsOnlyWhatTheFriendLetsBeSeen() {
        PlayerData ann = player("uuid-ann", 1, "Ann");
        ann.editModelTime = NOW - 3_600_000L;

        FriendRow offline = FriendRow.of(ann, null, "hub", name -> Optional.empty(), name -> null);
        assertThat(offline.where()).isEqualTo(FriendRow.Where.OFFLINE);
        assertThat(offline.seenAt()).isEqualTo(NOW - 3_600_000L);

        ann.friendVisibility = "hidden";
        assertThat(FriendRow.of(ann, null, "hub", name -> Optional.empty(), name -> null).seenAt()).isZero();

        FriendRow online = FriendRow.of(ann, new Presence(ann.uuid, 1, "pvp", 1L, Visibility.ONLINE), "hub",
                name -> Optional.of(pvp), name -> new Check.Allowed(pvp));
        assertThat(online.where()).isEqualTo(FriendRow.Where.ONLINE);
        assertThat(online.serverName()).isEmpty();
        assertThat(online.join()).isNull();

        FriendRow elsewhere = FriendRow.of(ann, new Presence(ann.uuid, 1, "pvp", 1L, Visibility.SERVER), "hub",
                name -> Optional.of(pvp), name -> new Check.Allowed(pvp));
        assertThat(elsewhere.where()).isEqualTo(FriendRow.Where.ELSEWHERE);
        assertThat(elsewhere.serverName()).isEqualTo("PvP Arena");
        assertThat(elsewhere.detail()).contains("10/12");

        FriendRow here = FriendRow.of(ann, new Presence(ann.uuid, 1, "HUB", 1L, Visibility.SERVER), "hub",
                name -> Optional.empty(), name -> null);
        assertThat(here.where()).isEqualTo(FriendRow.Where.HERE);

        assertThat(List.of(offline, elsewhere, online, here).stream().sorted(FriendRow.ORDER).map(FriendRow::where))
                .containsExactly(FriendRow.Where.HERE, FriendRow.Where.ELSEWHERE, FriendRow.Where.ONLINE, FriendRow.Where.OFFLINE);
    }

    @Test
    void everyTabIsLaidOutOnEveryScreenInEveryLanguage() {
        FriendsModel model = model();
        for (String language : LayoutAssert.LANGUAGES) {
            session.localization = LayoutAssert.localization(language);
            for (Tab tab : Tab.values()) {
                FriendsModel shown = model.withTab(tab).withSelected(1);
                for (Screen screen : List.of(Screen.NARROW, Screen.SMALL)) {
                    VNode window = view.window(shown, screen, session);
                    LayoutAssert.assertLaidOut(window, screen);
                    assertThat(LayoutAssert.allText(window)).doesNotContain("friends-menu-", "friends-time-");
                }
                LayoutAssert.assertFitsPacket(controller.render(shown), language + " " + tab);
            }
        }
    }

    @Test
    void theSelectedFriendOffersWhatCanBeDone() {
        FriendsModel model = model().withSelected(1);
        List<String> friends = LayoutAssert.actions(view.window(model, Screen.NARROW, session));
        assertThat(friends).contains("action:join:1", "action:invite:1", "action:remove:1",
                "action:select:2", "action:refresh");
        assertThat(friends).doesNotContain("action:join:2");

        List<String> requests = LayoutAssert.actions(view.window(model.withTab(Tab.REQUESTS), Screen.NARROW, session));
        assertThat(requests).contains("action:accept:3", "action:decline:3", "action:cancel:4");

        List<String> add = LayoutAssert.actions(view.window(model.withTab(Tab.ADD), Screen.NARROW, session));
        assertThat(add).contains("action:add:6", "action:add:7");

        String offline = LayoutAssert.allText(view.window(model, Screen.NARROW, session));
        assertThat(offline).contains("Seen 2 h ago").contains("PvP Arena");
    }

    @Test
    void noUuidIsSentToTheClient() {
        for (Tab tab : Tab.values()) {
            FriendsModel shown = model().withTab(tab).withSelected(1);
            assertThat(UiDslWriter.write(new VNodeCompiler().compile(controller.render(shown)))).doesNotContain("uuid-");
        }
    }

    /** A hundred friends is the limit, and requests to a player have none. */
    @Test
    void longListsArePagedAndEveryPageFitsInAPacket() {
        String longName = "A rather long nickname that will not fit in any row";
        List<FriendRow> friends = IntStream.rangeClosed(1, 100).mapToObj(i -> new FriendRow(player(uuid(i), 100_000 + i, longName),
                FriendRow.Where.ELSEWHERE, "PvP Arena", "pvp · A map with a long name · 10/12", 0L, new Check.Allowed(pvp))).toList();
        List<Request> incoming = IntStream.rangeClosed(101, 145).mapToObj(i -> new Request(player(uuid(i), 100_000 + i, longName), NOW)).toList();
        List<Request> outgoing = IntStream.rangeClosed(146, 165).mapToObj(i -> new Request(player(uuid(i), 100_000 + i, longName), NOW)).toList();
        List<PlayerData> nearby = IntStream.rangeClosed(166, 215).mapToObj(i -> player(uuid(i), 100_000 + i, longName)).toList();
        FriendsModel model = new FriendsModel(Tab.FRIENDS, 1, friends, incoming, outgoing, nearby,
                new Settings(Visibility.SERVER, true, Notices.ALL), null, null, null, false);

        for (String language : LayoutAssert.LANGUAGES) {
            session.localization = LayoutAssert.localization(language);
            assertThat(rowsOnAllPages(model, "action:select:")).containsExactlyElementsOf(pids(1, 100));
            assertThat(rowsOnAllPages(model.withTab(Tab.REQUESTS), "action:accept:")).containsExactlyElementsOf(pids(101, 145));
            assertThat(rowsOnAllPages(model.withTab(Tab.REQUESTS), "action:cancel:")).containsExactlyElementsOf(pids(146, 165));
            assertThat(rowsOnAllPages(model.withTab(Tab.ADD), "action:add:")).containsExactlyElementsOf(pids(166, 215));
        }
    }

    /** Turns the pages from the first to the last with the button, and checks each on the way. */
    private List<String> rowsOnAllPages(FriendsModel model, String action) {
        List<String> rows = new ArrayList<>();
        FriendsModel page = model;
        while (true) {
            List<String> actions = LayoutAssert.actions(view.window(page, Screen.NARROW, session));
            List<String> here = actions.stream().filter(id -> id.startsWith(action)).map(id -> id.substring(action.length())).toList();
            rows.addAll(here);
            FriendsModel fullest = page.tab() == Tab.FRIENDS ? page.withSelected(Integer.parseInt(here.getFirst())) : page;
            LayoutAssert.assertLaidOut(view.window(fullest, Screen.NARROW, session), Screen.NARROW);
            LayoutAssert.assertFitsPacket(controller.render(fullest.withFeedback("[lime]Done.", true)), page.tab() + " page " + page.page());
            String next = "action:page:" + (page.page() + 1);
            if (!actions.contains(next)) return rows;
            page = controller.update(page, controller.parseEvent(new MenuResult(next)), mock(ControllerContext.class)).model();
        }
    }

    private static String uuid(int i) {
        return "uuid-of-a-player-%04d==".formatted(i);
    }

    private static List<String> pids(int first, int last) {
        return IntStream.rangeClosed(first, last).mapToObj(i -> String.valueOf(100_000 + i)).toList();
    }

    @Test
    void aPageThatIsGoneShowsTheLastOne() {
        FriendsModel model = model();
        assertThat(model.withPage(7).page()).isEqualTo(1);
        assertThat(LayoutAssert.actions(view.window(model, Screen.NARROW, session))).noneMatch(id -> id.startsWith("action:page:"));
    }

    @Test
    void removingAFriendAsksFirst() {
        FriendsModel model = model().withSelected(1);
        var context = mock(ControllerContext.class);

        FriendsModel asked = controller.update(model, new FriendsEvent.Remove(1), context).model();
        assertThat(asked.confirmRemove()).isEqualTo(1);
        assertThat(LayoutAssert.allText(view.window(asked, Screen.NARROW, session))).contains("Press again");
        verifyNoInteractions(actions);

        var removed = controller.update(asked, new FriendsEvent.Remove(1), context);
        assertThat(removed.effects()).isNotEmpty();
    }

    @Test
    void addingAPlayerHereSendsARequest() {
        when(actions.request(session, model().nearby().getFirst()))
                .thenReturn(CompletableFuture.completedFuture(new Outcome(true, "friend-request-sent", Map.of())));
        var added = controller.update(model().withTab(Tab.ADD), new FriendsEvent.Add(6), mock(ControllerContext.class));
        assertThat(added.effects()).isNotEmpty();
        assertThat(controller.parseEvent(new MenuResult("action:add:6"))).isEqualTo(new FriendsEvent.Add(6));

        // Someone the dialog does not show is not asked.
        assertThat(controller.update(model(), new FriendsEvent.Add(404), mock(ControllerContext.class)).effects()).isEmpty();
    }

    @Test
    void settingsAreSavedAtOnce() {
        when(actions.setVisibility(session, Visibility.HIDDEN)).thenAnswer(i -> {
            session.data.friendVisibility = "hidden";
            return new Outcome(true, "friend-settings-saved", Map.of());
        });
        FriendsModel saved = controller.update(model(), new FriendsEvent.SetVisibility(Visibility.HIDDEN),
                mock(ControllerContext.class)).model();
        verify(actions).setVisibility(session, Visibility.HIDDEN);
        assertThat(saved.settings().visibility()).isEqualTo(Visibility.HIDDEN);
        assertThat(saved.feedback()).isEqualTo("[lime]Saved.");
    }

    @Test
    void actionsAreParsedFromTheirIds() {
        assertThat(controller.parseEvent(new MenuResult("action:tab:REQUESTS"))).isEqualTo(new FriendsEvent.SelectTab(Tab.REQUESTS));
        assertThat(controller.parseEvent(new MenuResult("action:notices:off"))).isEqualTo(new FriendsEvent.SetNotices(Notices.OFF));
        assertThat(controller.parseEvent(new MenuResult("action:requests:off"))).isEqualTo(new FriendsEvent.SetRequests(false));
        assertThat(controller.parseEvent(new MenuResult("action:tab:NOPE"))).isNull();
    }

    private FriendsModel model() {
        PlayerData ann = player("uuid-ann", 1, "Ann");
        PlayerData bob = player("uuid-bob", 2, "Bob");
        bob.editModelTime = NOW - 2 * 3_600_000L;
        PlayerData eve = player("uuid-eve", 5, "Eve with a rather long nickname that will not fit");
        FriendRow annRow = new FriendRow(ann, FriendRow.Where.ELSEWHERE, "PvP Arena", "pvp · Islands · 10/12", 0L, new Check.Allowed(pvp));
        FriendRow eveRow = new FriendRow(eve, FriendRow.Where.ELSEWHERE, "Hexed", "hexed · 16/16", 0L, new Check.Full(full));
        FriendRow bobRow = new FriendRow(bob, FriendRow.Where.OFFLINE, "", "", bob.editModelTime, null);
        return new FriendsModel(Tab.FRIENDS, 1, List.of(annRow, eveRow, bobRow),
                List.of(new Request(player("uuid-cat", 3, "Cat"), NOW - 60_000L)),
                List.of(new Request(player("uuid-dan", 4, "Dan"), NOW - 86_400_000L * 3)),
                List.of(player("uuid-fay", 6, "Fay"), player("uuid-gus", 7, "Gus with a rather long nickname that will not fit")),
                new Settings(Visibility.SERVER, true, Notices.ALL), null, null, null, false);
    }

    private static PlayerData player(String uuid, int pid, String name) {
        return PlayerData.builder().uuid(uuid).pid(pid).nickname(name).build();
    }

    private static ServerStatus status(String id, String name, int online, int max) {
        return new ServerStatus(new ServerTemplate(id, name, Category.PVP, "", "ffffff", "", 7000, max),
                online, max, true, false, "", "Islands", null, id, 60, 10, "play.example", NOW);
    }
}
