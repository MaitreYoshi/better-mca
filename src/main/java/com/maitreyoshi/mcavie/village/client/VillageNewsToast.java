package com.maitreyoshi.mcavie.village.client;

import com.maitreyoshi.mcavie.village.VillageNews;
import net.conczin.mca.registry.ItemsMCA;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.List;

public final class VillageNewsToast implements Toast {
    private static final long DURATION = 6000L;
    private static final int WIDTH = 160;
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("toast/advancement");
    /** Hauteur maximale d'un encart : les 5 emplacements de 32 pixels. */
    private static final int MAX_LINES = (5 * 32 - 22) / 10;

    private final int kind;
    private final Component title;
    private final List<FormattedCharSequence> lines;
    private final ItemStack icon;
    private boolean sounded;
    private Visibility visibility = Visibility.SHOW;

    public VillageNewsToast(int kind, Component body) {
        this.kind = kind;
        this.title = Component.translatable(switch (kind) {
            case VillageNews.MARRIAGE -> "toast.mca_vie.title.marriage";
            case VillageNews.DEATH, VillageNews.ZOMBIE -> "toast.mca_vie.title.death";
            default -> "toast.mca_vie.title.birth";
        });
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> wrapped = font.split(body, WIDTH - 36);
        this.lines = wrapped.size() > MAX_LINES ? wrapped.subList(0, MAX_LINES) : wrapped;
        this.icon = new ItemStack(switch (kind) {
            case VillageNews.BIRTH_BOY -> ItemsMCA.BABY_BOY;
            case VillageNews.BIRTH_GIRL -> ItemsMCA.BABY_GIRL;
            case VillageNews.MARRIAGE -> ItemsMCA.WEDDING_RING;
            case VillageNews.ZOMBIE -> Items.ZOMBIE_HEAD;
            default -> Items.SKELETON_SKULL;
        });
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        return Math.max(32, 22 + 10 * lines.size());
    }

    @Override
    public Visibility getWantedVisibility() {
        return visibility;
    }

    @Override
    public void update(ToastManager manager, long visibleTime) {
        if (!sounded) {
            sounded = true;
            playSound(Minecraft.getInstance());
        }
        visibility = visibleTime >= DURATION ? Visibility.HIDE : Visibility.SHOW;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, Font font, long visibleTime) {
        int height = height();
        background(context, 0, 0, 4);
        for (int y = 4; y < height - 4; y += 24) {
            background(context, 4, y, Math.min(24, height - 4 - y));
        }
        background(context, 28, height - 4, 4);
        context.text(font, title, 30, 7, titleColor(), false);
        for (int i = 0; i < lines.size(); i++) {
            context.text(font, lines.get(i), 30, 18 + i * 10, 0xFFFFFFFF, false);
        }
        context.fakeItem(icon, 8, (height - 16) / 2);
    }

    private static void background(GuiGraphicsExtractor context, int v, int y, int h) {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, WIDTH, 32, 0, v, 0, y, WIDTH, h);
    }

    private int titleColor() {
        return switch (kind) {
            case VillageNews.BIRTH_BOY -> 0xFF7FC8FF;
            case VillageNews.BIRTH_GIRL -> 0xFFFFA6D9;
            case VillageNews.MARRIAGE -> 0xFFFFD966;
            case VillageNews.ZOMBIE -> 0xFF8FD16A;
            default -> 0xFFB8B8B8;
        };
    }

    private void playSound(Minecraft client) {
        SoundEvent sound;
        float pitch;
        switch (kind) {
            case VillageNews.MARRIAGE -> {
                sound = SoundEvents.NOTE_BLOCK_BELL.value();
                pitch = 1.2f;
            }
            case VillageNews.DEATH, VillageNews.ZOMBIE -> {
                sound = SoundEvents.BELL_BLOCK;
                pitch = 0.6f;
            }
            default -> {
                sound = SoundEvents.NOTE_BLOCK_CHIME.value();
                pitch = 1.5f;
            }
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 0.6f));
    }
}
