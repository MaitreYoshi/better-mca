package com.maitreyoshi.mcavie.client;

import com.maitreyoshi.mcavie.life.EditorAge;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.IntConsumer;

public class CalendarAgeSlider extends SliderWidget {
    private final int min;
    private final IntConsumer onChange;

    public CalendarAgeSlider(int x, int y, int width, int height, int min, int years, IntConsumer onChange) {
        super(x, y, width, height, Text.empty(), 0);
        this.min = Math.max(0, Math.min(min, EditorAge.MAX_YEARS));
        this.onChange = onChange;
        int clamped = Math.max(this.min, Math.min(EditorAge.MAX_YEARS, years));
        this.value = EditorAge.MAX_YEARS == this.min ? 0 : (clamped - this.min) / (double) (EditorAge.MAX_YEARS - this.min);
        updateMessage();
    }

    private int years() {
        return min + (int) Math.round(value * (EditorAge.MAX_YEARS - min));
    }

    @Override
    protected void updateMessage() {
        setMessage(Text.translatable("gui.better_mca.editor_age", years()));
    }

    @Override
    protected void applyValue() {
        onChange.accept(years());
    }
}
