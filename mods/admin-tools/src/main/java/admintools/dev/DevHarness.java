package admintools.dev;

import admintools.ban.BanManager;
import admintools.ban.BanTransport;
import admintools.UIController;
import admintools.history.HistoryEntry;
import admintools.history.HistoryPage;
import admintools.history.HistoryWire;
import admintools.input.FreeCamController;
import admintools.ui.components.ToastManager;
import arc.Core;
import arc.scene.Element;
import arc.Events;
import arc.files.Fi;
import arc.input.KeyCode;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.ui.Dialog;
import arc.util.Log;
import arc.util.ScreenUtils;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Icon;

/**
 * Universal developer and automated test harness for AdminTools.
 * <p>
 * Zero-overhead in production: this class is dynamically loaded via reflection
 * only when explicit dev system properties (admintools.screen, admintools.dev, admintools.screenshot)
 * are supplied, and is stripped from the release JAR when building with -Prelease.
 */
public class DevHarness {
    private static boolean initialized = false;
    private static UIController ui;

    public static void init(UIController controller) {
        if (initialized)
            return;
        initialized = true;
        ui = controller;

        Log.info("[DevHarness] Initializing AdminTools developer harness...");

        configureDisplay();
        setupKeyListeners();

        String screen = System.getProperty("admintools.screen");
        String screenshotPath = System.getProperty("admintools.screenshot");

        if (screen != null && !screen.isEmpty()) {
            Time.runTask(20f, () -> {
                applyScreen(screen);

                if (screenshotPath != null && !screenshotPath.isEmpty()) {
                    int delay = Integer.getInteger("admintools.delay", 30);
                    boolean autoExit =
                            !"false".equalsIgnoreCase(System.getProperty("admintools.exit", "true"));
                    scheduleScreenshot(screenshotPath, delay, autoExit);
                }
            });
        } else if (screenshotPath != null && !screenshotPath.isEmpty()) {
            int delay = Integer.getInteger("admintools.delay", 30);
            boolean autoExit = !"false".equalsIgnoreCase(System.getProperty("admintools.exit", "true"));
            scheduleScreenshot(screenshotPath, delay, autoExit);
        }
    }

    private static void configureDisplay() {
        String mobileProp = System.getProperty("admintools.mobile");
        if (mobileProp != null) {
            boolean isLandscape = "landscape".equalsIgnoreCase(mobileProp)
                    || Boolean.getBoolean("admintools.mobile.landscape");
            boolean isMobile = "true".equalsIgnoreCase(mobileProp)
                    || "portrait".equalsIgnoreCase(mobileProp) || isLandscape;

            if (isMobile) {
                Vars.mobile = true;
                Core.app.post(() -> {
                    if (isLandscape) {
                        Core.graphics.setWindowSize(800, 420);
                    } else {
                        Core.graphics.setWindowSize(480, 800);
                    }
                });
            }
        }

        int customWidth = Integer.getInteger("admintools.width", 0);
        int customHeight = Integer.getInteger("admintools.height", 0);
        if (customWidth > 0 && customHeight > 0) {
            Core.app.post(() -> Core.graphics.setWindowSize(customWidth, customHeight));
        }
    }

    private static void setupKeyListeners() {
        Core.scene.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, KeyCode keycode) {
                if (keycode == KeyCode.f8) {
                    showDevMenu();
                    return true;
                }
                return false;
            }
        });
    }

    public static void applyScreen(String screen) {
        Log.info("[DevHarness] Applying mock screen: @", screen);
        // Window state persists between runs; every scene starts from expanded windows.
        for (var window : new admintools.ui.window.FloatingWindow[]{ui.historyWindow, ui.portalWindow}) {
            window.ensureRestored();
            if (window.isCollapsed()) window.toggleCollapse();
        }
        switch (screen.toLowerCase()) {
            case "rollback", "rollback-setup" -> {
                ui.historyWindow.hide();
                ui.portalWindow.hide();
                admintools.rollback.RollbackDemo.show(ui.windowManager.getWindow("rollback"), screen.equals("rollback"));
            }
            case "local" -> {
                BanChecks.run();
                AuthChecks.run();
                LocalUiChecks.run();
            }
            case "portal" -> {
                ui.portalWindow.show();
                ui.portalWindow.setPosition(40f, 100f);
                ui.portalWindow.clampToBounds();
            }
            case "history" -> {
                mockHistoryData();
                ui.historyWindow.show();
                ui.historyWindow.setPosition(40f, 120f);
                ui.historyWindow.clampToBounds();
            }
            case "collapsed" -> {
                mockHistoryData();
                ui.historyWindow.show();
                ui.historyWindow.setPosition(40f, 40f);
                ui.historyWindow.clampToBounds();
                ui.portalWindow.show();
                ui.portalWindow.setPosition(40f + ui.historyWindow.getWidth() + 12f, 300f);
                ui.portalWindow.clampToBounds();
                ui.portalWindow.toggleCollapse();
            }
            case "history_detail" -> {
                mockHistoryData();
                ui.historyWindow.show();
                ui.historyWindow.setSize(460f, 620f);
                ui.historyWindow.setPosition(40f, 40f);
                ui.historyWindow.clampToBounds();
                // Rows are built on the next frames; open the second one, whose author has a PID.
                Time.runTask(60f, () -> {
                    var rows = new arc.struct.Seq<Element>();
                    ui.historyWindow.forEach(element -> {
                        if (element instanceof arc.scene.ui.Button button
                                && button.getStyle() == mindustry.ui.Styles.flatt) rows.add(button);
                    });
                    if (rows.size > 1) rows.get(1).fireClick();
                });
            }
            case "history_empty" -> {
                ui.historyWindow.show();
                ui.historyWindow.setPosition(40f, 120f);
                ui.historyWindow.clampToBounds();
            }
            case "ban" -> new BanManager(new BanTransport(() -> true,
                    (packet, payload) -> Log.info("[DevHarness] @", packet), command -> {}))
                    .receive("{\"name\":\"Griefer_Target\",\"pid\":42,\"history\":["
                            + "{\"action\":\"BAN\",\"reason\":\"Griefing the core with plastanium conveyors\","
                            + "\"admin\":\"[scarlet]Moderator\",\"duration\":604800000,\"at\":1765000000000},"
                            + "{\"action\":\"KICK\",\"reason\":\"Not Specified\",\"admin\":\"Helper\",\"at\":1764000000000},"
                            + "{\"action\":\"MUTE\",\"reason\":\"Spam\",\"admin\":\"Admin\",\"duration\":3600000,"
                            + "\"at\":1763000000000}]}");
            case "auth", "auth_code", "auth_offline", "auth_wait", "auth_new", "auth_link", "auth_admin",
                    "auth_no_role", "auth_pending", "auth_error" -> AuthScenes.show(screen);
            case "dock_collapsed" -> {
                if (!ui.windowManager.getDock().isCollapsed()) {
                    ui.windowManager.getDock().toggleCollapse();
                }
            }
            case "dock_expanded" -> {
                if (ui.windowManager.getDock().isCollapsed()) {
                    ui.windowManager.getDock().toggleCollapse();
                }
            }
            case "freecam" -> {
                FreeCamController.get().toggle();
            }
            case "all" -> {
                ToastManager.info("Info: logged out");
                ToastManager.success("Success: logged in");
                ToastManager.warn("Warning: slow server");
                ToastManager.error("Error: request refused");
                mockHistoryData();
                ui.portalWindow.show();
                ui.portalWindow.setPosition(20f, 40f);
                ui.historyWindow.show();
                ui.historyWindow.setPosition(20f + ui.portalWindow.getWidth() + 12f, 40f);
                ui.historyWindow.clampToBounds();
            }
            default -> Log.warn("[DevHarness] Unknown screen: @", screen);
        }
    }

    public static void mockHistoryData() {
        String[] players = {"Vova_Griefer", "MegaBuilder2026", "[scarlet]Suspicious[]Guy"};
        String[] actions = {"Destroy completed", "Build completed", "Configure"};
        int[] kinds = {4, 2, 6};
        var entries = new HistoryEntry[12];
        for (int i = 0; i < entries.length; i++) {
            var entry = entries[i] = new HistoryEntry();
            entry.name = players[i % 3] + (i % 3 == 2 ? "" : " [[gray]#[[white]" + (100 + i % 3));
            entry.action = actions[i % 3];
            entry.action_kind = kinds[i % 3];
            entry.block = 1 + i % 4;
            entry.destroy = i % 3 == 0;
            entry.rotation = i % 4;
            entry.valid = i % 5 != 0;
            entry.time = 70000 - i * 10L;
            entry.sequence = i + 1;
        }
        entries[0].config = "copper";
        // A configuration with no spaces exercises word breaking and the detail pager.
        entries[2].config = "x".repeat(1500);

        var hello = new HistoryPage();
        hello.version = 2;
        hello.sessionId = "dev-preview";
        ui.history.session(HistoryWire.write(hello));
        var page = new HistoryPage();
        page.version = 2;
        page.requestId = -1;
        page.sessionId = "dev-preview";
        page.entries = entries;
        page.nextCursor = "dev-cursor";
        page.truncated = true;
        ui.history.page(HistoryWire.write(page));
    }

    public static void scheduleScreenshot(String outputPath, int delayTicks, boolean autoExit) {
        Log.info("[DevHarness] Scheduling automated screenshot in @ ticks to: @", delayTicks, outputPath);

        boolean[] captured = {false};
        boolean[] ready = {false};

        Events.run(EventType.Trigger.uiDrawEnd, () -> {
            if (!ready[0] || captured[0])
                return;
            captured[0] = true;

            try {
                Fi file = Fi.get(outputPath);
                file.parent().mkdirs();
                ScreenUtils.saveScreenshot(file);
                Log.info("[DevHarness] Screenshot successfully captured to: @", file.absolutePath());
            } catch (Throwable t) {
                Log.err("[DevHarness] Failed to capture screenshot", t);
            } finally {
                if (autoExit) {
                    Log.info("[DevHarness] Auto-exit requested. Terminating game client.");
                    Time.runTask(5f, () -> Core.app.exit());
                }
            }
        });

        Time.runTask(delayTicks, () -> ready[0] = true);
    }

    public static void showDevMenu() {
        Dialog dialog = new Dialog("AdminTools Dev Menu");
        dialog.title.setColor(mindustry.graphics.Pal.accent);

        dialog.cont.table(t -> {
            t.defaults().size(220f, 40f).pad(4f);

            t.button("Portal Window", Icon.host, () -> applyScreen("portal")).row();
            t.button("Tile History", Icon.book, () -> applyScreen("history")).row();
            t.button("Ban Dialog", Icon.cancel, () -> applyScreen("ban")).row();
            t.button("Auth Dialog", Icon.lock, () -> applyScreen("auth")).row();
            t.button("Toggle Dock Collapse", Icon.move, () -> ui.windowManager.getDock().toggleCollapse())
                    .row();
            t.button("Toggle FreeCam HUD", Icon.eye, () -> FreeCamController.get().toggle()).row();

            t.button("Capture Screenshot", Icon.save, () -> {
                 String path = "/tmp/admintools_dev_" + System.currentTimeMillis() + ".png";
                 scheduleScreenshot(path, 2, false);
             }).row();
        });

        dialog.addCloseButton();
        dialog.show();
    }
}
