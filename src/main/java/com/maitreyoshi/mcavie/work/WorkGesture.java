package com.maitreyoshi.mcavie.work;

public enum WorkGesture {
    NONE,
    CHOP,
    HOE,
    FISH,
    TEND,
    HEAL,
    HAMMER,
    KNEAD,
    TEACH,
    MINE,
    STIR;

    private static final WorkGesture[] VALUES = values();

    public static WorkGesture byId(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : NONE;
    }
}
