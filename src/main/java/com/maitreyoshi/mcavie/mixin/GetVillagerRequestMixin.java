package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.life.EditorAge;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.network.c2s.GetVillagerRequest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.UUID;

@Mixin(value = GetVillagerRequest.class, remap = false)
public abstract class GetVillagerRequestMixin {
    @Shadow
    @Final
    private UUID uuid;

    @ModifyVariable(method = "receive", at = @At("STORE"), ordinal = 0)
    private NbtCompound mcavie$addCalendarAge(NbtCompound data, ServerPlayerEntity player) {
        if (data != null && player.getServerWorld().getEntity(uuid) instanceof VillagerEntityMCA villager) {
            EditorAge.write(villager, player.getServerWorld(), data);
        } else if (data != null && player.getUuid().equals(uuid) && com.maitreyoshi.mcavie.life.PlayerAges.modeActive(player.getServer())) {
            int years = com.maitreyoshi.mcavie.life.PlayerAges.years(player);
            if (years >= 0) {
                data.putInt(EditorAge.YEARS, years);
                data.putInt(EditorAge.MIN_YEARS, 0);
                data.remove(EditorAge.SET_YEARS);
            }
        }
        return data;
    }
}
