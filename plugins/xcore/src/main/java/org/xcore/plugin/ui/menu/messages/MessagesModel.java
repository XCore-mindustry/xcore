package org.xcore.plugin.ui.menu.messages;

import lombok.With;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PrivateMessage;
import org.xcore.plugin.service.PrivateMessageService.InboxPage;

import java.util.List;

/**
 * What the private messages dialog shows.
 *
 * @param inbox         the page of the inbox on screen, or under what is
 * @param opened        the message being read; {@code null} when none is
 * @param blocked       players whose messages the viewer does not take
 * @param blockedPage   the page of {@code blocked} on screen, from 1
 * @param to            whom the new message is for, as typed
 * @param text          what has been typed and not sent
 * @param sending       a message is on its way, and another waits until it is known what came of it
 * @param confirmDelete the next press on delete deletes
 * @param feedback      what the last action came to; {@code null} for nothing to say
 * @param success       whether {@code feedback} is good news
 */
@With
record MessagesModel(View view, InboxPage inbox, @Nullable PrivateMessage opened, List<PlayerData> blocked,
                     int blockedPage, String to, String text, boolean sending, boolean confirmDelete,
                     @Nullable String feedback, boolean success) {

    enum View {INBOX, BLOCKED, MESSAGE, COMPOSE}

    static MessagesModel of(InboxPage inbox) {
        return new MessagesModel(View.INBOX, inbox, null, List.of(), 1, "", "", false, false, null, false);
    }

    /** {@code view} with nothing left over from the one before: no answer, no draft, no question. */
    MessagesModel open(View view) {
        return new MessagesModel(view, inbox, view == View.MESSAGE ? opened : null, blocked, blockedPage, "", "",
                sending, false, null, false);
    }

    MessagesModel answer(@Nullable String feedback, boolean success) {
        return withFeedback(feedback).withSuccess(success).withConfirmDelete(false);
    }
}
