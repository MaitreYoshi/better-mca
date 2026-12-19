package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.calendar.StartYear;
import com.maitreyoshi.mcavie.calendar.TimeSpeed;
import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.WorldCreator;
import net.minecraft.client.gui.tab.GridScreenTab;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.GridWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.TextWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

@Mixin(targets = "net.minecraft.client.gui.screen.world.CreateWorldScreen$GameTab")
public abstract class CreateWorldGameTabMixin extends GridScreenTab {
    private CreateWorldGameTabMixin(Text title) {
        super(title);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void mcavie$addTimeSpeed(CreateWorldScreen screen, CallbackInfo ci) {
        WorldCreator creator = screen.getWorldCreator();
        CyclingButtonWidget<TimeSpeed> button = CyclingButtonWidget.<TimeSpeed>builder(speed -> Text.translatable("gamerule.betterMcaTimeSpeed." + speed.name().toLowerCase(Locale.ROOT)))
                .values(TimeSpeed.values())
                .initially(WorldCalendar.TIME_SPEED.get(creator.getGameRules()))
                .tooltip(speed -> Tooltip.of(Text.translatable("gamerule.betterMcaTimeSpeed.description")))
                .build(0, 0, 210, 20, Text.translatable("gamerule.betterMcaTimeSpeed"),
                        (widget, speed) -> WorldCalendar.TIME_SPEED.set(creator.getGameRules(), speed, null));
        grid.add(button, 5, 0, grid.copyPositioner().alignHorizontalCenter());
        creator.addListener(c -> button.setValue(WorldCalendar.TIME_SPEED.get(c.getGameRules())));
        CyclingButtonWidget<Boolean> generation = CyclingButtonWidget.onOffBuilder(
                        creator.getGameRules().getBoolean(com.maitreyoshi.mcavie.life.Rebirth.RULE))
                .tooltip(on -> Tooltip.of(Text.translatable("gamerule.betterMcaGenerationMode.description")))
                .build(0, 0, 116, 20, Text.translatable("gamerule.betterMcaGenerationMode"),
                        (widget, on) -> creator.getGameRules().get(com.maitreyoshi.mcavie.life.Rebirth.RULE).set(on, null));
        net.minecraft.client.font.TextRenderer font = net.minecraft.client.MinecraftClient.getInstance().textRenderer;
        Text yearLabel = Text.translatable("gui.better_mca.start_year");
        TextFieldWidget year = new TextFieldWidget(font, 0, 0, 40, 18, Text.translatable("gamerule.betterMcaStartYear"));
        year.setMaxLength(4);
        year.setTextPredicate(text -> text.chars().allMatch(c -> c >= '0' && c <= '9'));
        year.setText(String.valueOf(StartYear.get(creator.getGameRules())));
        year.setTooltip(Tooltip.of(Text.translatable("gamerule.betterMcaStartYear.description")));
        year.setChangedListener(text -> StartYear.set(creator.getGameRules(), mcavie$year(text), null));
        GridWidget row = new GridWidget();
        row.setColumnSpacing(4);
        row.add(generation, 0, 0);
        row.add(new TextWidget(46, 20, yearLabel, font).alignRight(), 0, 1);
        row.add(year, 0, 2, row.copyPositioner().alignVerticalCenter());
        grid.add(row, 6, 0, grid.copyPositioner().alignHorizontalCenter());
        creator.addListener(c -> {
            int value = StartYear.get(c.getGameRules());
            if (value != mcavie$year(year.getText())) {
                year.setText(String.valueOf(value));
            }
        });
        creator.addListener(c -> generation.setValue(c.getGameRules().getBoolean(com.maitreyoshi.mcavie.life.Rebirth.RULE)));
    }

    @Unique
    private static int mcavie$year(String text) {
        return text.isEmpty() ? StartYear.DEFAULT : StartYear.clamp(Integer.parseInt(text));
    }
}
