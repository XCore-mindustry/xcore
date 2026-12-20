package admintools.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UpdaterTest {
    @Test
    void picksTheHighestReleaseTagAndIgnoresOthers() {
        String refs = """
                [{"ref":"refs/tags/admin-tools/v2.3.0"},{"ref":"refs/tags/admin-tools/v2.10.1"},
                 {"ref":"refs/tags/admin-tools/v2.9.9"},{"ref":"refs/tags/admin-tools/v3.0.0-rc1"},
                 {"ref":"refs/tags/xcore/v9.0.0"}]""";
        assertEquals("2.10.1", Updater.latest(refs));
        assertNull(Updater.latest("[]"));
    }

    @Test
    void comparesVersionsByNumberWithMissingPartsAsZero() {
        assertTrue(Updater.compare("2.3.0", "2.2") > 0);
        assertEquals(0, Updater.compare("2.2", "2.2.0"));
        assertTrue(Updater.compare("2.10.0", "2.9.9") > 0);
        assertTrue(Updater.compare("2.2.1", "2.3") < 0);
    }
}
