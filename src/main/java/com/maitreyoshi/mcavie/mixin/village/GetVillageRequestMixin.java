package com.maitreyoshi.mcavie.mixin.village;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.maitreyoshi.mcavie.village.BigVillage;
import com.maitreyoshi.mcavie.village.PlanZones;
import net.minecraft.entity.Entity;
import java.util.Optional;
import com.maitreyoshi.mcavie.village.VillageState;
import net.conczin.mca.cobalt.network.Message;
import net.conczin.mca.network.s2c.GetVillageResponse;
import net.conczin.mca.network.c2s.GetVillageRequest;
import net.conczin.mca.server.world.data.FamilyTree;
import net.conczin.mca.server.world.data.FamilyTreeNode;
import net.conczin.mca.server.world.data.Village;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GetVillageRequest.class, remap = false)
public abstract class GetVillageRequestMixin {
    @Inject(method = "receive", at = @At("HEAD"))
    private void mcavie$markDead(ServerPlayerEntity player, CallbackInfo ci) {
        Village.findNearest(player).ifPresent(village -> {
            VillageState state = VillageState.of(village);
            state.deadResidents.clear();
            FamilyTree tree = FamilyTree.get(player.getServerWorld());
            for (java.util.UUID uuid : village.getResidentNames().keySet()) {
                if (tree.getOrEmpty(uuid).map(FamilyTreeNode::isDeceased).orElse(false)) {
                    state.deadResidents.add(uuid);
                }
            }
        });
    }

    @WrapOperation(method = "receive", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/conczin/mca/cobalt/network/NetworkHandler;sendToPlayer(Lnet/conczin/mca/cobalt/network/Message;Lnet/minecraft/server/network/ServerPlayerEntity;)V"))
    private void mcavie$bigVillage(Message message, ServerPlayerEntity player, Operation<Void> original) {
        if (!(message instanceof GetVillageResponse) || !BigVillage.send(message, player)) {
            original.call(message, player);
        }
    }

    @WrapOperation(method = "receive", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/conczin/mca/server/world/data/Village;findNearest(Lnet/minecraft/entity/Entity;)Ljava/util/Optional;"))
    private Optional<Village> mcavie$planZone(Entity entity, Operation<Optional<Village>> original) {
        Optional<Village> found = original.call(entity);
        if (found.isEmpty() && entity instanceof ServerPlayerEntity player) {
            found = PlanZones.around(player);
            if (found.isEmpty()) {
                PlanZones.sendNearby(player);
            }
        }
        return found;
    }
}
