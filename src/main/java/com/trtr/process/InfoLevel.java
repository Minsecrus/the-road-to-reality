package com.trtr.process;

/** 信息的五个层次（docs/022 一）。顺序即由低到高。 */
public enum InfoLevel {
    SENSORY, DESCRIPTION, COMPARISON, MEASUREMENT, ANALYSIS;

    public boolean atLeast(InfoLevel other) {
        return ordinal() >= other.ordinal();
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
