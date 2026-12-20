package admintools.client.input;

import arc.Core;
import arc.scene.Element;
import arc.scene.event.ChangeListener;
import arc.scene.ui.TextField;

import java.util.Locale;
import java.util.function.Consumer;

/** ChatFragment reads getText immediately after setText on mobile. Cancel before that read. */
public final class ChatGuard extends ChangeListener {
    enum Match { NONE, COMMAND, ACCIDENT }
    private final TextField field;
    private final Consumer<Boolean> open;
    private boolean redirecting;

    public ChatGuard(TextField field, Consumer<Boolean> open) {
        this.field = field;
        this.open = open;
        field.setProgrammaticChangeEvents(true);
        field.addListener(this);
    }

    static Match match(String raw) {
        String value = raw.stripLeading().toLowerCase(Locale.ROOT);
        if (value.startsWith("/t ") || value.startsWith("/a ")) value = value.substring(3).stripLeading();
        boolean slash = value.startsWith("/");
        if (slash) value = value.substring(1);
        for (String name : new String[]{"login", "xl"}) {
            if (!value.startsWith(name)) continue;
            if (slash || value.length() > name.length() && Character.isWhitespace(value.charAt(name.length()))) {
                return slash ? Match.COMMAND : Match.ACCIDENT;
            }
        }
        return Match.NONE;
    }

    @Override
    public void changed(ChangeEvent event, Element actor) {
        if (redirecting) {
            event.cancel();
            return;
        }
        Match match = match(field.getText());
        if (match == Match.NONE) return;
        // Setting text here is undone by TextField.changeText when its listener returns.
        event.cancel();
        redirecting = true;
        Core.app.post(() -> {
            redirecting = false;
            field.clearText();
            open.accept(match == Match.ACCIDENT);
        });
    }
}
