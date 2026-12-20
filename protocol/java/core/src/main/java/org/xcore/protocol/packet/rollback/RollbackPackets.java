package org.xcore.protocol.packet.rollback;

/** Reliable Mindustry client packets, independent of the strict TileLogger history codec. */
public final class RollbackPackets {
    private RollbackPackets() {}

    public static final String HELLO = "tilelogger_rollback_hello_v1";
    public static final String READY = "tilelogger_rollback_ready_v1";
    public static final String PREVIEW = "tilelogger_rollback_preview_v1";
    public static final String APPLY = "tilelogger_rollback_apply_v1";
    public static final String RESULT = "tilelogger_rollback_result_v1";
    public static final int MAX_ROWS = 256, MAX_BYTES = 8192, MAX_MINUTES = 60;
    public static final int PREVIEW_TTL_MILLIS = 120_000;
    public static final int STRIDE = 6;

    /** Ordinals are wire IDs. Append only within this version. */
    public enum Kind {
        RESTORE, REMOVE, CONFIGURE, REPLACE, PROTECTED, CONFLICT, UNSUPPORTED;

        public boolean selectable() {
            return this == RESTORE || this == REMOVE || this == CONFIGURE || this == REPLACE;
        }
    }

    public static class Preview {
        public String session;
        public long id;
        /** Zero and negative PIDs are valid, so a missing one needs its own value. */
        public int pid = Integer.MIN_VALUE;
        public int minutes;
        public int x1 = -1, y1 = -1, x2 = -1, y2 = -1;
    }

    public static class Apply {
        public String session, token, mask;
        public long id;
    }

    public static class Result {
        public String session, status, token, name;
        public long id;
        public int applied;
        /** Repeated anchor x, y, source block, destination block, destination rotation, Kind ordinal. */
        public int[] rows;
    }
}
