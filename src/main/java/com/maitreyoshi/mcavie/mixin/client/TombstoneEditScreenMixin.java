package com.maitreyoshi.mcavie.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.maitreyoshi.mcavie.life.TombstoneDetails;
import com.maitreyoshi.mcavie.life.client.TombstoneClient;
import net.conczin.mca.block.TombstoneBlock;
import net.conczin.mca.client.gui.TombstoneEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Function;

@Mixin(value = TombstoneEditScreen.class, remap = false)
public abstract class TombstoneEditScreenMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/conczin/mca/block/TombstoneBlock$Data;getDisplayText(Ljava/util/function/Function;)Ljava/lang/String;"))
    private String mcavie$footerOnly(TombstoneBlock.Data data, Function<String, String> translate, Operation<String> original) {
        if (data.hasEntity() && data.getText().isBlank() && ((TombstoneDetails.Holder) data).mcavie$details() != null) {
            return TombstoneClient.epitaph(data, true);
        }
        return original.call(data, translate);
    }
}
