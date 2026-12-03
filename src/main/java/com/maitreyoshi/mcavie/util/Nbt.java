package com.maitreyoshi.mcavie.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

public final class Nbt {
    private Nbt() {}

    public static int getInt(CompoundTag t, String k, int d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getInt(k) : d; }
    public static long getLong(CompoundTag t, String k, long d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getLong(k) : d; }
    public static double getDouble(CompoundTag t, String k, double d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getDouble(k) : d; }
    public static float getFloat(CompoundTag t, String k, float d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getFloat(k) : d; }
    public static byte getByte(CompoundTag t, String k, byte d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getByte(k) : d; }
    public static boolean getBoolean(CompoundTag t, String k, boolean d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getBoolean(k) : d; }
    public static String getString(CompoundTag t, String k, String d) { return t.contains(k, Tag.TAG_STRING) ? t.getString(k) : d; }
    public static CompoundTag compound(CompoundTag t, String k) { return t.contains(k, Tag.TAG_COMPOUND) ? t.getCompound(k) : new CompoundTag(); }
    public static ListTag list(CompoundTag t, String k, int type) { return t.contains(k, Tag.TAG_LIST) ? t.getList(k, type) : new ListTag(); }
}
