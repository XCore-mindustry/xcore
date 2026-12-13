package org.xcore.plugin.ui.menu;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.moderation.AuditService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;

@Singleton
public class AuditHistoryMenu extends Menu {

    private final AuditService auditService;
    private final MenuService menuService;
    private final Async async;
    private final AuditHistoryView view;

    @Inject
    public AuditHistoryMenu(TomlSecretsConfig secretsConfig,
                            SessionService sessionService,
                            AuditService auditService,
                            MenuService menuService,
                            Async async,
                            AuditHistoryView view) {
        super(secretsConfig, sessionService);
        this.auditService = auditService;
        this.menuService = menuService;
        this.async = async;
        this.view = view;
    }

    public void history(String viewerUuid, PlayerData targetData) {
        openHistory(viewerUuid, targetData, AuditHistoryUiController.AuditViewMode.TARGET);
    }

    public void actions(String viewerUuid, PlayerData targetData) {
        openHistory(viewerUuid, targetData, AuditHistoryUiController.AuditViewMode.ACTOR);
    }

    public void openAuditHistoryUi(Session session, PlayerData targetData, AuditHistoryUiController.AuditViewMode mode) {
        if (session == null || session.player == null || targetData == null) {
            return;
        }
        session.clear();

        var controller = new AuditHistoryUiController(auditService, async, view, session, targetData);
        var initialModel = controller.createInitialModel(mode);
        menuService.openUi(session, controller, initialModel, true);
    }

    private void openHistory(String viewerUuid, PlayerData targetData, AuditHistoryUiController.AuditViewMode mode) {
        Session session = sessionService.get(viewerUuid);
        if (session == null || session.data == null) {
            return;
        }
        openAuditHistoryUi(session, targetData, mode);
    }
}
