package tilelogger.service;

import com.ospx.flubundle.Bundle;
import com.ospx.flubundle.mindustry.Markup;
import org.xcore.plugin.model.PlayerPids;
import tilelogger.PlayerDescriptor;
import tilelogger.TileState;
import tilelogger.TileStatePacket;
import tilelogger.TolerantTileStatePacket;

import java.util.Locale;
import java.util.function.Function;

/** Builds the history rows a client receives, in the shape its readers accept. Game thread only. */
final class HistoryRows {
    private static final int MAX_NAME = 128;
    private final Function<String, PlayerDescriptor> authors;
    private final Bundle bundle;

    HistoryRows(Function<String, PlayerDescriptor> authors, Bundle bundle) {
        this.authors = authors;
        this.bundle = bundle;
    }

    /**
     * @param tolerant the client announced tolerant readers: the plain name and the PID as a field. Otherwise the PID
     *                 travels at the end of the name, where released clients read it.
     */
    TileStatePacket row(TileState state, Locale locale, boolean legacy, boolean tolerant) {
        var author = authors.apply(state.uuid);
        String action = bundle.format(locale, state.kind().messageKey());
        TileStatePacket row;
        if (tolerant && !legacy) {
            String name = author == null ? anonymous(state) : author.name == null ? "" : author.name;
            row = new TolerantTileStatePacket(state, escape(cut(name)),
                    author == null ? PlayerPids.NONE : author.id, action);
        } else {
            row = new TileStatePacket(state, escape(cut(author == null ? anonymous(state) : author.toString())),
                    action, legacy);
        }
        row.config = escape(row.config);
        return row;
    }

    private static String anonymous(TileState state) {
        return state.uuid.isBlank() ? "@" + state.team() : state.uuid;
    }

    private static String cut(String name) {
        return name.codePointCount(0, name.length()) > MAX_NAME
                ? name.substring(0, name.offsetByCodePoints(0, MAX_NAME)) : name;
    }

    private static String escape(String value) {
        return value == null ? "" : Markup.escape(value);
    }
}
