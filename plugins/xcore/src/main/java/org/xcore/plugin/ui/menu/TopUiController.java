package org.xcore.plugin.ui.menu;

import arc.util.Log;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.integration.top.LeaderboardEntry;
import org.xcore.plugin.integration.top.LeaderboardPage;
import org.xcore.plugin.integration.top.LeaderboardPageRequest;
import org.xcore.plugin.integration.top.TopCategoryProvider;
import org.xcore.plugin.integration.top.TopCategoryRegistry;
import org.xcore.plugin.integration.top.TopScope;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.ActionRouter;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.Dispatcher;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

import static org.xcore.plugin.ui.kit.Texts.locale;

/**
 * The leaderboard ({@code /top}, {@code /lb}): a tab per category, the players of a page as rows
 * that open a profile, the viewer's own place under the list. {@link TopView} lays it out once
 * per {@link Screen}; turning a page patches the list, the place and the pager.
 */
@RequiredArgsConstructor
public class TopUiController implements UiController<TopUiController.TopModel, TopUiController.TopEvent> {

    public static final SlotKey<Object> SLOT_ENTRIES = SlotKey.of("slot_top_entries");
    public static final SlotKey<Object> SLOT_SELF_RANK = SlotKey.of("slot_top_self_rank");
    public static final SlotKey<Object> SLOT_PAGINATION = SlotKey.of("slot_top_pagination");

    public static final int PLAYERS_PER_PAGE = 10;
    public static final String FIRST_PAGE_CURSOR_TOKEN = "__first__";

    public record CategoryTab(
            String id,
            String displayName,
            String iconGlyph,
            int priority
    ) {}

    /**
     * Leaderboard view state.
     *
     * <p>No device or orientation flags live here. The server cannot know either one —
     * {@code ConnectPacket} carries only {@code mobile}, and the camera dimensions in
     * {@code clientSnapshot} describe the world view rather than the screen — so anything the
     * dialog needs to adapt is expressed in the tree and resolved by the client (see {@link Screen}).
     *
     * @param scopes          the selected category's leaderboards, empty when it has only one
     * @param selectedScopeId the scope on screen, {@code null} when the category has only one
     */
    public record TopModel(
            String viewerUuid,
            String selectedCategoryId,
            List<CategoryTab> categories,
            List<TopScope> scopes,
            String selectedScopeId,
            int currentPage,
            int totalPages,
            Long totalEntries,
            Integer selfRank,
            String selfPrimaryValue,
            List<LeaderboardEntry> entries,
            boolean hasNext,
            String currentCursor,
            String nextCursor,
            Deque<String> cursorBackStack
    ) {
    }

    /**
     * One leaderboard page to load.
     *
     * @param scopeId    {@code null} for the category's current scope
     * @param cursor     {@code null} for the first page
     * @param backStack  cursors of the pages before this one
     * @param withScopes whether the category's scopes must be (re)read as well
     */
    public record TopQuery(String categoryId, String scopeId, int page, String cursor, Deque<String> backStack,
                           boolean withScopes) {
        public TopQuery {
            page = Math.max(1, page);
            backStack = backStack == null ? new ArrayDeque<>() : new ArrayDeque<>(backStack);
        }
    }

    /**
     * What storage returned for a {@link TopQuery}.
     *
     * @param scopes {@code null} when the query did not ask for them
     */
    public record TopData(TopQuery query, List<TopScope> scopes, LeaderboardPage page) {
    }

    public sealed interface TopEvent {
        record SelectCategory(String categoryId) implements TopEvent {}
        record SelectScope(String scopeId) implements TopEvent {}
        record NextPage() implements TopEvent {}
        record PrevPage() implements TopEvent {}
        record Refresh() implements TopEvent {}
        /** Names the player by their place: what a button carries is sent to the client, and a UUID must not be. */
        record InspectPlayer(int rank) implements TopEvent {}
        /** A page requested by an earlier event has arrived from storage. */
        record Loaded(TopData data) implements TopEvent {}
        /** A player inspected while offline has been read from storage. */
        record TargetLoaded(PlayerData target) implements TopEvent {}
        record Close() implements TopEvent {}
    }

    private final TopMenu topMenu;
    private final TopCategoryRegistry categoryRegistry;
    private final PlayerMenu playerMenu;
    private final SessionService sessionService;
    private final Async async;
    private final TopView view;
    private final Session session;

    /** The query that opens the menu; a blank category means the first tab. */
    public TopQuery query(String categoryId, String scopeId, int page, String cursor, Deque<String> backStack) {
        String category = categoryId;
        if (category == null || category.isBlank()) {
            List<CategoryTab> tabs = resolveCategoryTabs(locale(session));
            category = tabs.isEmpty() ? "PLAYTIME" : tabs.getFirst().id();
        }
        return new TopQuery(category, scopeId, page, cursor, backStack, true);
    }

    /**
     * Reads a page, and the category's scopes when asked to. Blocks on storage and touches
     * nothing viewer-specific, so it runs off the game thread.
     */
    public TopData fetch(TopQuery query, PlayerData viewer) {
        TopCategoryProvider provider = provider(query.categoryId());
        if (provider == null) {
            return new TopData(query, query.withScopes() ? List.of() : null, LeaderboardPage.empty(query.page()));
        }

        List<TopScope> scopes = null;
        if (query.withScopes()) {
            try {
                scopes = provider.scopes();
            } catch (Exception e) {
                Log.warn("Top category @ failed to list its scopes: @", query.categoryId(), e.getMessage());
            }
            scopes = scopes == null ? List.of() : List.copyOf(scopes);
        }

        LeaderboardPage page;
        try {
            page = provider.loadPage(new LeaderboardPageRequest(
                    query.categoryId(), query.page(), PLAYERS_PER_PAGE, query.cursor(), viewer, query.scopeId()));
        } catch (Exception e) {
            Log.warn("Top category @ failed to load page @: @", query.categoryId(), query.page(), e.getMessage());
            page = LeaderboardPage.empty(query.page());
        }
        return new TopData(query, scopes, page);
    }

    /** The model that opens the menu on {@code data}. */
    public TopModel model(TopData data) {
        TopModel blank = new TopModel(
                session.data != null ? session.data.uuid : "",
                data.query().categoryId(), resolveCategoryTabs(locale(session)), List.of(), null,
                1, 1, 0L, null, null,
                List.of(), false, null, null, new ArrayDeque<>()
        );
        return apply(blank, data);
    }

    /** {@code current} showing what {@code data} holds. */
    private TopModel apply(TopModel current, TopData data) {
        TopQuery query = data.query();
        LeaderboardPage page = data.page();
        boolean sameCategory = Objects.equals(current.selectedCategoryId(), query.categoryId());
        List<TopScope> scopes = data.scopes() != null ? data.scopes() : (sameCategory ? current.scopes() : List.of());

        long total = page.totalEntries() != null ? page.totalEntries() : page.entries().size();
        int pages = page.totalEntries() != null
                ? Math.max(1, (int) Math.ceil((double) page.totalEntries() / PLAYERS_PER_PAGE))
                : (page.hasNext() ? page.currentPage() + 1 : page.currentPage());

        return new TopModel(
                current.viewerUuid(), query.categoryId(), current.categories(),
                scopes, selectedScope(scopes, query.scopeId()),
                page.currentPage(), pages, total,
                page.selfRank(), selfPrimaryValue(query.categoryId(), page),
                page.entries(), page.hasNext(),
                query.cursor(), page.nextCursor(),
                query.backStack()
        );
    }

    /** The scope on screen: the one asked for when it exists, otherwise the category's current one. */
    private static String selectedScope(List<TopScope> scopes, String requested) {
        if (scopes.isEmpty()) {
            return null;
        }
        String current = scopes.getFirst().id();
        for (TopScope scope : scopes) {
            if (scope.id().equals(requested)) {
                return requested;
            }
            if (scope.current()) {
                current = scope.id();
            }
        }
        return current;
    }

    private List<CategoryTab> resolveCategoryTabs(Localization local) {
        return categoryRegistry.all().stream()
                .sorted(Comparator.comparingInt(TopCategoryProvider::priority).reversed())
                .map(p -> new CategoryTab(p.id(), safeDisplayName(p, local), resolveIcon(p.id()), p.priority()))
                .toList();
    }

    /** The viewer's own value in the category, as the category words it. */
    private String selfPrimaryValue(String categoryId, LeaderboardPage page) {
        TopCategoryProvider provider = provider(categoryId);
        if (provider == null || session.data == null) return null;
        Localization local = locale(session);

        for (LeaderboardEntry entry : page.entries()) {
            if (Objects.equals(entry.playerUuid(), session.data.uuid)) {
                return provider.formatValue(entry, local);
            }
        }
        if (page.selfPrimaryValue() != null && !page.selfPrimaryValue().isBlank()) {
            return provider.formatValue(page.selfPrimaryValue(), local);
        }
        return null;
    }

    private TopCategoryProvider provider(String categoryId) {
        return categoryRegistry.resolve(categoryId).orElse(null);
    }

    /**
     * Loads {@code query} off the game thread and feeds the result back as a
     * {@link TopEvent.Loaded}. The dialog keeps showing {@code model} meanwhile; a result
     * that arrives after the dialog moved on, or after the player asked for something newer,
     * is dropped.
     */
    private UpdateResult<TopModel> load(TopModel model, TopQuery query) {
        PlayerData viewer = session.data;
        // Keyed: a newer request supersedes this one, and applying this one after it would make it look stale.
        return UpdateResult.of(model).effect("page", (Dispatcher<TopEvent> dialog) ->
                async.supply(() -> fetch(query, viewer)).thenMain((data, error) -> {
                    if (error != null) {
                        Log.err("Failed to load top category " + query.categoryId(), error);
                        return;
                    }
                    dialog.dispatch(new TopEvent.Loaded(data));
                }));
    }

    @Override
    public UpdateResult<TopModel> update(TopModel model, TopEvent event, ControllerContext ctx) {
        return switch (event) {
            case TopEvent.SelectCategory e -> {
                if (Objects.equals(model.selectedCategoryId(), e.categoryId())) {
                    yield UpdateResult.of(model);
                }
                yield load(model, new TopQuery(e.categoryId(), null, 1, null, null, true));
            }
            case TopEvent.SelectScope e -> {
                boolean known = model.scopes().stream().anyMatch(scope -> scope.id().equals(e.scopeId()));
                if (!known || Objects.equals(model.selectedScopeId(), e.scopeId())) {
                    yield UpdateResult.of(model);
                }
                yield load(model, new TopQuery(model.selectedCategoryId(), e.scopeId(), 1, null, null, false));
            }
            case TopEvent.NextPage() -> {
                if (!model.hasNext() || model.nextCursor() == null) {
                    yield UpdateResult.of(model);
                }
                Deque<String> nextStack = new ArrayDeque<>(model.cursorBackStack());
                nextStack.addLast(model.currentCursor() == null ? FIRST_PAGE_CURSOR_TOKEN : model.currentCursor());
                yield load(model, new TopQuery(model.selectedCategoryId(), model.selectedScopeId(),
                        model.currentPage() + 1, model.nextCursor(), nextStack, false));
            }
            case TopEvent.PrevPage() -> {
                if (model.cursorBackStack().isEmpty()) {
                    yield UpdateResult.of(model);
                }
                Deque<String> prevStack = new ArrayDeque<>(model.cursorBackStack());
                String prevCursor = prevStack.pollLast();
                String targetCursor = FIRST_PAGE_CURSOR_TOKEN.equals(prevCursor) ? null : prevCursor;
                yield load(model, new TopQuery(model.selectedCategoryId(), model.selectedScopeId(),
                        Math.max(1, model.currentPage() - 1), targetCursor, prevStack, false));
            }
            case TopEvent.Refresh() -> load(model, new TopQuery(model.selectedCategoryId(), model.selectedScopeId(),
                    model.currentPage(), model.currentCursor(), model.cursorBackStack(), true));
            case TopEvent.Loaded(TopData data) -> {
                TopModel loaded = apply(model, data);
                // Turning a page changes the list only; anything else may change the header as well.
                boolean pageOnly = !data.query().withScopes()
                        && Objects.equals(model.selectedCategoryId(), loaded.selectedCategoryId())
                        && Objects.equals(model.selectedScopeId(), loaded.selectedScopeId());
                yield pageOnly
                        ? UpdateResult.patch(loaded, Screen.slots(SLOT_ENTRIES, SLOT_SELF_RANK, SLOT_PAGINATION))
                        : UpdateResult.rerender(loaded);
            }
            case TopEvent.InspectPlayer(int rank) -> {
                // A press that crossed a page change names a place no longer shown.
                String playerUuid = model.entries().stream()
                        .filter(entry -> entry.rank() == rank)
                        .map(LeaderboardEntry::playerUuid)
                        .findFirst().orElse(null);
                if (playerUuid == null) {
                    yield UpdateResult.of(model);
                }

                // If inspecting self
                if (session.data != null && Objects.equals(session.data.uuid, playerUuid)) {
                    openProfileWithReturn(model, session.data);
                    yield UpdateResult.of(model);
                }

                // If target is online
                Session online = sessionService.get(playerUuid);
                if (online != null && online.data != null) {
                    openProfileWithReturn(model, online.data);
                    yield UpdateResult.of(model);
                }

                // If target is offline -> non-blocking async load
                if (session.player == null) {
                    yield UpdateResult.of(model);
                }
                yield UpdateResult.of(model).effect("inspect", (Dispatcher<TopEvent> dialog) ->
                        async.onMainForPlayer(session.player, sessionService.getOrLoadFromDbAsync(playerUuid),
                                (player, loaded) -> {
                                    if (loaded != null) {
                                        dialog.dispatch(new TopEvent.TargetLoaded(loaded));
                                    }
                                }));
            }
            case TopEvent.TargetLoaded(PlayerData target) -> {
                openProfileWithReturn(model, target);
                yield UpdateResult.of(model);
            }
            case TopEvent.Close() -> UpdateResult.close(model);
        };
    }

    private void openProfileWithReturn(TopModel model, PlayerData target) {
        String cat = model.selectedCategoryId();
        String scope = model.selectedScopeId();
        int page = model.currentPage();
        String cursor = model.currentCursor();
        Deque<String> backStack = new ArrayDeque<>(model.cursorBackStack());

        session.pushHistory(() -> topMenu.openTopUi(session, cat, scope, page, cursor, backStack));

        playerMenu.openProfileUi(session, target);
    }

    private static final ActionRouter<TopEvent> ACTIONS = ActionRouter.<TopEvent>create()
            .on("action:close", TopEvent.Close::new)
            .on("action:page:next", TopEvent.NextPage::new)
            .on("action:page:prev", TopEvent.PrevPage::new)
            .on("action:refresh", TopEvent.Refresh::new)
            .prefix("action:tab:", TopEvent.SelectCategory::new)
            .prefix("action:scope:", TopEvent.SelectScope::new)
            .prefixInt("action:inspect:", TopEvent.InspectPlayer::new);

    @Override
    public TopEvent parseEvent(MenuResult result) {
        return ACTIONS.parse(result);
    }

    @Override
    public VNode render(TopModel model) {
        TopCategoryProvider provider = provider(model.selectedCategoryId());
        return Screen.each(screen -> view.window(model, screen, session, provider));
    }

    private static String resolveIcon(String id) {
        String upper = id != null ? id.toUpperCase() : "";
        if (upper.equals("MINI_PVP") || upper.contains("PVP")) {
            return String.valueOf(Iconc.modePvp);
        }
        if (upper.equals("PLAYTIME") || upper.contains("TIME")) {
            return String.valueOf(Iconc.refresh);
        }
        if (upper.contains("HEXED") || upper.contains("STAR") || upper.contains("ELO")) {
            return String.valueOf(Iconc.star);
        }
        return String.valueOf(Iconc.players);
    }

    private static String safeDisplayName(TopCategoryProvider provider, Localization local) {
        try {
            String name = provider.displayName(local);
            if (name != null && !name.isBlank()) return name;
        } catch (Exception ignored) {}
        return provider.id();
    }
}
