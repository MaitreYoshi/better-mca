package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.VillageNews;
import com.maitreyoshi.mcavie.village.VillageServer;
import com.maitreyoshi.mcavie.village.VillageState;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.server.world.data.Village;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Village.class, remap = false)
public abstract class VillageMixin implements VillageState.Holder {
    @Unique
    private static final String MCAVIE$ZONE = "better_mca_zone";

    @Unique
    private final VillageState mcavie$state = new VillageState();

    @Override
    public VillageState mcavie$getState() {
        return mcavie$state;
    }

    @Inject(method = "<init>(Lnet/minecraft/nbt/NbtCompound;Lnet/minecraft/server/world/ServerWorld;)V", at = @At("TAIL"), remap = true)
    private void mcavie$load(NbtCompound nbt, ServerWorld world, CallbackInfo ci) {
        if (nbt.contains(VillageState.NBT_KEY)) {
            mcavie$state.readNbt(nbt.getCompound(VillageState.NBT_KEY));
        }
        int[] zone = nbt.getIntArray(MCAVIE$ZONE);
        if (zone.length == 6 && ((Village) (Object) this).getBuildings().isEmpty()) {
            ((com.maitreyoshi.mcavie.mixin.village.VillageAccessor) this).mcavie$setBox(new net.conczin.mca.util.BlockBoxExtended(zone[0], zone[1], zone[2], zone[3], zone[4], zone[5]));
        }
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void mcavie$save(CallbackInfoReturnable<NbtCompound> cir) {
        cir.getReturnValue().put(VillageState.NBT_KEY, mcavie$state.toNbt());
    }

    @Inject(method = "saveForClient", at = @At("RETURN"), require = 0)
    private void mcavie$saveForClient(CallbackInfoReturnable<NbtCompound> cir) {
        cir.getReturnValue().put(VillageState.NBT_KEY, mcavie$state.toNbt());
        Village village = (Village) (Object) this;
        if (village.getBuildings().isEmpty()) {
            net.minecraft.util.math.BlockBox box = village.getBox();
            cir.getReturnValue().putIntArray(MCAVIE$ZONE, new int[]{box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ()});
        }
    }

    @Inject(method = "merge", at = @At("HEAD"))
    private void mcavie$merge(Village other, CallbackInfo ci) {
        mcavie$state.merge(VillageState.of(other));
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void mcavie$tick(ServerWorld world, long time, CallbackInfo ci) {
        VillageServer.tick((Village) (Object) this, world, time);
    }

    @Inject(method = "broadCastMessage(Lnet/minecraft/server/world/ServerWorld;Ljava/lang/String;Lnet/conczin/mca/entity/VillagerEntityMCA;Lnet/conczin/mca/entity/VillagerEntityMCA;)V",
            at = @At("HEAD"), cancellable = true, remap = true)
    private void mcavie$news(ServerWorld world, String event, VillagerEntityMCA suitor, VillagerEntityMCA mate, CallbackInfo ci) {
        if ("events.marry".equals(event)) {
            VillageNews.marriage(world, suitor, mate);
            ci.cancel();
        } else if ("events.baby".equals(event)) {
            ci.cancel();
        }
    }
}
