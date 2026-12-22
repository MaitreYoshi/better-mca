package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.Prestige;
import com.maitreyoshi.mcavie.village.VillageRights;
import net.conczin.mca.network.c2s.ReportBuildingMessage;
import net.conczin.mca.resources.BuildingTypes;
import net.conczin.mca.resources.data.BuildingType;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Mixin(value = ReportBuildingMessage.class, remap = false)
public abstract class ReportBuildingMessageMixin {
    @Shadow
    @Final
    private ReportBuildingMessage.Action action;
    @Shadow
    @Final
    private String data;

    @Inject(method = "handleServer", at = @At("HEAD"), cancellable = true)
    private void mcavie$checkForceType(ServerPlayer player, CallbackInfo ci) {
        VillageManager villages = VillageManager.get(player.serverLevel());
        Optional<Village> village = villages.findNearestVillage(player);

        if (village.isEmpty() && (action == ReportBuildingMessage.Action.FULL_SCAN || action == ReportBuildingMessage.Action.AUTO_SCAN)) {
            player.displayClientMessage(Component.translatable("msg.better_mca.village.too_far"), true);
            ci.cancel();
            return;
        }
        if ((action == ReportBuildingMessage.Action.SCAN_ROOM || action == ReportBuildingMessage.Action.ADD_BUILDING
                || action == ReportBuildingMessage.Action.ADD_ATTACHMENT || action == ReportBuildingMessage.Action.SET_ROOM_INHERITANCE)
                && village.isPresent() && player.isHolding(net.conczin.mca.registry.ItemsMCA.BLUEPRINT)
                && com.maitreyoshi.mcavie.village.DrawnStructures.rescanAt(villages, player.serverLevel(), player.blockPosition(), true) != null) {
            player.displayClientMessage(Component.translatable("blueprint.roomUpdated"), true);
            GetVillageRequestInvoker.mcavie$sendResponse(player);
            ci.cancel();
            return;
        }
        if (action != ReportBuildingMessage.Action.FORCE_TYPE || data == null || data.equals("blocked")) {
            return;
        }
        BlockPos pos = player.blockPosition();
        Optional<Building> building = village.flatMap(v -> v.getBuildings().values().stream()
                .filter(b -> b.containsPos(pos))
                .filter(b -> !b.getBuildingType().grouped())
                .findAny());
        if (village.isEmpty() || building.isEmpty() || building.get().getType().equals(data)) {
            return;
        }

        if (!VillageRights.personalRank(village.get(), player).isAtLeast(VillageRights.FORCE_TYPE)) {
            player.displayClientMessage(Component.translatable("msg.better_mca.rights.denied", Component.translatable(VillageRights.FORCE_TYPE.getTranslationKey())), true);
            ci.cancel();
            return;
        }

        BuildingType type = BuildingTypes.getInstance().getServerBuildingTypes().get(data);
        if (type == null || !Prestige.hasRequiredBlocks(type, building.get())) {
            player.displayClientMessage(Component.translatable("msg.better_mca.force.missing"), true);
            ci.cancel();
        }
    }
}
