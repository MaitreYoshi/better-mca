package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.calendar.StartYear;
import com.maitreyoshi.mcavie.calendar.TimeSpeed;
import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;

@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$GameTab")
public abstract class CreateWorldGameTabMixin extends GridLayoutTab {
    private CreateWorldGameTabMixin(Component title) {
        super(title);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void mcavie$addTimeSpeed(CreateWorldScreen screen, CallbackInfo ci) {
        WorldCreationUiState creator = screen.getUiState();
        CycleButton<TimeSpeed> button = CycleButton.<TimeSpeed>builder(speed -> Component.translatable("gamerule.betterMcaTimeSpeed." + speed.name().toLowerCase(Locale.ROOT)),
                        WorldCalendar.TIME_SPEED.get(creator.getGameRules()))
                .withValues(TimeSpeed.values())
                .withTooltip(speed -> Tooltip.create(Component.translatable("gamerule.betterMcaTimeSpeed.description")))
                .create(0, 0, 210, 20, Component.translatable("gamerule.betterMcaTimeSpeed"),
                        (widget, speed) -> WorldCalendar.TIME_SPEED.set(creator.getGameRules(), speed, null));
        layout.addChild(button, 5, 0, layout.newCellSettings().alignHorizontallyCenter());
        creator.addListener(c -> button.setValue(WorldCalendar.TIME_SPEED.get(c.getGameRules())));
        CycleButton<Boolean> generation = CycleButton.onOffBuilder(
                        creator.getGameRules().get(com.maitreyoshi.mcavie.life.Rebirth.RULE))
                .withTooltip(on -> Tooltip.create(Component.translatable("gamerule.betterMcaGenerationMode.description")))
                .create(0, 0, 116, 20, Component.translatable("gamerule.betterMcaGenerationMode"),
                        (widget, on) -> creator.getGameRules().set(com.maitreyoshi.mcavie.life.Rebirth.RULE, on, null));
        net.minecraft.client.gui.Font font = net.minecraft.client.Minecraft.getInstance().font;
        Component yearLabel = Component.translatable("gui.better_mca.start_year");
        EditBox year = new EditBox(font, 0, 0, 40, 18, Component.translatable("gamerule.betterMcaStartYear"));
        year.setMaxLength(4);
        year.setValue(String.valueOf(StartYear.get(creator.getGameRules())));
        year.setTooltip(Tooltip.create(Component.translatable("gamerule.betterMcaStartYear.description")));
        year.setResponder(text -> {
            String digits = text.replaceAll("[^0-9]", "");
            if (!digits.equals(text)) {
                year.setValue(digits);
                return;
            }
            StartYear.set(creator.getGameRules(), mcavie$year(text), null);
        });
        GridLayout row = new GridLayout();
        row.columnSpacing(4);
        row.addChild(generation, 0, 0);
        row.addChild(new StringWidget(yearLabel, font).setMaxWidth(46), 0, 1, row.newCellSettings().paddingLeft(Math.max(0, 46 - font.width(yearLabel))).alignVerticallyMiddle());
        row.addChild(year, 0, 2, row.newCellSettings().alignVerticallyMiddle());
        layout.addChild(row, 6, 0, layout.newCellSettings().alignHorizontallyCenter());
        creator.addListener(c -> {
            int value = StartYear.get(c.getGameRules());
            if (value != mcavie$year(year.getValue())) {
                year.setValue(String.valueOf(value));
            }
        });
        creator.addListener(c -> generation.setValue(c.getGameRules().get(com.maitreyoshi.mcavie.life.Rebirth.RULE)));
    }

    @Unique
    private static int mcavie$year(String text) {
        return text.isEmpty() ? StartYear.DEFAULT : StartYear.clamp(Integer.parseInt(text));
    }
}
