package org.xcore.plugin.ui.menu;

import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.PlayerProfileSettingsService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.menu.PlayerSettingsUiController.SettingsModel;
import org.xcore.ui.Lens;
import org.xcore.ui.form.FormSchema;
import org.xcore.ui.form.ValueCodec;
import org.xcore.ui.runtime.UpdateResult;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.plugin.ui.menu.PlayerSettingsUiController.USERNAME_CHECK;

/** Validates the profile fields and commits the same draft after any username lookup completes. */
record PlayerSettingsForm(PlayerMenu menu, PlayerProfileSettingsService profileSettings,
                          Session session, PlayerData targetData) {
    /**
     * The text fields of the settings. A press carries the fields of the build its button came
     * from (a button a patch built, only that patch's); the rest keep their value.
     */
    private static final FormSchema<SettingsModel> FORM = new FormSchema<SettingsModel>()
            .bind("field_nickname", Lens.of(SettingsModel::customNickname, SettingsModel::withCustomNickname),
                    ValueCodec.string(), List.of())
            .bind("field_description", Lens.of(SettingsModel::description, SettingsModel::withDescription),
                    ValueCodec.string(), List.of())
            .bind("field_username", Lens.of(SettingsModel::usernameDraft, SettingsModel::withUsernameDraft),
                    ValueCodec.string(), List.of());

    static SettingsModel syncFormValues(SettingsModel current, MenuResult result) {
        return result == null ? current : FORM.apply(current, result).model();
    }

    UpdateResult<SettingsModel> save(SettingsModel model, MenuResult result) {
        SettingsModel updated = syncFormValues(model, result);

        String newNick = updated.customNickname() != null ? updated.customNickname().trim() : "";
        if (!newNick.isEmpty()) {
            var validation = profileSettings.validateCustomNickname(newNick);
            if (!validation.valid()) {
                String errKey = validation.errorKey() != null ? validation.errorKey() : "error-nickname-invalid";
                String localizedErr = t(session, errKey, Map.of("max", validation.maxBytes()));
                return UpdateResult.rerender(updated.withFeedback("[scarlet]⚠ " + localizedErr + "[]", false));
            }
        }

        String newUsername = updated.usernameDraft() != null ? updated.usernameDraft().trim() : "";
        boolean renamed = updated.usernameEditable()
                && !newUsername.isEmpty() && !newUsername.equalsIgnoreCase(model.username());
        if (renamed) {
            var validation = profileSettings.validateUsername(newUsername);
            if (!validation.valid()) {
                return UpdateResult.rerender(updated.withFeedback(
                        "[scarlet]⚠ " + t(session, validation.errorKey()) + "[]", false));
            }
            // Whether another player holds the name is read off the game thread; the save goes on in UsernameChecked.
            return UpdateResult.of(updated).effect(USERNAME_CHECK, menu.checkUsername(newUsername, updated));
        }
        return commitSave(updated, updated, false);
    }

    /** {@code shown} is the dialog now: it may have changed since Save was pressed on {@code saving}. */
    UpdateResult<SettingsModel> usernameChecked(SettingsModel shown, SettingsModel saving, boolean failed, String holderUuid) {
        if (failed) {
            return UpdateResult.rerender(shown.withFeedback(
                    "[scarlet]⚠ " + t(session, "error-processing-request") + "[]", false));
        }
        if (holderUuid != null && !Objects.equals(holderUuid, targetData.uuid)) {
            return UpdateResult.rerender(shown.withFeedback(
                    "[scarlet]⚠ " + t(session, "error-username-taken") + "[]", false));
        }
        return commitSave(shown, saving, true);
    }

    /** Saves what the profile tab holds; {@code renamed} once the new username is known to be free. */
    private UpdateResult<SettingsModel> commitSave(SettingsModel shown, SettingsModel saving, boolean renamed) {
        String newNick = saving.customNickname() != null ? saving.customNickname().trim() : "";
        // Typed over while the name was checked: leave that text in the field.
        if (Objects.equals(shown.customNickname(), saving.customNickname())) shown = shown.withCustomNickname(newNick);

        if (renamed) {
            String newUsername = saving.usernameDraft().trim();
            profileSettings.updateUsername(targetData, newUsername);
            shown = shown.withUsername(newUsername).withCanChangeUsername(false);
        }

        profileSettings.updateCustomNickname(targetData, newNick, true, true);
        profileSettings.updateDescription(targetData, saving.description() != null ? saving.description().trim() : "");

        String successMsg = t(session, "player-settings-saved");
        return UpdateResult.rerender(shown.withFeedback(successMsg, true));
    }
}
