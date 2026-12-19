package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.village.VillageJustice;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.MoveState;
import net.conczin.mca.entity.interaction.EntityCommandHandler;
import net.conczin.mca.entity.interaction.VillagerCommandHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VillagerCommandHandler.class, remap = false)
public abstract class VillagerCommandHandlerMixin extends EntityCommandHandler<VillagerEntityMCA> {
    private VillagerCommandHandlerMixin(VillagerEntityMCA entity) {
        super(entity);
    }

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private void mcavie$noFollowInPrison(ServerPlayer player, String command, CallbackInfoReturnable<Boolean> cir) {
        if (MoveState.byCommand(command).filter(s -> s == MoveState.FOLLOW).isPresent() && VillageJustice.isImprisoned(entity)) {
            player.displayClientMessage(Component.translatable("msg.better_mca.prisoner.no_follow", entity.getName()).withStyle(ChatFormatting.RED), true);
            cir.setReturnValue(true);
        }
    }
}
