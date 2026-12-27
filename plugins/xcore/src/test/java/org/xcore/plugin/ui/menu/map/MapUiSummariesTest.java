package org.xcore.plugin.ui.menu.map;

import arc.files.Fi;
import arc.struct.Seq;
import arc.struct.StringMap;
import arc.util.Strings;
import mindustry.core.GameState;
import mindustry.maps.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.service.map.MapSummaryCache;
import org.xcore.plugin.service.map.MapSummaryCache.Summary;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionFixture;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.RandomAccess;

import static mindustry.Vars.state;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** How the maps menu finds the stored votes of the installed maps. */
class MapUiSummariesTest {

    /** Names that differ only by case, by colours or by a letter whose case is a trap. */
    private static final String[] NAMES = {"", "Arena", "arena", "[accent]Arena[]", "ARENA[]", "Арена", "[#ff8800]АРЕНА",
            "İstanbul", "istanbul", "ıstanbul", "ISTANBUL", "Straße", "STRASSE", "ΟΔΟΣ", "οδος", "οδοσ", "[[Arena]", "a\0b"};
    private static final String[] MODES = {"survival", "Survival", "SURVIVAL", "pvp", "", null};

    private GameState originalState;
    private MapService mapService;
    private MapSummaryCache cache;
    private Session session;

    @BeforeEach
    void setUp() {
        originalState = state;
        state = new GameState();
        mapService = mock(MapService.class);
        cache = mock(MapSummaryCache.class);
        session = SessionFixture.create(null, new PlayerData("uuid", true), null);
        session.permissions = RolesWorld.permissionsFor(session);
        session.secretsConfig.pagination.mapsPerPage = 1000;
    }

    @AfterEach
    void tearDown() {
        state = originalState;
    }

    @Test
    @DisplayName("every map shows the votes that comparing it with every record finds")
    void summaries_equalTheOnesOfAFullScan() {
        var random = new Random(42);
        int found = 0;
        for (int round = 0; round < 3000; round++) {
            var maps = new Seq<Map>();
            for (int i = random.nextInt(8); i > 0; i--) maps.add(randomMap(random));
            var rows = new ArrayList<Summary>();
            for (int i = random.nextInt(25); i > 0; i--) rows.add(randomRow(random, rows.size() + 1));

            List<MapUiModel.MapSummary> shown = shown(maps, rows);

            assertThat(shown).hasSize(maps.size);
            for (int i = 0; i < maps.size; i++) {
                Summary expected = fullScan(maps.get(i), rows, "survival");
                assertThat(shown.get(i).likes()).as("map %s among %s", maps.get(i), rows)
                        .isEqualTo(expected == null ? 0 : expected.likes());
                assertThat(shown.get(i).dislikes()).isEqualTo(expected == null ? 0 : expected.dislikes());
                if (expected != null) found++;
            }
        }
        assertThat(found).isGreaterThan(1000);
    }

    @Test
    @DisplayName("the records are read a fixed number of times, however many maps have none")
    void summaries_doNotReadTheRecordsForEachMap() {
        var maps = new Seq<Map>();
        for (int i = 0; i < 60; i++) maps.add(map("map" + i + ".msav", "Map " + i, "Author"));
        var rows = new ArrayList<Summary>();
        for (int i = 0; i < 200; i++) rows.add(new Summary("id" + i, "other" + i + ".msav", "Other " + i, "Author", "survival", 1, 1));
        var counted = new CountingList(rows);

        shown(maps, counted);

        assertThat(counted.reads).isLessThanOrEqualTo(3 * rows.size());
    }

    @Test
    @DisplayName("records that change nothing on the page are not drawn or sent again")
    void summariesReady_sendsThePageOnlyWhenItChanged() {
        var maps = Seq.with(map("arena.msav", "Arena", "Author"));
        when(mapService.getAvailableMaps()).thenReturn(maps);
        when(cache.snapshot()).thenReturn(List.of(new Summary("id", "arena.msav", "Arena", "Author", "survival", 1, 0)));
        var controller = controller();
        var opened = controller.createInitialBrowserModel(1);

        assertThat(controller.update(opened, new MapUiEvent.SummariesReady(), null).isNoop()).isTrue();

        when(cache.snapshot()).thenReturn(List.of(new Summary("id", "arena.msav", "Arena", "Author", "survival", 2, 0)));
        var changed = controller.update(opened, new MapUiEvent.SummariesReady(), null);
        assertThat(changed.isNoop()).isFalse();
        assertThat(changed.model().displayedMaps().getFirst().likes()).isEqualTo(2);
    }

    private MapUiController controller() {
        return new MapUiController(mapService, null, null, null, null, null, null, cache, null, session);
    }

    private List<MapUiModel.MapSummary> shown(Seq<Map> maps, List<Summary> rows) {
        when(mapService.getAvailableMaps()).thenReturn(maps);
        when(cache.snapshot()).thenReturn(rows);
        return controller().createInitialBrowserModel(1).displayedMaps();
    }

    /** The rule itself: the only record of the file, else the only one of the name and author. */
    private static Summary fullScan(Map map, List<Summary> rows, String mode) {
        String id = map.file != null ? map.file.name() : map.plainName();
        var matches = rows.stream().filter(row -> mode.equalsIgnoreCase(row.mode()) && id.equalsIgnoreCase(row.fileName())).toList();
        if (matches.isEmpty()) {
            matches = rows.stream().filter(row -> mode.equalsIgnoreCase(row.mode())
                    && map.plainName().equalsIgnoreCase(Strings.stripColors(row.name() == null ? "" : row.name()))
                    && map.plainAuthor().equalsIgnoreCase(Strings.stripColors(row.author() == null ? "" : row.author()))).toList();
        }
        return matches.size() == 1 ? matches.getFirst() : null;
    }

    private static Map randomMap(Random random) {
        return map(random.nextInt(6) == 0 ? null : NAMES[1 + random.nextInt(NAMES.length - 2)] + ".msav",
                NAMES[random.nextInt(NAMES.length)], NAMES[random.nextInt(4)]);
    }

    private static Summary randomRow(Random random, int votes) {
        String file = switch (random.nextInt(4)) {
            case 0 -> null;
            case 1 -> NAMES[random.nextInt(NAMES.length)];
            default -> NAMES[random.nextInt(NAMES.length)] + ".MSAV";
        };
        return new Summary("id" + votes, file, random.nextInt(8) == 0 ? null : NAMES[random.nextInt(NAMES.length)],
                random.nextInt(8) == 0 ? null : NAMES[random.nextInt(4)], MODES[random.nextInt(MODES.length)], votes, 100 + votes);
    }

    private static Map map(String file, String name, String author) {
        return new Map(file == null ? null : new Fi(file), 10, 10, StringMap.of("name", name, "author", author), true);
    }

    private static final class CountingList extends AbstractList<Summary> implements RandomAccess {
        private final List<Summary> rows;
        private int reads;

        private CountingList(List<Summary> rows) {
            this.rows = rows;
        }

        @Override
        public Summary get(int index) {
            reads++;
            return rows.get(index);
        }

        @Override
        public int size() {
            return rows.size();
        }
    }
}
