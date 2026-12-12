package org.xcore.plugin.ui.menu;

import arc.util.Log;
import lombok.RequiredArgsConstructor;
import lombok.With;
import mindustry.gen.Iconc;
import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.model.AuditAction;
import org.xcore.plugin.model.AuditActorType;
import org.xcore.plugin.model.AuditCursor;
import org.xcore.plugin.model.AuditRecord;
import org.xcore.plugin.model.AuditRecordSummary;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.Slice;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.service.moderation.AuditService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.ui.VNode;
import org.xcore.ui.runtime.ActionRouter;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.Dispatcher;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Set;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * A player's audit history ({@code /audit}): the sanctions they received or, for an admin, the
 * actions they took, a page of records at a time, and one record opened in the dialog.
 * {@link AuditHistoryView} lays it out.
 */
@RequiredArgsConstructor
public class AuditHistoryUiController implements UiController<AuditHistoryUiController.AuditHistoryModel, AuditHistoryUiController.AuditHistoryEvent> {

    public static final SlotKey<Object> SLOT_HEADER     = SlotKey.of("slot_audit_header");
    public static final SlotKey<Object> SLOT_TABS       = SlotKey.of("slot_audit_tabs");
    public static final SlotKey<Object> SLOT_LIST       = SlotKey.of("slot_audit_list");
    public static final SlotKey<Object> SLOT_PAGINATION = SlotKey.of("slot_audit_pagination");

    public static final int RECORDS_PER_PAGE = 8;
    /** The key of the record load: opening another record supersedes the one before. */
    private static final String INSPECT = "inspect";

    public enum AuditViewMode {
        TARGET,
        ACTOR
    }

    public enum ActionFilter {
        ALL(null),
        BANS(Set.of(AuditAction.BAN, AuditAction.UNBAN)),
        MUTES(Set.of(AuditAction.MUTE, AuditAction.UNMUTE)),
        WARNS(Set.of(AuditAction.WARN, AuditAction.KICK)),
        OTHER(Set.of(AuditAction.NOTE, AuditAction.QUARANTINE, AuditAction.UNQUARANTINE, AuditAction.MERGE));

        private final Set<AuditAction> actions;

        ActionFilter(Set<AuditAction> actions) {
            this.actions = actions;
        }

        public boolean matches(AuditAction action) {
            return actions == null || (action != null && actions.contains(action));
        }
    }

    public enum ViewScreen {
        LIST,
        DETAILS
    }

    public record AuditHistoryModel(
            String viewerUuid,
            boolean isViewerAdmin,
            String targetUuid,
            int targetPid,
            String targetNickname,
            String targetDiscordId,
            String targetColorHex,
            AuditViewMode mode,
            @With ActionFilter actionFilter,
            ViewScreen screen,
            List<AuditRecordSummary> records,
            AuditCursor currentCursor,
            AuditCursor nextCursor,
            boolean hasNext,
            Deque<AuditCursor> cursorBackStack,
            int pageIndex,
            boolean isLoading,
            String inspectedAuditId,
            AuditRecord inspectedRecord,
            @With String feedbackMessage
    ) {
        public AuditHistoryModel withMode(AuditViewMode newMode) {
            return new AuditHistoryModel(
                    viewerUuid, isViewerAdmin,
                    targetUuid, targetPid, targetNickname, targetDiscordId, targetColorHex,
                    newMode, ActionFilter.ALL, ViewScreen.LIST,
                    List.of(), null, null, false, new ArrayDeque<>(), 1, false,
                    null, null, ""
            );
        }

        public AuditHistoryModel withPage(List<AuditRecordSummary> newRecords, AuditCursor current,
                                          AuditCursor next, boolean hasMore,
                                          Deque<AuditCursor> newBackStack, int newPageIndex) {
            return new AuditHistoryModel(
                    viewerUuid, isViewerAdmin,
                    targetUuid, targetPid, targetNickname, targetDiscordId, targetColorHex,
                    mode, actionFilter, ViewScreen.LIST,
                    newRecords, current, next, hasMore, newBackStack, newPageIndex, false,
                    null, null, ""
            );
        }

        public AuditHistoryModel withDetails(String auditId, AuditRecord record) {
            return new AuditHistoryModel(
                    viewerUuid, isViewerAdmin,
                    targetUuid, targetPid, targetNickname, targetDiscordId, targetColorHex,
                    mode, actionFilter, ViewScreen.DETAILS,
                    records, currentCursor, nextCursor, hasNext, cursorBackStack, pageIndex, false,
                    auditId, record, ""
            );
        }

        public AuditHistoryModel withBackToList() {
            return new AuditHistoryModel(
                    viewerUuid, isViewerAdmin,
                    targetUuid, targetPid, targetNickname, targetDiscordId, targetColorHex,
                    mode, actionFilter, ViewScreen.LIST,
                    records, currentCursor, nextCursor, hasNext, cursorBackStack, pageIndex, false,
                    null, null, ""
            );
        }
    }

    public sealed interface AuditHistoryEvent {
        record SelectMode(AuditViewMode mode) implements AuditHistoryEvent {}
        record SelectFilter(ActionFilter filter) implements AuditHistoryEvent {}
        record NextPage() implements AuditHistoryEvent {}
        record PrevPage() implements AuditHistoryEvent {}
        record Refresh() implements AuditHistoryEvent {}
        record InspectRecord(String auditId) implements AuditHistoryEvent {}
        /** The record asked for by {@link InspectRecord} has been read; {@code record} is {@code null} when it was not found. */
        record RecordLoaded(String auditId, AuditRecord record) implements AuditHistoryEvent {}
        record BackToList() implements AuditHistoryEvent {}
        record CopyAuditId(String auditId) implements AuditHistoryEvent {}
        record Back() implements AuditHistoryEvent {}
        record Close() implements AuditHistoryEvent {}
    }

    private final AuditService auditService;
    private final Async async;
    private final AuditHistoryView view;
    private final Session session;
    private final PlayerData targetData;

    public AuditHistoryModel createInitialModel(AuditViewMode mode) {
        boolean isAdmin = session.has(PermissionNodes.MODERATION_AUDIT_OTHERS);
        String viewerUuid = session.data != null ? session.data.uuid : "";

        String targetColor = PlayerSettingsUiController.resolvePlayerColorHex(session, targetData);

        var emptyModel = new AuditHistoryModel(
                viewerUuid, isAdmin,
                targetData.uuid,
                targetData.pid,
                targetData.nickname != null ? targetData.nickname : "",
                targetData.discordId != null ? targetData.discordId : "",
                targetColor,
                mode != null ? mode : AuditViewMode.TARGET,
                ActionFilter.ALL,
                ViewScreen.LIST,
                List.of(), null, null, false, new ArrayDeque<>(), 1, false,
                null, null, ""
        );

        return loadPage(emptyModel, null, 1, new ArrayDeque<>());
    }

    private AuditHistoryModel loadPage(AuditHistoryModel current, AuditCursor cursor, int pageIdx, Deque<AuditCursor> backStack) {
        Slice<AuditRecordSummary> slice;
        if (current.mode() == AuditViewMode.TARGET) {
            slice = auditService.findSummaryByTargetUuid(current.targetUuid(), cursor, RECORDS_PER_PAGE);
        } else {
            List<String> lookupIds = (current.targetDiscordId() != null && !current.targetDiscordId().isBlank())
                    ? List.of(current.targetDiscordId(), current.targetNickname())
                    : List.of(current.targetNickname());

            slice = auditService.findSummaryByActor(AuditActorType.PLAYER_ADMIN, lookupIds, cursor, RECORDS_PER_PAGE);
        }

        List<AuditRecordSummary> items = slice != null && slice.items() != null ? slice.items() : List.of();
        boolean hasMore = slice != null && slice.hasNext();
        AuditCursor nextCursor = slice != null ? slice.nextCursor() : null;

        return current.withPage(items, cursor, nextCursor, hasMore, backStack, pageIdx);
    }

    @Override
    public UpdateResult<AuditHistoryModel> update(AuditHistoryModel model, AuditHistoryEvent event, ControllerContext ctx) {
        return switch (event) {
            case AuditHistoryEvent.SelectMode(var newMode) -> {
                if (!model.isViewerAdmin() || newMode == model.mode()
                        || !session.has(PermissionNodes.MODERATION_AUDIT_OTHERS)) {
                    yield UpdateResult.of(model);
                }
                AuditHistoryModel switched = model.withMode(newMode);
                AuditHistoryModel loaded = loadPage(switched, null, 1, new ArrayDeque<>());
                yield UpdateResult.patch(loaded, Screen.slots(SLOT_HEADER, SLOT_TABS, SLOT_LIST, SLOT_PAGINATION));
            }

            case AuditHistoryEvent.SelectFilter(var filter) -> {
                AuditHistoryModel updated = model.withActionFilter(filter).withFeedbackMessage("");
                yield UpdateResult.patch(updated, Screen.slots(SLOT_TABS, SLOT_LIST));
            }

            case AuditHistoryEvent.NextPage() -> {
                if (!model.hasNext() || model.nextCursor() == null) {
                    yield UpdateResult.of(model);
                }
                Deque<AuditCursor> newStack = new ArrayDeque<>(model.cursorBackStack());
                newStack.addLast(model.currentCursor());
                AuditHistoryModel loaded = loadPage(model, model.nextCursor(), model.pageIndex() + 1, newStack);
                yield UpdateResult.patch(loaded, Screen.slots(SLOT_LIST, SLOT_PAGINATION));
            }

            case AuditHistoryEvent.PrevPage() -> {
                if (model.cursorBackStack().isEmpty()) {
                    yield UpdateResult.of(model);
                }
                Deque<AuditCursor> newStack = new ArrayDeque<>(model.cursorBackStack());
                AuditCursor prevCursor = newStack.pollLast();
                AuditHistoryModel loaded = loadPage(model, prevCursor, Math.max(1, model.pageIndex() - 1), newStack);
                yield UpdateResult.patch(loaded, Screen.slots(SLOT_LIST, SLOT_PAGINATION));
            }

            case AuditHistoryEvent.Refresh() -> {
                AuditHistoryModel refreshed = loadPage(model, model.currentCursor(), model.pageIndex(), model.cursorBackStack());
                yield UpdateResult.patch(refreshed, Screen.slots(SLOT_LIST, SLOT_PAGINATION));
            }

            case AuditHistoryEvent.InspectRecord(String auditId) -> {
                if (auditId == null || auditId.isBlank()) {
                    yield UpdateResult.of(model);
                }
                yield UpdateResult.of(model).effect(INSPECT, (Dispatcher<AuditHistoryEvent> dialog) ->
                        async.onMain(auditService.findByAuditIdAsync(auditId), (record, error) -> {
                            if (!Async.isPlayerOnline(session.player)) {
                                return; // The viewer left while the record was being read.
                            }
                            if (error != null) {
                                Log.err("Failed to read audit record " + auditId, error);
                            }
                            dialog.dispatch(new AuditHistoryEvent.RecordLoaded(auditId,
                                    error == null ? record.orElse(null) : null));
                        }));
            }

            case AuditHistoryEvent.RecordLoaded(String auditId, AuditRecord record) -> {
                if (record == null) {
                    String err = t(session, "error-processing-request");
                    yield UpdateResult.patch(model.withFeedbackMessage("[scarlet]" + Iconc.warning + " " + err + "[]"), Screen.slots(SLOT_HEADER));
                }
                yield UpdateResult.rerender(model.withDetails(auditId, record));
            }

            case AuditHistoryEvent.BackToList() -> {
                yield UpdateResult.rerender(model.withBackToList());
            }

            case AuditHistoryEvent.CopyAuditId(String auditId) -> {
                if (session.player != null && auditId != null) {
                    session.player.sendMessage("[accent]" + t(session, "audit-menu-field-id") + ": [white]" + auditId);
                }
                String msg = t(session, "audit-menu-copy-id-success", args("auditId", auditId));
                yield UpdateResult.patch(model.withFeedbackMessage("[lime]" + Iconc.ok + " " + msg + "[]"), Screen.slots(SLOT_HEADER));
            }

            case AuditHistoryEvent.Back() -> {
                // If in details dossier, step back to list screen
                if (model.screen() == ViewScreen.DETAILS) {
                    yield UpdateResult.rerender(model.withBackToList());
                }

                // If on list screen, return to previous UI screen via session stack
                if (session.hasHistory()) {
                    Runnable prev = session.popHistory();
                    if (prev != null) {
                        if (ctx != null) {
                            ctx.post(prev);
                        } else {
                            prev.run();
                        }
                        yield UpdateResult.close(model);
                    }
                }
                yield UpdateResult.close(model);
            }

            case AuditHistoryEvent.Close() -> UpdateResult.close(model);
        };
    }

    private static final ActionRouter<AuditHistoryEvent> ACTIONS = ActionRouter.<AuditHistoryEvent>create()
            .on("action:close", AuditHistoryEvent.Close::new)
            .on("action:back", AuditHistoryEvent.Back::new)
            .on("action:back_to_list", AuditHistoryEvent.BackToList::new)
            .on("action:page:next", AuditHistoryEvent.NextPage::new)
            .on("action:page:prev", AuditHistoryEvent.PrevPage::new)
            .on("action:refresh", AuditHistoryEvent.Refresh::new)
            .prefix("action:mode:", name -> {
                AuditViewMode mode = constant(AuditViewMode.class, name);
                return mode == null ? null : new AuditHistoryEvent.SelectMode(mode);
            })
            .prefix("action:filter:", name -> {
                ActionFilter filter = constant(ActionFilter.class, name);
                return filter == null ? null : new AuditHistoryEvent.SelectFilter(filter);
            })
            .prefix("action:inspect:", AuditHistoryEvent.InspectRecord::new)
            .prefix("action:copy_id:", AuditHistoryEvent.CopyAuditId::new);

    @Override
    public AuditHistoryEvent parseEvent(MenuResult result) {
        return ACTIONS.parse(result);
    }

    /** The constant {@code name} names, or {@code null} for a name that is not one. */
    private static <T extends Enum<T>> T constant(Class<T> type, String name) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    @Override
    public VNode render(AuditHistoryModel model) {
        return Screen.each(screen -> view.window(model, screen, session));
    }
}
