package com.maitreyoshi.mcavie.life;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.UUID;

public final class EditorAge {
    public static final String YEARS = "better_mca_years";
    public static final String MIN_YEARS = "better_mca_min_years";
    public static final String SET_YEARS = "better_mca_set_years";
    public static final int MAX_YEARS = Wellbeing.MAX_AGE - 1;
    public static final Identifier SET = MCAVie.id("editor_set_age");

    private EditorAge() {
    }

    public static void write(VillagerEntityMCA villager, ServerWorld world, NbtCompound data) {
        Integer shown = LifeCycle.displayedAge(world, villager.getUuid());
        if (shown == null) {
            return;
        }
        Integer body = LifeCycle.bodyAge(world, villager.getUuid());
        data.putInt(YEARS, shown);
        data.putInt(MIN_YEARS, body == null ? 0 : Math.max(0, shown - body));
        data.remove(SET_YEARS);
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(SET, (server, player, handler, buf, responseSender) -> {
            UUID uuid = buf.readUuid();
            int years = buf.readVarInt();
            server.execute(() -> {
                if (player.getServerWorld().getEntity(uuid) instanceof VillagerEntityMCA villager) {
                    apply(villager, player.getServerWorld(), years);
                }
            });
        });
    }

    public static void apply(VillagerEntityMCA villager, ServerWorld world, int requested) {
        int years = Math.max(0, Math.min(MAX_YEARS, requested));
        Integer shown = LifeCycle.displayedAge(world, villager.getUuid());
        if (shown != null && shown == years) {
            LifeCycle.update(villager);
            return;
        }
        LifeCycle.setAge(villager, world, years);
    }
}
