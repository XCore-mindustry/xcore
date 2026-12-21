package tilelogger.service;

import com.ospx.flubundle.Bundle;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.model.PlayerPids;
import tilelogger.HistoryPage;
import tilelogger.HistoryWire;
import tilelogger.PlayerDescriptor;
import tilelogger.TileState;
import tilelogger.TolerantTileStatePacket;

import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class HistoryRowsTest {
    private final Map<String, PlayerDescriptor> authors = Map.of(
            "known", new PlayerDescriptor("Builder 7", "known", 482),
            "new", new PlayerDescriptor("Fresh", "new", PlayerPids.NONE));
    private final HistoryRows rows = new HistoryRows(authors::get, Bundle.INSTANCE);

    private static TileState by(String uuid) {
        var state = new TileState();
        state.uuid = uuid;
        return state;
    }

    @Test
    void releasedClientsReadThePidFromTheNameAndGetNoNewField() {
        var row = rows.row(by("known"), Locale.ENGLISH, false, false);
        assertThat(row.name).isEqualTo("Builder 7 [[gray]#[[white]482");
        assertThat(HistoryWire.write(row)).doesNotContain("pid");
    }

    @Test
    void tolerantClientsGetThePlainNameAndThePidAsAField() {
        var known = (TolerantTileStatePacket) rows.row(by("known"), Locale.ENGLISH, false, true);
        assertThat(known.name).isEqualTo("Builder 7");
        assertThat(known.pid).isEqualTo(482);
        assertThat(HistoryWire.write(known)).contains("\"pid\":482");
        var page = new HistoryPage();
        page.entries = new tilelogger.TileStatePacket[]{known};
        assertThat(HistoryWire.write(page)).as("the field survives the base type of the page's array")
                .contains("\"pid\":482").doesNotContain("class");
        assertThat(((TolerantTileStatePacket) rows.row(by("new"), Locale.ENGLISH, false, true)).pid)
                .isEqualTo(PlayerPids.NONE);
        assertThat(((TolerantTileStatePacket) rows.row(by("gone"), Locale.ENGLISH, false, true)).pid)
                .isEqualTo(PlayerPids.NONE);
    }

    @Test
    void legacyPagesKeepTheOldShapeEvenForTolerantClients() {
        assertThat(rows.row(by("known"), Locale.ENGLISH, true, true)).isNotInstanceOf(TolerantTileStatePacket.class);
    }
}
