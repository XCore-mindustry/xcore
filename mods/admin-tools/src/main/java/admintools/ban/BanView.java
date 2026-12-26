package admintools.ban;

import admintools.client.ui.LocalModal;
import arc.util.Strings;
import mindustry.gen.Iconc;
import org.xcore.ui.Text;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.kit.TextWidth;
import org.xcore.ui.runtime.RenderContext;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class BanView {
    private BanView() {}

    /** The target's latest sanctions, so a repeat offence gets a longer term. */
    private static VNode history(List<BanModel.Past> history, float width, RenderContext ctx) {
        var date = new SimpleDateFormat("dd.MM.yy", Locale.ROOT);
        return Kit.card(width, (card, inner) -> {
            card.add(Kit.text(ctx.t("admintools.ban.history"), inner)).row();
            for (var past : history) {
                var line = new StringBuilder("[#" + Accent.RED.color() + "]" + ctx.t("admintools.ban.past." + past.action()) + "[]");
                String span = span(past, ctx.t("admintools.ban.permanent"));
                if (!span.isEmpty()) line.append(" ").append(span);
                if (past.at() > 0) line.append("  [lightgray]").append(date.format(new Date(past.at()))).append("[]");
                if (!past.admin().isEmpty()) line.append("  [lightgray]").append(TextWidth.escape(Strings.stripColors(past.admin()))).append("[]");
                card.add(Kit.text(TextWidth.breakWords(line.toString(), inner), inner)).row();
                if (!past.reason().isEmpty()) {
                    String reason = "[lightgray]" + TextWidth.escape(past.reason().replace('\n', ' ')) + "[]";
                    card.add(Kit.text(TextWidth.breakWords(reason, inner), inner)).row();
                }
            }
        });
    }

    /** A term as the ban form writes one: 30m, 12h, 7d; a ban without one, or of ten years or more, is permanent. */
    static String span(BanModel.Past past, String permanent) {
        Long millis = past.duration();
        if (millis == null && past.action().equals("BAN")) return permanent;
        if (millis == null || millis <= 0) return "";
        long minutes = millis / 60_000;
        if (minutes >= 3650L * 1440) return permanent;
        if (minutes >= 1440) return minutes / 1440 + "d";
        return minutes >= 60 ? minutes / 60 + "h" : minutes + "m";
    }

    private static Kit.Action ban(RenderContext ctx, String label, String id) {
        return new Kit.Action("[#" + Accent.RED.color() + "]" + Iconc.hammer + " " + ctx.t(label) + "[]", id);
    }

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
                if (!model.target().history().isEmpty()) body.add(history(model.target().history(), width, ctx)).row();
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
            window.add(Kit.bar(width, model.confirming()
                    // Back stands where Ban was: a double click on Ban must not confirm.
                    ? List.of(ban(ctx, "admintools.action.ban_permanent", "ban.confirm"),
                            new Kit.Action(ctx.t("admintools.back"), "ban.back"))
                    : List.of(new Kit.Action(ctx.t("admintools.cancel"), "ban.cancel"),
                            ban(ctx, "admintools.action.ban", "ban.submit"))));
        });
    }
}
