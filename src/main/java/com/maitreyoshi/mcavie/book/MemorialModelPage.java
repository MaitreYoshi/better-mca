package com.maitreyoshi.mcavie.book;

import com.maitreyoshi.mcavie.book.client.MemorialModelRenderer;
import net.conczin.mca.client.book.pages.Page;
import net.conczin.mca.client.gui.ExtendedBookScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class MemorialModelPage extends Page {
    @Override
    public void render(ExtendedBookScreen screen, GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        MemorialModelRenderer.render(screen, context);
    }
}
