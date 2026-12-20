package admintools.ban;

import admintools.ban.BanModel.Target;

import java.util.LinkedHashMap;
import java.util.Map;

/** The head remains in the queue while its form is open, so duplicates cannot overwrite edits. */
final class BanQueue {
    private final Map<Integer, Target> targets = new LinkedHashMap<>();

    Target offer(Target target) {
        if (targets.putIfAbsent(target.pid(), target) != null || targets.size() != 1) return null;
        return target;
    }

    Target finish(Target current) {
        if (!targets.remove(current.pid(), current) || targets.isEmpty()) return null;
        return targets.values().iterator().next();
    }

    void clear() {
        targets.clear();
    }
}
