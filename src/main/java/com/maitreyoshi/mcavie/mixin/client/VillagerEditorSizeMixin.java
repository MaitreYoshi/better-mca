package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.size.ExtraordinarySize;
import com.maitreyoshi.mcavie.size.client.ExtraordinarySizeClient;
import net.conczin.mca.client.gui.VillagerEditorScreen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = VillagerEditorScreen.class, remap = false)
public abstract class VillagerEditorSizeMixin extends Screen {
    @Unique
    private static final int WIDTH = 175;

    @Shadow
    protected String page;

    @Shadow
    @Final
    UUID villagerUUID;

    @Shadow
    @Final
    UUID playerUUID;

    @Shadow
    @Final
    protected net.conczin.mca.entity.VillagerEntityMCA villager;

    protected VillagerEditorSizeMixin(Component title) {
        super(title);
    }

    @Unique
    private boolean mcavie$sizeToggleShown() {
        return "body".equals(page) && villagerUUID.equals(playerUUID);
    }

    @Inject(method = "fitColorPickerSize", at = @At("RETURN"), cancellable = true)
    private void mcavie$makeRoomForSizeToggle(int y, int preferredSize, CallbackInfoReturnable<Integer> cir) {
        if (mcavie$sizeToggleShown()) {
            cir.setReturnValue(Math.max(48, Math.min(preferredSize, height - y - 8 - 24)));
        }
    }

    @Inject(method = "setPage", at = @At("TAIL"))
    private void mcavie$addSizeToggle(String newPage, CallbackInfo ci) {
        if (!mcavie$sizeToggleShown()) {
            return;
        }
        int x = width / 2;
        int bottom = height / 2 - 80;
        for (GuiEventListener element : children()) {
            if (element instanceof AbstractWidget widget && widget.getX() >= x && widget.getX() < x + WIDTH) {
                bottom = Math.max(bottom, widget.getY() + widget.getHeight());
            }
        }
        int y = Math.min(bottom + 4, height - 22);
        boolean on = ExtraordinarySize.active();
        Button button = Button.builder(
                        Component.translatable("gui.better_mca.extraordinary_size", on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF),
                        b -> {
                            boolean next = !ExtraordinarySize.active();
                            ExtraordinarySizeClient.request(next);
                            ExtraordinarySize.setActive(next);
                            villager.refreshDimensions();
                            b.setMessage(Component.translatable("gui.better_mca.extraordinary_size", next ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF));
                        })
                .bounds(x, y, WIDTH, 20)
                .tooltip(Tooltip.create(Component.translatable(ExtraordinarySizeClient.canChange()
                        ? "gui.better_mca.extraordinary_size.tooltip" : "gui.better_mca.extraordinary_size.denied")))
                .build();
        button.active = ExtraordinarySizeClient.canChange();
        addRenderableWidget(button);
    }
}
