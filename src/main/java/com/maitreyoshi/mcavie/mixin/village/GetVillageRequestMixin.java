package com.maitreyoshi.mcavie.mixin.village;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.maitreyoshi.mcavie.village.BigVillage;
import com.maitreyoshi.mcavie.village.PlanZones;
import com.maitreyoshi.mcavie.village.VillageState;
import net.conczin.mca.network.HandleablePayload;
import net.conczin.mca.network.c2s.GetVillageRequest;
import net.conczin.mca.network.s2c.GetVillageResponse;
import net.conczin.mca.server.world.data.FamilyTree;
import net.conczin.mca.server.world.data.FamilyTreeNode;
import net.conczin.mca.server.world.data.Village;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Mixin(value = GetVillageRequest.class, remap = false)
public abstract class GetVillageRequestMixin {
    @Inject(method = "handleServer", at = @At("HEAD"))
    private void mcavie$markDead(ServerPlayer player, CallbackInfo ci) {
        Village.findNearest(player).ifPresent(village -> {
            VillageState state = VillageState.of(village);
            state.deadResidents.clear();
            FamilyTree tree = FamilyTree.get(player.serverLevel());
            for (java.util.UUID uuid : village.getResidentNames().keySet()) {
                if (tree.getOrEmpty(uuid).map(FamilyTreeNode::isDeceased).orElse(false)) {
                    state.deadResidents.add(uuid);
                }
            }
        });
    }

    @WrapOperation(method = "sendResponse", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/conczin/mca/network/Network;sendToPlayer(Lnet/conczin/mca/network/HandleablePayload;Lnet/minecraft/server/level/ServerPlayer;)V"))
    private static void mcavie$bigVillage(HandleablePayload message, ServerPlayer player, Operation<Void> original) {
        if (message instanceof GetVillageResponse response) {
            mcavie$zone(response, player);
            if (BigVillage.send(response, player)) {
                return;
            }
        }
        original.call(message, player);
    }

    @WrapOperation(method = "sendResponse", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/conczin/mca/server/world/data/Village;findNearest(Lnet/minecraft/world/entity/Entity;)Ljava/util/Optional;"))
    private static Optional<Village> mcavie$planZone(Entity entity, Operation<Optional<Village>> original) {
        Optional<Village> found = original.call(entity);
        if (found.isEmpty() && entity instanceof ServerPlayer player) {
            found = PlanZones.zone(player);
            if (found.isEmpty()) {
                PlanZones.sendNearby(player);
            }
        }
        return found;
    }

    @Unique
    private static void mcavie$zone(GetVillageResponse response, ServerPlayer player) {
        PlanZones.resolve(player, response.data().getInt("id")).filter(v -> v.getBuildings().isEmpty()).ifPresent(village -> {
            BoundingBox box = village.getBox();
            response.data().putIntArray("better_mca_zone", new int[]{box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()});
        });
    }
}
