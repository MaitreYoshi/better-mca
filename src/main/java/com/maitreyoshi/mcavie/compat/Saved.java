package com.maitreyoshi.mcavie.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

public final class Saved {
    private Saved() {
    }

    public static <T extends SavedData> T get(ServerLevel level, Function<CompoundTag, T> load, Supplier<T> create,
                                              BiFunction<T, CompoundTag, CompoundTag> save, String id) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(create, (tag, registries) -> load.apply(tag), null), id);
    }
}
