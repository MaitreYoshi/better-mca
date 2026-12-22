package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.VillageRights;
import net.conczin.mca.network.c2s.SaveVillageMessage;
import net.conczin.mca.resources.Rank;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SaveVillageMessage.class, remap = false)
public abstract class SaveVillageMessageMixin {
    @Shadow
    @Final
    private int id;
    @Shadow
    @Final
    private SaveVillageMessage.Field field;
    @Shadow
    @Final
    private float value;

    @Inject(method = "handleServer", at = @At("HEAD"), cancellable = true)
    private void mcavie$checkRights(ServerPlayer player, CallbackInfo ci) {
        ci.cancel();
        VillageManager.get(player.serverLevel()).getOrEmpty(id).ifPresent(village -> {
            Rank rank = VillageRights.personalRank(village, player);
            if (field == null || !Float.isFinite(value)) {
                return;
            }
            switch (field) {
                case TAXES -> {
                    if (rank.isAtLeast(VillageRights.SET_TAXES)) {
                        village.setTaxes(VillageRights.clampTaxes(village, value));
                    }
                }
                case POPULATION -> {
                    if (rank.isAtLeast(VillageRights.SET_BIRTHS)) {
                        village.setPopulationThreshold(Math.max(0, Math.min(1, value)));
                    }
                }
                case MARRIAGE -> {
                    if (rank.isAtLeast(VillageRights.SET_MARRIAGES)) {
                        village.setMarriageThreshold(Math.max(0, Math.min(1, value)));
                    }
                }
            }
            village.markDirty();
        });
    }
}
