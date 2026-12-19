package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.VillageNews;
import com.maitreyoshi.mcavie.village.VillageServer;
import com.maitreyoshi.mcavie.village.VillageState;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.server.world.data.Village;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Village.class, remap = false)
public abstract class VillageMixin implements VillageState.Holder {
    @Unique
    private final VillageState mcavie$state = new VillageState();

    @Shadow
    @Final
    private java.util.Map<Integer, net.conczin.mca.server.world.data.Building> buildings;
    @Shadow
    @Final
    private java.util.Map<Integer, net.conczin.mca.server.world.data.ExternalBuilding> externalBuildings;
    @Shadow
    @Final
    private java.util.Map<Integer, net.conczin.mca.server.world.data.Structure> structures;
    @Shadow
    private net.conczin.mca.util.BlockBoxExtended box;

    @Override
    public VillageState mcavie$getState() {
        return mcavie$state;
    }

    @Inject(method = "<init>(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/server/level/ServerLevel;)V", at = @At("TAIL"), remap = true)
    private void mcavie$load(CompoundTag nbt, ServerLevel world, CallbackInfo ci) {
        if (nbt.contains(VillageState.NBT_KEY)) {
            mcavie$state.readNbt(com.maitreyoshi.mcavie.util.Nbt.compound(nbt, VillageState.NBT_KEY));
        }
        int[] zone = nbt.getIntArray("better_mca_zone");
        if (zone.length == 6 && ((Village) (Object) this).getBuildings().isEmpty()) {
            box = new net.conczin.mca.util.BlockBoxExtended(zone[0], zone[1], zone[2], zone[3], zone[4], zone[5]);
        }
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void mcavie$save(CallbackInfoReturnable<CompoundTag> cir) {
        cir.getReturnValue().put(VillageState.NBT_KEY, mcavie$state.toNbt());
    }

    @Inject(method = "calculateDimensions", at = @At("TAIL"))
    private void mcavie$drawnDimensions(CallbackInfo ci) {
        if (structures.isEmpty() && externalBuildings.isEmpty()) {
            return;
        }
        for (net.conczin.mca.server.world.data.Building b : buildings.values()) {
            if (com.maitreyoshi.mcavie.village.BuildingShape.of(b) != null) {
                net.minecraft.core.BlockPos p0 = b.getPos0();
                net.minecraft.core.BlockPos p1 = b.getPos1();
                box = new net.conczin.mca.util.BlockBoxExtended(Math.min(box.minX(), p0.getX()), Math.min(box.minY(), p0.getY()), Math.min(box.minZ(), p0.getZ()),
                        Math.max(box.maxX(), p1.getX()), Math.max(box.maxY(), p1.getY()), Math.max(box.maxZ(), p1.getZ()));
            }
        }
    }

    @Inject(method = "merge", at = @At("HEAD"))
    private void mcavie$merge(Village other, CallbackInfo ci) {
        mcavie$state.merge(VillageState.of(other));
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void mcavie$tick(ServerLevel world, long time, CallbackInfo ci) {
        VillageServer.tick((Village) (Object) this, world, time);
    }

    @Inject(method = "broadCastMessage(Lnet/minecraft/server/level/ServerLevel;Ljava/lang/String;Lnet/conczin/mca/entity/VillagerEntityMCA;Lnet/conczin/mca/entity/VillagerEntityMCA;)V",
            at = @At("HEAD"), cancellable = true, remap = true)
    private void mcavie$news(ServerLevel world, String event, VillagerEntityMCA suitor, VillagerEntityMCA mate, CallbackInfo ci) {
        if ("events.marry".equals(event)) {
            VillageNews.marriage(world, suitor, mate);
            ci.cancel();
        } else if ("events.baby".equals(event)) {
            ci.cancel();
        }
    }
}
