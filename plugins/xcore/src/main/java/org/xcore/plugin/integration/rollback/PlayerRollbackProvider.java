package org.xcore.plugin.integration.rollback;

import mindustry.gen.Player;

/** Game thread only. Undoes everything one player did on the current map, on behalf of an admin. */
@FunctionalInterface
public interface PlayerRollbackProvider {
    /**
     * Checks the admin's own rights, reports the outcome to them and returns how many buildings changed, or a negative
     * number when it did not run.
     */
    int rollback(Player admin, String uuid, String name, int pid);
}
