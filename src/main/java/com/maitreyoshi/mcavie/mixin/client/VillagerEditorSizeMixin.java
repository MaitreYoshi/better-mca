package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.size.ExtraordinarySize;
import com.maitreyoshi.mcavie.size.client.ExtraordinarySizeClient;
import net.conczin.mca.client.gui.VillagerEditorScreen;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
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

    protected VillagerEditorSizeMixin(Text title) {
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
        for (Element element : children()) {
            if (element instanceof ClickableWidget widget && widget.getX() >= x && widget.getX() < x + WIDTH) {
                bottom = Math.max(bottom, widget.getY() + widget.getHeight());
            }
        }
        int y = Math.min(bottom + 4, height - 22);
        boolean on = ExtraordinarySize.active();
        ButtonWidget button = ButtonWidget.builder(
                        Text.translatable("gui.better_mca.extraordinary_size", on ? ScreenTexts.ON : ScreenTexts.OFF),
                        b -> {
                            boolean next = !ExtraordinarySize.active();
                            ExtraordinarySizeClient.request(next);
                            ExtraordinarySize.setActive(next);
                            villager.calculateDimensions();
                            b.setMessage(Text.translatable("gui.better_mca.extraordinary_size", next ? ScreenTexts.ON : ScreenTexts.OFF));
                        })
                .dimensions(x, y, WIDTH, 20)
                .tooltip(Tooltip.of(Text.translatable(ExtraordinarySizeClient.canChange()
                        ? "gui.better_mca.extraordinary_size.tooltip" : "gui.better_mca.extraordinary_size.denied")))
                .build();
        button.active = ExtraordinarySizeClient.canChange();
        addDrawableChild(button);
    }
}
