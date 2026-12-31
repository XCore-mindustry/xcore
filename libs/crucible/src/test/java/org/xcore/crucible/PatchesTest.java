package org.xcore.crucible;

import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.ctype.ContentType;
import mindustry.type.UnitType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PatchesTest {
    @TempDir
    Path config;

    private void write(String path, String text) throws IOException {
        Path file = config.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private static List<String> open(Patches patches) {
        return Engine.get().open(new Mode.Vanilla(), patches, Blocks.stone, 1, 1, 0);
    }

    @Test
    void readsACopyOfAServersConfigFolder() throws IOException {
        write("rules.hjson", "blockDamageMultiplier: 1.5");
        write("assets/patches/ships.hjson", "unit.retusa.health: 200");
        write("assets/content/units/scout.json", "{\"type\": \"flying\", \"health\": 77}");
        write("assets/bundles/bundle.properties", "a = b");

        Patches patches = Patches.read("now", config);
        assertThat(patches.sources()).extracting(Patches.Source::type).containsExactly(ContentType.unit, null);
        assertThat(open(patches)).isEmpty();
        assertThat(Vars.state.rules.blockDamageMultiplier).isEqualTo(1.5f);
        assertThat(Vars.content.unit("retusa").health).isEqualTo(200f);
        assertThat(Vars.content.unit("dp-scout").health).isEqualTo(77f);

        Engine.get().close();
        assertThat(Vars.content.unit("dp-scout")).isNull();
        assertThat(Vars.state.rules.blockDamageMultiplier).isEqualTo(1f);
    }

    @Test
    void theRulesFileDecidesFights() {
        Turrets salvo = new Turrets("salvo", "graphite", 2);
        Squad zeniths = new Squad("zenith", 4);
        Patches none = Patches.none("now");

        Battle plain = new Arena(Engine.get(), new Mode.Vanilla(), none).siege(zeniths, salvo, Tactic.ATTACK, 1);
        Battle weak = new Arena(Engine.get(), new Mode.Vanilla(), none.withRules("blockDamageMultiplier: 0.2"))
                .siege(zeniths, salvo, Tactic.ATTACK, 1);
        assertThat(weak.margin()).isGreaterThan(plain.margin());
    }

    @Test
    void mistakesInTheRulesFileAreReported() {
        assertThat(open(Patches.none("now").withRules("blockDamageMultipler: 2")))
                .containsExactly("rules.hjson: there is no rule blockDamageMultipler");
        assertThat(open(Patches.none("now").withRules("{ waves: ["))).hasSize(1);
    }

    @Test
    void contentFromAnUnknownFolderIsRefused() throws IOException {
        write("assets/content/planets/moon.json", "{}");
        assertThatThrownBy(() -> Patches.read("now", config)).hasMessageContaining("called planets");
    }

    @Test
    void whatAServerDoesNotReadIsLeftAlone() throws IOException {
        write("assets/patches/ships.hjson", "unit.retusa.health: 200");
        write("mods/config/some-plugin.json", "{\"port\": 1}");
        write("settings.json", "{}");

        assertThat(Patches.read("now", config).sources()).extracting(Patches.Source::path)
                .containsExactly("assets/patches/ships.hjson");
        assertThat(Patches.read("now", config.resolve("assets")).sources()).extracting(Patches.Source::path)
                .containsExactly("patches/ships.hjson");
        assertThat(Patches.read("now", config.resolve("assets/patches")).sources()).hasSize(1);
    }

    /** Changes a unit that only exists through a patch. */
    private static final class ToughScouts implements Mode {
        private float health;

        @Override
        public void enter() {
            UnitType scout = Vars.content.unit("dp-scout");
            health = scout.health;
            scout.health = 5000;
        }

        @Override
        public void exit() {
            Vars.content.unit("dp-scout").health = health;
        }
    }

    @Test
    void aModeChangesUnitsThatPatchesAdd() throws IOException {
        write("assets/content/units/scout.json", """
                {"type": "flying", "health": 77, "speed": 2, "weapons": [
                  {"bullet": {"type": "BasicBulletType", "speed": 3, "damage": 20, "lifetime": 60}, "reload": 20}]}""");
        Patches patches = Patches.read("now", config);
        Squad scouts = new Squad("dp-scout", 4);
        Squad flares = new Squad("flare", 8);

        assertThat(new Arena(Engine.get(), new Mode.Vanilla(), patches).duel(scouts, flares, Tactic.CLOSE, 1)
                .attackerLeft()).isLessThan(0.9f);
        assertThat(new Arena(Engine.get(), new ToughScouts(), patches).duel(scouts, flares, Tactic.CLOSE, 1)
                .attackerLeft()).isGreaterThan(0.9f);
    }
}
