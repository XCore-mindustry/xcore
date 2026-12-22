package org.xcore.plugin.ui.menu.messages;

import com.ospx.flubundle.Bundle;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import mindustry.ui.builder.MenuResult;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PrivateMessage;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.service.PrivateMessageService.InboxPage;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionFixture;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.MindustryMenuGateway;
import org.xcore.plugin.ui.kit.LayoutAssert;
import org.xcore.plugin.ui.menu.messages.MessagesModel.View;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Screen;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageMenuTest {

    private final SessionService sessions = mock(SessionService.class);
    private final PrivateMessageService service = mock(PrivateMessageService.class);
    private Session session;
    private MessageMenu menu;
    private PrivateMessage message;

    @BeforeEach
    void setUp() {
        var menus = new MenuService(() -> sessions, mock(MindustryMenuGateway.class));
        menu = new MessageMenu(new TomlSecretsConfig(), sessions, service, menus,
                new Async(InlineStorageExecutor.create(), Runnable::run));
        session = session("viewer", 7, menus);
        when(sessions.get("viewer")).thenReturn(session);
        when(sessions.streamCached()).thenAnswer(ignored -> Stream.of(session, session("other", 55, menus)));

        message = PrivateMessage.builder().id(new ObjectId()).fromUuid("author").fromPid(42).fromName("Author")
                .toUuid("viewer").message("hello").createdModelTime(1_700_000_000_000L).build();
        inbox(1, new InboxPage(1, 1, 1, List.of(message)));
        when(service.getMessage(message.id, "viewer")).thenReturn(completedFuture(message));
        when(service.markRead(message, "viewer")).thenReturn(completedFuture(message));
        when(service.listBlocked(session)).thenReturn(completedFuture(List.of()));
    }

    @Test
    void readingAMessageMarksItReadAndTheWayBackReadsTheInboxAgain() {
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());

        verify(service).markRead(message, "viewer");
        assertThat(model().view()).isEqualTo(View.MESSAGE);
        assertThat(texts()).contains("Author", "hello", "Reply", "Delete");

        inbox(1, new InboxPage(1, 1, 0, List.of(message)));
        press("action:inbox:1");
        assertThat(model().view()).isEqualTo(View.INBOX);
        assertThat(model().inbox().unread()).isZero();
    }

    @Test
    void theUnreadCountIsTakenAfterTheMessageIsMarkedRead() {
        var marking = new CompletableFuture<PrivateMessage>();
        when(service.markRead(message, "viewer")).thenReturn(marking);
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());

        inbox(1, new InboxPage(1, 1, 0, List.of(message)));
        marking.complete(message);
        assertThat(model().view()).isEqualTo(View.MESSAGE);
        assertThat(model().inbox().unread()).isZero();
    }

    @Test
    void aMessageStillLoadingDoesNotReplaceTheNewOne() {
        var pending = new CompletableFuture<PrivateMessage>();
        when(service.getMessage(message.id, "viewer")).thenReturn(pending);
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());
        press("action:compose");
        pending.complete(message);
        assertThat(model().view()).isEqualTo(View.COMPOSE);
    }

    @Test
    void aSecondPressOnSendWaitsForTheFirstAndTheAnswerIsNotLost() {
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());
        var pending = new CompletableFuture<Boolean>();
        when(service.send(session, 42, "hi")).thenReturn(pending);
        press("action:reply", Map.of("field_text", "hi"));
        press("action:reply", Map.of("field_text", "hi"));
        verify(service).send(session, 42, "hi");

        // Neither does moving on, nor a load that fails meanwhile.
        when(service.listBlocked(session)).thenReturn(CompletableFuture.failedFuture(new IllegalStateException("storage failed")));
        press("action:blocked");
        assertThat(model().sending()).isTrue();
        pending.complete(true);
        assertThat(model().sending()).isFalse();
        assertThat(model().success()).isTrue();
        assertThat(texts()).contains("Message sent");
    }

    @Test
    void aMessageThatWasNotDeletedIsNotSaidToBe() {
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());
        when(service.softDelete(message.id, "viewer")).thenReturn(completedFuture(false));
        press("action:delete");
        press("action:delete");
        assertThat(model().view()).isEqualTo(View.MESSAGE);
        assertThat(model().success()).isFalse();
        assertThat(texts()).doesNotContain("Message deleted");
    }

    @Test
    void aMessageGoneMeanwhileIsSaidToBe() {
        when(service.getMessage(message.id, "viewer")).thenReturn(completedFuture(null));
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());

        assertThat(model().view()).isEqualTo(View.INBOX);
        assertThat(texts()).contains("Message not found");
        verify(service, never()).markRead(any(), anyString());
    }

    @Test
    void aReplyThatIsRefusedKeepsWhatWasTyped() {
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());
        when(service.send(session, 42, "hi")).thenReturn(completedFuture(false), completedFuture(true));

        press("action:reply", Map.of("field_text", "hi"));
        assertThat(model().text()).isEqualTo("hi");
        assertThat(model().success()).isFalse();

        press("action:reply", Map.of("field_text", "hi"));
        assertThat(model().text()).isEmpty();
        assertThat(model().success()).isTrue();
        assertThat(model().view()).isEqualTo(View.MESSAGE);
    }

    @Test
    void deleteAsksOnceKeepsTheDraftAndReturnsToThePageItCameFrom() {
        message.readAt = 1;
        inbox(1, new InboxPage(2, 2, 1, List.of(message)));
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());

        press("action:delete", Map.of("field_text", "draft"));
        verify(service, never()).softDelete(any(), anyString());
        assertThat(model().text()).isEqualTo("draft");
        assertThat(texts()).contains("Press again");

        var pending = new CompletableFuture<Boolean>();
        when(service.softDelete(message.id, "viewer")).thenReturn(pending);
        inbox(2, new InboxPage(1, 1, 0, List.of()));
        press("action:delete");
        verify(service, never()).inbox("viewer", 2);
        pending.complete(true);
        assertThat(model().view()).isEqualTo(View.INBOX);
        assertThat(texts()).contains("Message deleted", "Your inbox is empty");
    }

    @Test
    void theBlockButtonFollowsTheBlockList() {
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());
        when(service.block(session, 42)).thenAnswer(ignored -> {
            session.data.blockedPrivateUuids = Set.of("author");
            return completedFuture(true);
        });
        press("action:block");
        assertThat(texts()).contains("Unblock sender");

        when(service.unblock(session, 42)).thenReturn(completedFuture(false));
        press("action:block");
        verify(service).unblock(session, 42);
    }

    @Test
    void aNewMessageIsAddressedByAPressOrByName() {
        menu.inbox(session);
        press("action:compose");
        assertThat(LayoutAssert.actions(render())).contains("action:to:55").doesNotContain("action:to:7");

        press("action:to:55", Map.of("field_text", "hello there"));
        assertThat(model().to()).isEqualTo("#55");
        assertThat(model().text()).isEqualTo("hello there");

        when(service.parseMenuPid("#55")).thenReturn(55);
        when(service.send(session, 55, "hello there")).thenReturn(completedFuture(true));
        press("action:send", Map.of("field_to", "#55", "field_text", "hello there"));
        verify(service).send(session, 55, "hello there");
        assertThat(texts()).contains("Message sent");

        when(service.parseMenuPid(" @steve ")).thenReturn(null);
        when(service.sendByTarget(session, "@steve", "hey")).thenReturn(completedFuture(false));
        press("action:send", Map.of("field_to", " @steve ", "field_text", "hey"));
        verify(service).sendByTarget(session, "@steve", "hey");
        assertThat(model().text()).isEqualTo("hey");
    }

    @Test
    void unblockingTheLastPlayerOfAPageShowsTheOneBefore() {
        var players = IntStream.rangeClosed(1, 11).<PlayerData>mapToObj(pid ->
                PlayerData.builder().pid(pid).nickname("player" + pid).build()).toList();
        when(service.listBlocked(session)).thenReturn(completedFuture(players), completedFuture(players.subList(0, 10)));
        when(service.unblock(session, 11)).thenReturn(completedFuture(true));

        menu.blocked(session);
        press("action:blocked:2");
        assertThat(texts()).contains("player11").doesNotContain("player10");
        press("action:unblock:11");
        assertThat(model().blockedPage()).isEqualTo(1);
        assertThat(texts()).contains("player10").doesNotContain("player11");
    }

    @Test
    void anInboxThatFailsOrComesLateOpensNothing() {
        when(service.inbox("viewer", 1)).thenReturn(CompletableFuture.failedFuture(new IllegalStateException("storage failed")));
        menu.inbox(session);
        assertThat(session.hasActiveUiSession()).isFalse();

        var pending = new CompletableFuture<InboxPage>();
        when(service.inbox("viewer", 1)).thenReturn(pending);
        menu.inbox(session);
        session.nextUiVersion();
        pending.complete(new InboxPage(1, 1, 0, List.of()));
        assertThat(session.hasActiveUiSession()).isFalse();
    }

    @Test
    void aReconnectDuringTheLookupLeavesTheOldDialogAsItWas() {
        var pending = new CompletableFuture<PrivateMessage>();
        when(service.getMessage(message.id, "viewer")).thenReturn(pending);
        when(service.markRead(message, "viewer")).thenReturn(completedFuture(message));
        menu.inbox(session);
        press("action:read:" + message.id.toHexString());
        when(sessions.get("viewer")).thenReturn(mock(Session.class));
        pending.complete(message);
        assertThat(model().view()).isEqualTo(View.INBOX);
    }

    @ParameterizedTest
    @FieldSource("org.xcore.plugin.ui.kit.LayoutAssert#LANGUAGES")
    void everyViewFitsEveryScreen(String language) {
        session.localization = LayoutAssert.localization(language);
        var wide = PrivateMessage.builder().id(new ObjectId()).fromUuid("wide").fromPid(1_234_567)
                .fromName("[#ff8800]" + "W".repeat(40)).message("W".repeat(300)).createdModelTime(1_700_000_000_000L).build();
        var blocked = List.<PlayerData>of(PlayerData.builder().pid(1_234_567).nickname("W".repeat(40)).build());
        var model = MessagesModel.of(new InboxPage(2, 30, 120, List.of(wide, message))).withOpened(wide)
                .withBlocked(blocked).withConfirmDelete(true).withFeedback("private-message").withTo("#1234567");
        var view = new MessagesView(session, 10, 300);
        for (View page : View.values()) {
            for (Screen screen : List.of(Screen.NARROW, Screen.SMALL)) {
                VNode window = view.window(model.withView(page), blocked, screen);
                LayoutAssert.assertLaidOut(window, screen);
                assertThat(LayoutAssert.allText(window).replace("\nprivate-message\n", "\n")).doesNotContain("private-message-");
            }
        }
    }

    private void inbox(int page, InboxPage answer) {
        when(service.inbox("viewer", page)).thenReturn(completedFuture(answer));
    }

    private MessagesModel model() {
        return (MessagesModel) session.activeUiSession().model();
    }

    private VNode render() {
        return new MessagesUiController(menu, service, new MessagesView(session, 10, 300), session).render(model());
    }

    private String texts() {
        return LayoutAssert.allText(render());
    }

    private void press(String action) {
        press(action, Map.of());
    }

    private void press(String action, Map<String, String> fields) {
        MenuResult result = new MenuResult();
        result.token = session.activeUiSession().token();
        result.result = action;
        fields.forEach(result.values::put);
        session.activeUiSession().handle(result);
    }

    private static Session session(String uuid, int pid, MenuService menus) {
        Player player = Player.create();
        player.con = mock(NetConnection.class);
        PlayerData data = new PlayerData(uuid, true);
        data.pid = pid;
        data.nickname = "Player " + pid;
        Session session = SessionFixture.withBundle(mock(Bundle.class), player, data, menus);
        session.localization = LayoutAssert.localization("en");
        return session;
    }
}
