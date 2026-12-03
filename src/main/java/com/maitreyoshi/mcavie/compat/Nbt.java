package com.maitreyoshi.mcavie.compat;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.UUID;
import java.util.function.Consumer;

public final class Nbt {
    private Nbt() {
    }

    public static UUID getUUID(CompoundTag tag, String key) {
        return tag.hasUUID(key) ? tag.getUUID(key) : null;
    }

    public static boolean hasUUID(CompoundTag tag, String key) {
        return tag.hasUUID(key);
    }

    public static void putUUID(CompoundTag tag, String key, UUID uuid) {
        tag.putUUID(key, uuid);
    }

    public static CompoundTag tag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : data.copyTag();
    }

    public static boolean hasTag(ItemStack stack) {
        return stack.has(DataComponents.CUSTOM_DATA);
    }

    public static void update(ItemStack stack, Consumer<CompoundTag> editor) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, editor);
    }

    public static CompoundTag pos(BlockPos pos) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("X", pos.getX());
        tag.putInt("Y", pos.getY());
        tag.putInt("Z", pos.getZ());
        return tag;
    }

    public static BlockPos readPos(CompoundTag tag) {
        return new BlockPos(com.maitreyoshi.mcavie.util.Nbt.getInt(tag, "X", 0), com.maitreyoshi.mcavie.util.Nbt.getInt(tag, "Y", 0),
                com.maitreyoshi.mcavie.util.Nbt.getInt(tag, "Z", 0));
    }

    public static Tag uuidTag(UUID uuid) {
        return NbtUtils.createUUID(uuid);
    }

    public static UUID uuidOf(Tag tag) {
        try {
            return NbtUtils.loadUUID(tag);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static CompoundTag element(ItemStack stack, String key) {
        CompoundTag tag = tag(stack);
        return tag == null || !tag.contains(key, Tag.TAG_COMPOUND) ? null : tag.getCompound(key);
    }

    public static CompoundTag saveStack(ItemStack stack, HolderLookup.Provider registries) {
        Tag saved = stack.save(registries);
        return saved instanceof CompoundTag compound ? compound : new CompoundTag();
    }

    public static ItemStack loadStack(CompoundTag tag, HolderLookup.Provider registries) {
        return ItemStack.parse(registries, tag).orElse(ItemStack.EMPTY);
    }

    public static void writeText(FriendlyByteBuf buf, Component text) {
        buf.writeUtf(ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, text).getOrThrow().toString());
    }

    public static Component readText(FriendlyByteBuf buf) {
        return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(buf.readUtf())).result().orElse(Component.empty());
    }

    public static CompoundTag saveEntity(net.minecraft.world.entity.Entity entity) {
        CompoundTag tag = new CompoundTag();
        return entity.saveAsPassenger(tag) ? tag : null;
    }

    public static Component parseText(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).result().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
