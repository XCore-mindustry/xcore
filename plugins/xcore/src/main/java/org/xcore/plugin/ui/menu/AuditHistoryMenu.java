package org.xcore.plugin.ui.menu;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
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

    @Inject
    public AuditHistoryMenu(TomlSecretsConfig secretsConfig,
                            SessionService sessionService,
                            AuditService auditService,
                            MenuService menuService) {
        super(secretsConfig, sessionService);
        this.auditService = auditService;
        this.menuService = menuService;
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

        var controller = new AuditHistoryUiController(auditService, sessionService, session, targetData);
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
