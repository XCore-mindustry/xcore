package admintools.auth;

import admintools.auth.AuthSnapshot.Mode;
import admintools.client.ui.LocalModal;
import mindustry.gen.Iconc;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.kit.TextWidth;
import org.xcore.ui.runtime.RenderContext;

import java.util.ArrayList;
import java.util.List;

final class AuthView {
    private AuthView() {}

    static VNode render(AuthSnapshot state, Screen screen, RenderContext ctx) {
        float width = screen.width();
        return Kit.window(window -> {
            LocalModal.header(window, width, Accent.GOLD, Iconc.lock + " " + t(ctx, "title"), "auth.close");
            Kit.body(window, screen, body -> {
                switch (state.mode()) {
                    case OFFLINE -> body.add(Kit.note(width, t(ctx, "offline")));
                    case WAITING -> body.add(Kit.note(width, t(ctx, "waiting")));
                    case ADMIN -> body.add(Kit.note(width, t(ctx, "already_authed")));
                    case NO_ROLE -> body.add(Kit.card(width, (card, inner) -> {
                        account(card, inner, state, ctx);
                        card.add(Kit.text(t(ctx, "no_admin_role"), inner));
                    }));
                    case UNLINKED, REQUESTING_CODE -> body.add(Kit.card(width, Accent.GOLD, t(ctx, "link_title"),
                            (card, inner) -> card.add(Kit.text(t(ctx, state.mode() == Mode.UNLINKED
                                    ? "not_linked_desc" : "generating_code"), inner))));
                    case CODE -> body.add(code(width, state, ctx));
                    case LOGIN -> body.add(form(width, state, ctx));
                    case SENDING -> body.add(Kit.note(width, t(ctx, "authenticating")));
                }
            });
            window.slot(AuthController.FEEDBACK, slot -> {
                if (state.error() != null) {
                    slot.add(Kit.feedback(width, t(ctx, state.error(), AuthManager.MIN_PASSWORD_LENGTH), false));
                }
            }).row();
            window.add(Kit.bar(width, actions(state, ctx)));
        });
    }

    private static VNode code(float width, AuthSnapshot state, RenderContext ctx) {
        return Kit.card(width, Accent.GOLD, t(ctx, "link_title"), (card, inner) -> {
            card.add(Kit.text(t(ctx, "link_instruct"), inner)).row();
            card.space(l -> l.height(Kit.GAP)).row();
            card.add(Kit.band(inner, Kit.INSET, Kit.MARGIN, "[accent]/link "
                    + TextWidth.breakWords(TextWidth.escape(state.linkCode()), inner - 2 * Kit.MARGIN) + "[]")).row();
            card.slot(AuthController.TIMER, timer -> {
                timer.layout(l -> l.padTop(Kit.GAP));
                long seconds = state.remainingSeconds();
                String label = t(ctx, "code_valid_time", twoDigits(seconds / 60), twoDigits(seconds % 60));
                timer.add(Kit.text(label, inner));
            }).row();
            card.add(Kit.text(t(ctx, "waiting_bot"), inner));
        });
    }

    private static String twoDigits(long number) {
        return number < 10 ? "0" + number : String.valueOf(number);
    }

    private static VNode form(float width, AuthSnapshot state, RenderContext ctx) {
        return Kit.card(width, (card, inner) -> {
            account(card, inner, state, ctx);
            if (!state.passwordSet()) card.add(Kit.text(t(ctx, "setup_hint"), inner)).row();
            card.add(Ui.table(slot -> slot.id("auth.input").layout(l ->
                    l.width(inner).height(Kit.FIELD_HEIGHT).padBottom(Kit.GAP)))).row();
            if (state.trusted()) {
                choice(card, inner, "auth.remember", t(ctx, "remember_device"), state.remember());
                choice(card, inner, "auth.auto", t(ctx, "auto_login"), state.remember() && state.autoLogin());
            } else {
                card.add(Kit.text(t(ctx, "manual_only"), inner));
            }
        });
    }

    private static void account(Ui.TableBuilder card, float inner, AuthSnapshot state, RenderContext ctx) {
        String text = state.username().isEmpty() ? t(ctx, "subtitle_default")
                : t(ctx, "linked_as", TextWidth.escape(state.username()));
        card.add(Kit.text(TextWidth.breakWords(text, inner), inner)).row();
    }

    private static void choice(Ui.TableBuilder card, float width, String id, String label, boolean checked) {
        card.check(Text.raw(label), box -> box.id(id).checked(checked)
                .layout(l -> l.width(width).minHeight(Kit.FIELD_HEIGHT))).row();
    }

    private static List<Kit.Action> actions(AuthSnapshot state, RenderContext ctx) {
        var actions = new ArrayList<Kit.Action>();
        actions.add(new Kit.Action(ctx.t("admintools.close"), "auth.close"));
        switch (state.mode()) {
            case ADMIN -> actions.add(new Kit.Action("[scarlet]" + t(ctx, "logout") + "[]", "auth.logout"));
            case LOGIN -> actions.add(new Kit.Action(t(ctx, state.passwordSet() ? "login" : "create"), "auth.login"));
            case UNLINKED -> actions.add(new Kit.Action(t(ctx, "get_link_code"), "auth.request"));
            case REQUESTING_CODE, CODE -> {
                actions.add(new Kit.Action(ctx.t("admintools.cancel"), "auth.cancel"));
                if (state.mode() == Mode.CODE) actions.add(new Kit.Action(t(ctx, "copy"), "auth.copy"));
            }
            case NO_ROLE, WAITING -> actions.add(new Kit.Action(t(ctx, "refresh"), "auth.refresh"));
            default -> {}
        }
        return actions;
    }

    private static String t(RenderContext ctx, String key, Object... args) {
        return ctx.resolver().formatPositional("admintools.auth." + key, args);
    }
}
