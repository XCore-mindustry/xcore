package org.xcore.crucible;

/** Units of one type, by the type's name. */
public record Squad(String unit, int count) {
    public Squad {
        if (count < 1) {
            throw new IllegalArgumentException("Need at least one " + unit);
        }
    }

    @Override
    public String toString() {
        return unit + " x" + count;
    }
}
