package com.maitreyoshi.mcavie.book;

import com.maitreyoshi.mcavie.book.client.MemorialModelRenderer;
import net.conczin.mca.client.book.pages.Page;
import net.conczin.mca.client.gui.ExtendedBookScreen;
import net.minecraft.client.gui.GuiGraphics;

public class MemorialModelPage extends Page {
    @Override
    public void render(ExtendedBookScreen screen, GuiGraphics context, int mouseX, int mouseY, float delta) {
        MemorialModelRenderer.render(screen, context);
    }
}
