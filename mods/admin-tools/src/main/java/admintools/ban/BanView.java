package admintools.ban;

import admintools.client.ui.LocalModal;
import mindustry.gen.Iconc;
import org.xcore.ui.Text;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.kit.TextWidth;
import org.xcore.ui.runtime.RenderContext;

import java.util.ArrayList;
import java.util.List;

final class BanView {
    private BanView() {}

    static VNode render(BanModel model, Screen screen, RenderContext ctx) {
        float width = screen.width();
        var draft = model.draft();
        return Kit.window(window -> {
            LocalModal.header(window, width, Accent.RED,
                    Iconc.hammer + " " + ctx.t("admintools.dialog.ban_title"), "ban.cancel");
            Kit.body(window, screen, body -> {
                body.add(Kit.card(width, (card, inner) -> {
                    String name = model.target().name().replace('\n', ' ').replace('\r', ' ');
                    if (!name.isEmpty()) card.add(Kit.text(TextWidth.breakWords("[white]" + name + "[]", inner), inner)).row();
                    card.add(Kit.text("[lightgray]PID [white]" + model.target().pid(), inner));
                })).row();
                body.add(Kit.card(width, (card, inner) -> {
                    card.add(Kit.text(ctx.t("admintools.ban.reason"), inner)).row();
                    card.slot(BanController.REASONS, slot -> {
                        slot.layout(l -> l.padTop(Kit.BAND_MARGIN));
                        List<Kit.Option> options = new ArrayList<>();
                        for (String id : BanModel.REASONS) {
                            options.add(new Kit.Option(ctx.t("admintools.ban.chip." + id), "reason." + id,
                                    draft.reason().equals(ctx.t("admintools.ban.reason." + id))));
                        }
                        Kit.options(slot, inner, null, options);
                    }).row();
                    card.field("ban.reason", field -> field.value(draft.reason()).maxLength(1000)
                            .layout(l -> l.width(inner).height(Kit.FIELD_HEIGHT)));
                })).row();
                body.add(Kit.card(width, (card, inner) -> {
                    card.add(Kit.text(ctx.t("admintools.ban.duration"), inner)).row();
                    card.slot(BanController.DURATIONS, slot -> {
                        slot.layout(l -> l.padTop(Kit.BAND_MARGIN));
                        List<Kit.Option> options = new ArrayList<>();
                        for (String value : BanModel.DURATIONS) {
                            options.add(new Kit.Option(ctx.t("admintools.ban.time." + value), "duration." + value,
                                    draft.duration().equals(value)));
                        }
                        Kit.options(slot, inner, null, options);
                    }).row();
                    card.field("ban.duration", field -> field.value(draft.duration()).hint("1d, 1h30m").maxLength(64)
                            .layout(l -> l.width(inner).height(Kit.FIELD_HEIGHT)));
                })).row();
                body.add(Kit.card(width, (card, inner) -> {
                    card.check(Text.t("admintools.ban.rollback"), check -> check.id("ban.rollback")
                            .checked(draft.rollback()).layout(l -> l.width(inner).height(Kit.FIELD_HEIGHT).align("left"))).row();
                    card.add(Kit.text("[lightgray]" + ctx.t("admintools.ban.rollback_note") + "[]", inner));
                }));
            });
            window.slot(BanController.FEEDBACK, slot -> {
                if (model.message() != null) slot.add(Kit.feedback(width, ctx.t(model.message()), false));
            }).row();
            window.add(Kit.bar(width, List.of(
                    new Kit.Action(ctx.t("admintools.cancel"), "ban.cancel"),
                    new Kit.Action("[#" + Accent.RED.color() + "]" + Iconc.hammer + " " + ctx.t("admintools.action.ban") + "[]", "ban.submit"))));
        });
    }
}
