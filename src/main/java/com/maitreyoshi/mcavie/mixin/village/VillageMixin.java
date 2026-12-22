package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.VillageNews;
import com.maitreyoshi.mcavie.village.VillageServer;
import com.maitreyoshi.mcavie.village.VillageState;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.server.world.data.Village;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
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
    private net.conczin.mca.util.BlockBoxExtended box;

    @Override
    public VillageState mcavie$getState() {
        return mcavie$state;
    }

    @Inject(method = "<init>(Lnet/minecraft/nbt/NbtCompound;Lnet/minecraft/server/world/ServerWorld;)V", at = @At("TAIL"), remap = true)
    private void mcavie$load(NbtCompound nbt, ServerWorld world, CallbackInfo ci) {
        if (nbt.contains(VillageState.NBT_KEY)) {
            mcavie$state.readNbt(nbt.getCompound(VillageState.NBT_KEY));
        }
        mcavie$foundedArea();
    }

    @Unique
    private void mcavie$foundedArea() {
        int[] f = mcavie$state.founded;
        if (f == null) {
            return;
        }
        box = buildings.isEmpty()
                ? new net.conczin.mca.util.BlockBoxExtended(f[0], f[1], f[2], f[3], f[4], f[5])
                : new net.conczin.mca.util.BlockBoxExtended(Math.min(box.getMinX(), f[0]), Math.min(box.getMinY(), f[1]), Math.min(box.getMinZ(), f[2]),
                        Math.max(box.getMaxX(), f[3]), Math.max(box.getMaxY(), f[4]), Math.max(box.getMaxZ(), f[5]));
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void mcavie$save(CallbackInfoReturnable<NbtCompound> cir) {
        cir.getReturnValue().put(VillageState.NBT_KEY, mcavie$state.toNbt());
    }

    @Inject(method = "saveForClient", at = @At("RETURN"), require = 0)
    private void mcavie$saveForClient(CallbackInfoReturnable<NbtCompound> cir) {
        cir.getReturnValue().put(VillageState.NBT_KEY, mcavie$state.toNbt());
    }

    @Inject(method = "calculateDimensions", at = @At("HEAD"), cancellable = true)
    private void mcavie$emptyFounded(CallbackInfo ci) {
        if (buildings.isEmpty() && mcavie$state.founded != null) {
            mcavie$foundedArea();
            ci.cancel();
        }
    }

    @Inject(method = "calculateDimensions", at = @At("TAIL"))
    private void mcavie$foundedDimensions(CallbackInfo ci) {
        mcavie$foundedArea();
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
