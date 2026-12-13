package org.xcore.plugin.ui.menu;

import arc.util.Log;
import lombok.RequiredArgsConstructor;
import lombok.With;
import mindustry.gen.Iconc;
import mindustry.ui.builder.MenuResult;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.rating.ladder.Ladder;
import org.xcore.plugin.rating.match.MatchPage;
import org.xcore.plugin.rating.match.MatchParticipant;
import org.xcore.plugin.rating.match.MatchRecord;
import org.xcore.plugin.rating.view.LadderProgress;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.ui.VNode;
import org.xcore.ui.runtime.ActionRouter;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.Dispatcher;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * The player's own rated matches ({@code /matches}): a tab per ladder, the matches of a page as
 * rows that open the match, and the match itself with every participant and why it counted.
 * {@link MatchHistoryView} lays it out; turning a page patches the list and the pager.
 *
 * <p>The buttons carry positions in the model, never a player's UUID: what a button sends is
 * written into the dialog the client receives.</p>
 */
@RequiredArgsConstructor
public class MatchHistoryUiController implements UiController<MatchHistoryUiController.Model, MatchHistoryUiController.Event> {

    public static final SlotKey<Object> SLOT_LIST = SlotKey.of("slot_matches_list");
    public static final SlotKey<Object> SLOT_PAGER = SlotKey.of("slot_matches_pager");

    public static final int MATCHES_PER_PAGE = 10;
    public static final int PARTICIPANTS_PER_PAGE = 12;
    static final String FIRST_PAGE = "__first__";

    /** A ladder as a tab. */
    public record LadderTab(String id, String name, char icon) {
    }

    /**
     * One page of matches to load.
     *
     * @param cursor    {@code null} for the first page
     * @param backStack cursors of the pages before this one
     * @param full      whether what belongs to the ladder rather than to the page is read too
     */
    public record Query(String ladderId, int page, @Nullable String cursor, Deque<String> backStack, boolean full) {
        public Query {
            page = Math.max(1, page);
            backStack = backStack == null ? new ArrayDeque<>() : new ArrayDeque<>(backStack);
        }

        /** The first page of a ladder, with everything about it. */
        public static Query first(String ladderId) {
            return new Query(ladderId, 1, null, null, true);
        }
    }

    /**
     * What is read once per ladder rather than per page.
     *
     * @param progress     the owner's standing, {@code null} when it could not be read
     * @param historyStart when the ladder's history begins; read only for an empty first page, {@code null} otherwise
     * @param recent       the owner's latest matches, for the form line
     */
    public record Summary(long total, @Nullable LadderProgress progress, @Nullable Instant historyStart,
                          int currentSeason, List<MatchRecord> recent) {
        public Summary {
            recent = List.copyOf(recent);
        }

        static final Summary EMPTY = new Summary(0, null, null, Ladder.FIRST_SEASON, List.of());
    }

    /** What storage returned for a {@link Query}; {@code summary} is {@code null} when it was not asked for. */
    public record Data(Query query, MatchPage page, @Nullable Summary summary) {
    }

    /**
     * @param ownerUuid        whose matches these are: always the viewer's own
     * @param open             the match on screen, {@code null} while the list is
     * @param participantsPage page of the open match's participants
     */
    public record Model(
            String ownerUuid,
            String ownerName,
            List<LadderTab> ladders,
            String ladderId,
            Summary summary,
            List<MatchRecord> matches,
            int page,
            @Nullable String cursor,
            @Nullable String nextCursor,
            Deque<String> backStack,
            @With @Nullable MatchRecord open,
            @With int participantsPage,
            @With String feedback
    ) {
        public Model {
            ladders = List.copyOf(ladders);
            matches = List.copyOf(matches);
            backStack = new ArrayDeque<>(backStack);
            feedback = feedback == null ? "" : feedback;
        }

        public int totalPages() {
            return Math.max(1, (int) Math.ceil((double) summary.total() / MATCHES_PER_PAGE));
        }

        /** {@code match} on screen at page {@code participants} of its participants, without feedback. */
        Model withOpen(@Nullable MatchRecord match, int participants) {
            return withOpen(match).withParticipantsPage(participants).withFeedback("");
        }
    }

    public sealed interface Event {
        record SelectLadder(String ladderId) implements Event {}
        record NextPage() implements Event {}
        record PrevPage() implements Event {}
        record Refresh() implements Event {}
        /** A row of the list: a position on the page. */
        record OpenMatch(int index) implements Event {}
        record MatchLoaded(MatchRecord match) implements Event {}
        record ParticipantsPage(int page) implements Event {}
        record BackToList() implements Event {}
        /** A participant of the open match: a position in {@link #participants(MatchRecord)}. */
        record InspectPlayer(int index) implements Event {}
        /** A page requested by an earlier event has arrived from storage. */
        record Loaded(Data data) implements Event {}
        record LoadFailed() implements Event {}
        /** Back to the menu this one was opened from. */
        record Back() implements Event {}
        record Close() implements Event {}
    }

    /** The key of every load: only the latest one may change the dialog. */
    private static final String LOAD = "load";

    private final MatchHistoryMenu menu;
    private final Async async;
    private final MatchHistoryView view;
    private final Session session;

    // =========================================================================
    // Loading
    // =========================================================================

    /** The query that opens the menu; an unknown or blank ladder means the first tab. */
    public Query query(@Nullable String ladderId) {
        List<LadderTab> tabs = menu.tabs(locale(session));
        String chosen = tabs.stream().map(LadderTab::id).filter(id -> id.equals(ladderId)).findFirst()
                .orElse(tabs.isEmpty() ? "" : tabs.getFirst().id());
        return Query.first(chosen);
    }

    /** Blocking. Reads {@code query} for the player {@code uuid}; touches nothing of the game thread. */
    public Data fetch(Query query, String uuid) {
        Ladder ladder = menu.ladder(query.ladderId());
        if (ladder == null) {
            return new Data(query, MatchPage.empty(), query.full() ? Summary.EMPTY : null);
        }
        MatchPage page = ladder.matches(uuid, MATCHES_PER_PAGE, query.cursor());
        Summary summary = null;
        if (query.full()) {
            LadderProgress progress = null;
            try {
                progress = menu.progress(ladder, uuid);
            } catch (RuntimeException e) {
                // The header goes without the standing; the matches are what was asked for.
                Log.err("Failed to read the standing of " + uuid + " on ladder " + ladder.id(), e);
            }
            // The start of the history is only shown in place of an empty list.
            Instant start = page.matches().isEmpty() ? ladder.historyStart().orElse(null) : null;
            summary = new Summary(ladder.matchCount(uuid), progress, start,
                    ladder.currentSeason(), query.page() == 1 ? page.matches() : List.of());
        }
        return new Data(query, page, summary);
    }

    /** The model that opens the menu on {@code data}. */
    public Model model(Data data) {
        String owner = session.data != null ? session.data.uuid : "";
        String name = session.data != null ? displayName(session.data.customNickname, session.data.nickname) : "";
        Model blank = new Model(owner, name, menu.tabs(locale(session)), data.query().ladderId(), Summary.EMPTY,
                List.of(), 1, null, null, new ArrayDeque<>(), null, 1, "");
        return apply(blank, data);
    }

    private static String displayName(@Nullable String custom, @Nullable String nickname) {
        if (custom != null && !custom.isBlank()) return custom;
        return nickname != null ? nickname : "";
    }

    /** {@code current} showing what {@code data} holds. */
    private static Model apply(Model current, Data data) {
        Query query = data.query();
        Summary summary = data.summary() != null ? data.summary() : current.summary();
        return new Model(current.ownerUuid(), current.ownerName(), current.ladders(), query.ladderId(), summary,
                data.page().matches(), query.page(), query.cursor(), data.page().nextCursor(), query.backStack(),
                null, 1, "");
    }

    /**
     * Loads {@code query} off the game thread and feeds the result back as an event. The
     * dialog keeps showing {@code model} meanwhile; a result that arrives after the dialog moved
     * on, or after the player asked for something newer, is dropped.
     */
    private UpdateResult<Model> load(Model model, Query query) {
        String owner = model.ownerUuid();
        return UpdateResult.of(model).effect(LOAD, (Dispatcher<Event> dialog) ->
                async.supply(() -> fetch(query, owner)).thenMain((data, error) -> {
                    if (error != null) {
                        Log.err("Failed to load the matches of " + owner + " on ladder " + query.ladderId(), error);
                    }
                    dialog.dispatch(error == null ? new Event.Loaded(data) : new Event.LoadFailed());
                }));
    }

    private UpdateResult<Model> loadMatch(Model model, MatchRecord row) {
        return UpdateResult.of(model).effect(LOAD, (Dispatcher<Event> dialog) ->
                async.supply(() -> {
                    Ladder ladder = menu.ladder(row.ladder());
                    return ladder == null ? null : ladder.match(row.matchId()).orElse(null);
                }).thenMain((match, error) -> {
                    if (error != null) {
                        Log.err("Failed to load match " + row.id(), error);
                    }
                    dialog.dispatch(match != null ? new Event.MatchLoaded(match) : new Event.LoadFailed());
                }));
    }

    // =========================================================================
    // Events
    // =========================================================================

    @Override
    public UpdateResult<Model> update(Model model, Event event, ControllerContext ctx) {
        return switch (event) {
            case Event.SelectLadder(String ladderId) -> {
                boolean known = model.ladders().stream().anyMatch(tab -> tab.id().equals(ladderId));
                if (!known || ladderId.equals(model.ladderId())) {
                    yield UpdateResult.of(model);
                }
                yield load(model, Query.first(ladderId));
            }
            case Event.NextPage() -> {
                if (model.open() != null || model.nextCursor() == null) {
                    yield UpdateResult.of(model);
                }
                Deque<String> stack = new ArrayDeque<>(model.backStack());
                stack.addLast(model.cursor() == null ? FIRST_PAGE : model.cursor());
                yield load(model, new Query(model.ladderId(), model.page() + 1, model.nextCursor(), stack, false));
            }
            case Event.PrevPage() -> {
                if (model.open() != null || model.backStack().isEmpty()) {
                    yield UpdateResult.of(model);
                }
                Deque<String> stack = new ArrayDeque<>(model.backStack());
                String previous = stack.pollLast();
                yield load(model, new Query(model.ladderId(), model.page() - 1,
                        FIRST_PAGE.equals(previous) ? null : previous, stack, false));
            }
            case Event.Refresh() -> load(model, Query.first(model.ladderId()));
            case Event.OpenMatch(int index) -> {
                if (index < 0 || index >= model.matches().size()) {
                    yield UpdateResult.of(model);
                }
                yield loadMatch(model, model.matches().get(index));
            }
            case Event.MatchLoaded(MatchRecord match) -> UpdateResult.rerender(model.withOpen(match, 1));
            case Event.ParticipantsPage(int page) -> {
                if (model.open() == null) {
                    yield UpdateResult.of(model);
                }
                int pages = participantPages(model.open());
                yield UpdateResult.rerender(model.withOpen(model.open(), Math.clamp(page, 1, pages)));
            }
            case Event.BackToList() -> UpdateResult.rerender(model.withOpen(null, 1));
            case Event.InspectPlayer(int index) -> {
                MatchRecord open = model.open();
                List<MatchParticipant> participants = open == null ? List.of() : participants(open);
                if (index < 0 || index >= participants.size()) {
                    yield UpdateResult.of(model);
                }
                menu.inspect(session, participants.get(index).uuid(), () -> menu.reopen(session, this, model));
                yield UpdateResult.of(model);
            }
            case Event.Loaded(Data data) -> {
                Model loaded = apply(model, data);
                // Turning a page changes the list only; anything else may change the header as well.
                boolean pageOnly = data.summary() == null && model.open() == null
                        && Objects.equals(model.ladderId(), loaded.ladderId());
                yield pageOnly
                        ? UpdateResult.patch(loaded, Screen.slots(SLOT_LIST, SLOT_PAGER))
                        : UpdateResult.rerender(loaded);
            }
            case Event.LoadFailed() -> UpdateResult.rerender(model.withFeedback(
                    "[scarlet]" + Iconc.warning + "[] " + t(locale(session), "match-history-load-failed")));
            case Event.Back() -> {
                Runnable previous = session.popHistory();
                if (previous == null) {
                    yield UpdateResult.of(model);
                }
                if (ctx != null) {
                    ctx.post(previous);
                } else {
                    previous.run();
                }
                yield UpdateResult.close(model);
            }
            case Event.Close() -> UpdateResult.close(model);
        };
    }

    private static final ActionRouter<Event> ACTIONS = ActionRouter.<Event>create()
            .on("action:close", Event.Close::new)
            .on("action:page:next", Event.NextPage::new)
            .on("action:page:prev", Event.PrevPage::new)
            .on("action:refresh", Event.Refresh::new)
            .on("action:list", Event.BackToList::new)
            .on("action:back", Event.Back::new)
            .prefix("action:ladder:", Event.SelectLadder::new)
            .prefixInt("action:match:", Event.OpenMatch::new)
            .prefixInt("action:players:", Event.ParticipantsPage::new)
            .prefixInt("action:player:", Event.InspectPlayer::new);

    @Override
    public Event parseEvent(MenuResult result) {
        return ACTIONS.parse(result);
    }

    /** The participants of a match in the order they are shown: by team and place, best first. */
    public static List<MatchParticipant> participants(MatchRecord match) {
        Comparator<MatchParticipant> order = Comparator.comparingInt(MatchParticipant::placement)
                .thenComparing(p -> p.team() == null ? 0 : p.team())
                .thenComparing(MatchParticipant::counted, Comparator.reverseOrder())
                .thenComparing(MatchParticipant::ratingAfter, Comparator.reverseOrder())
                .thenComparing(MatchParticipant::uuid);
        return match.participants().stream().sorted(order).toList();
    }

    static int participantPages(MatchRecord match) {
        return Math.max(1, (match.participants().size() + PARTICIPANTS_PER_PAGE - 1) / PARTICIPANTS_PER_PAGE);
    }

    @Override
    public VNode render(Model model) {
        return Screen.each(screen -> view.window(model, screen, session));
    }
}
