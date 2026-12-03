package com.maitreyoshi.mcavie.client;

import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.calendar.WorldCalendar.CalendarDate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

public final class CalendarHud {
    private static final int TOP = 4;
    private static final int PADDING = 3;

    private static CalendarDate cachedDate;
    private static Component cachedText;

    private CalendarHud() {
    }

    /** Appelé par le mixin sur Hud (chemin commun à Fabric et NeoForge). */
    public static void render(GuiGraphicsExtractor context) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.level == null || client.gui.hud.isHidden()) {
            return;
        }
        if (!player.getMainHandItem().is(Items.CLOCK) && !player.getOffhandItem().is(Items.CLOCK)) {
            return;
        }

        CalendarDate date = WorldCalendar.flowingNow(client.level);
        if (cachedText == null || !date.equals(cachedDate)) {
            cachedDate = date;
            cachedText = format(date);
        }
        Component text = cachedText;

        Font font = client.font;
        int width = font.width(text);
        int x = (context.guiWidth() - width) / 2;
        int top = top(client, context.guiHeight());
        context.fill(x - PADDING, top - PADDING, x + width + PADDING, top + font.lineHeight + PADDING - 1, 0x80000000);
        context.text(font, text, x, top, 0xFFFFFFFF);
    }

    private static int top(Minecraft client, int screenHeight) {
        int bars = ((com.maitreyoshi.mcavie.mixin.client.BossBarHudAccessor) client.gui.hud.getBossOverlay()).mcavie$getBossBars().size();
        if (bars == 0) {
            return TOP;
        }
        int shown = Math.min(bars, Math.max(1, (screenHeight / 3 - 12 + 18) / 19));
        return 22 + (shown - 1) * 19;
    }

    private static Component format(CalendarDate date) {
        Component dayOfMonth = date.day() == 1
                ? Component.translatable("calendar.mca_vie.first_day")
                : Component.literal(String.valueOf(date.day()));
        return Component.translatable("hud.mca_vie.calendar",
                Component.translatable("calendar.mca_vie.day." + date.dayOfWeek().getValue()),
                dayOfMonth,
                Component.translatable("calendar.mca_vie.month." + date.month()),
                date.year(),
                String.format("%02d:%02d", date.hour(), date.minute()));
    }
}
