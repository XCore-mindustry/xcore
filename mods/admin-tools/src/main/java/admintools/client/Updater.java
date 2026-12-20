package admintools.client;

import arc.Core;
import arc.files.Fi;
import arc.files.ZipFi;
import arc.util.Http;
import arc.util.Log;
import arc.util.serialization.Jval;
import mindustry.Vars;
import mindustry.core.Version;
import mindustry.mod.Mods.LoadedMod;

import java.util.regex.Pattern;

/**
 * Keeps the client on the newest release without the player downloading anything. Releases come from the monorepo
 * as {@code admin-tools/vX.Y.Z} tags with an {@code AdminTools.jar} asset. Mindustry's own import replaces the old
 * file (it closes the old class loader first, which Windows needs), and a restart loads the new code.
 */
public final class Updater {
    private static final String REPO = "XCore-mindustry/xcore";
    private static final String TAGS = "https://api.github.com/repos/" + REPO + "/git/matching-refs/tags/admin-tools/v";
    private static final String ASSET = "https://github.com/" + REPO + "/releases/download/admin-tools/v%s/AdminTools.jar";
    private static final Pattern TAG = Pattern.compile("refs/tags/admin-tools/v(\\d+\\.\\d+\\.\\d+)");

    private Updater() {}

    public static void check(LoadedMod self) {
        Http.get(TAGS).error(error -> Log.info("[AdminTools] Update check failed: @", error.getMessage())).submit(tags -> {
            String latest = latest(tags.getResultAsString());
            if (latest == null || compare(latest, self.meta.version) <= 0) return;
            Http.get(String.format(ASSET, latest))
                    .error(error -> Log.info("[AdminTools] Download of @ failed: @", latest, error.getMessage()))
                    .submit(jar -> {
                        byte[] bytes = jar.getResult();
                        Core.app.post(() -> install(self, latest, bytes));
                    });
        });
    }

    private static void install(LoadedMod self, String version, byte[] bytes) {
        // The import closes this mod's class loader; in a game a later class load would crash, so wait for the menu.
        if (!Vars.state.isMenu()) return;
        Fi file = Vars.tmpDirectory.child("AdminTools.jar");
        try {
            file.writeBytes(bytes);
            Jval meta = Jval.read(new ZipFi(file).child("mod.json").readString());
            if (!self.meta.name.equals(meta.getString("name", "")) || !version.equals(meta.getString("version", ""))
                    || !Version.isAtLeast(meta.getString("minGameVersion", "0"))) {
                Log.warn("[AdminTools] Release @ does not fit this client; skipped", version);
                return;
            }
            Vars.mods.importMod(file);
        } catch (Throwable error) {
            Log.err("[AdminTools] Update to " + version + " failed", error);
            return;
        } finally {
            file.delete();
        }
        Log.info("[AdminTools] Updated to @", version);
        Vars.ui.showInfoOnHidden(Core.bundle.format("admintools.update.installed", version), Core.app::exit);
    }

    /** The highest release version among the tag refs GitHub returned, or null. */
    static String latest(String refs) {
        String best = null;
        for (var ref : Jval.read(refs).asArray()) {
            var matcher = TAG.matcher(ref.getString("ref", ""));
            if (matcher.matches() && (best == null || compare(matcher.group(1), best) > 0)) best = matcher.group(1);
        }
        return best;
    }

    /** Compares dotted versions number by number; missing parts count as zero, so 2.2 equals 2.2.0. */
    static int compare(String a, String b) {
        String[] left = a.split("\\."), right = b.split("\\.");
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            int diff = Integer.compare(part(left, i), part(right, i));
            if (diff != 0) return diff;
        }
        return 0;
    }

    private static int part(String[] parts, int index) {
        if (index >= parts.length) return 0;
        try {
            return Integer.parseInt(parts[index]);
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }
}
