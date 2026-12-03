package com.maitreyoshi.mcavie.village.client;

import com.maitreyoshi.mcavie.village.VillageNews;
import net.conczin.mca.item.ItemsMCA;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.ToastManager;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;

public final class VillageNewsToast implements Toast {
    private static final long DURATION = 6000L;
    private static final int WIDTH = 160;
    /** Hauteur maximale d'un encart : les 5 emplacements de 32 pixels. */
    private static final int MAX_LINES = (5 * 32 - 22) / 10;

    private final int kind;
    private final Text title;
    private final List<OrderedText> lines;
    private final ItemStack icon;
    private boolean sounded;

    public VillageNewsToast(int kind, Text body) {
        this.kind = kind;
        this.title = Text.translatable(switch (kind) {
            case VillageNews.MARRIAGE -> "toast.mca_vie.title.marriage";
            case VillageNews.DEATH, VillageNews.ZOMBIE -> "toast.mca_vie.title.death";
            default -> "toast.mca_vie.title.birth";
        });
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        List<OrderedText> wrapped = font.wrapLines(body, WIDTH - 36);
        this.lines = wrapped.size() > MAX_LINES ? wrapped.subList(0, MAX_LINES) : wrapped;
        this.icon = new ItemStack(switch (kind) {
            case VillageNews.BIRTH_BOY -> ItemsMCA.BABY_BOY.get();
            case VillageNews.BIRTH_GIRL -> ItemsMCA.BABY_GIRL.get();
            case VillageNews.MARRIAGE -> ItemsMCA.WEDDING_RING.get();
            case VillageNews.ZOMBIE -> Items.ZOMBIE_HEAD;
            default -> Items.SKELETON_SKULL;
        });
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return Math.max(32, 22 + 10 * lines.size());
    }

    @Override
    public Visibility draw(DrawContext context, ToastManager manager, long startTime) {
        if (!sounded) {
            sounded = true;
            playSound(manager.getClient());
        }
        int height = getHeight();
        context.drawTexture(TEXTURE, 0, 0, 0, 0, WIDTH, 4);
        for (int y = 4; y < height - 4; y += 24) {
            context.drawTexture(TEXTURE, 0, y, 0, 4, WIDTH, Math.min(24, height - 4 - y));
        }
        context.drawTexture(TEXTURE, 0, height - 4, 0, 28, WIDTH, 4);
        TextRenderer font = manager.getClient().textRenderer;
        context.drawText(font, title, 30, 7, titleColor(), false);
        for (int i = 0; i < lines.size(); i++) {
            context.drawText(font, lines.get(i), 30, 18 + i * 10, 0xFFFFFF, false);
        }
        context.drawItemWithoutEntity(icon, 8, (height - 16) / 2);
        return startTime >= DURATION ? Visibility.HIDE : Visibility.SHOW;
    }

    private int titleColor() {
        return switch (kind) {
            case VillageNews.BIRTH_BOY -> 0x7FC8FF;
            case VillageNews.BIRTH_GIRL -> 0xFFA6D9;
            case VillageNews.MARRIAGE -> 0xFFD966;
            case VillageNews.ZOMBIE -> 0x8FD16A;
            default -> 0xB8B8B8;
        };
    }

    private void playSound(MinecraftClient client) {
        SoundEvent sound;
        float pitch;
        switch (kind) {
            case VillageNews.MARRIAGE -> {
                sound = SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
                pitch = 1.2f;
            }
            case VillageNews.DEATH, VillageNews.ZOMBIE -> {
                sound = SoundEvents.BLOCK_BELL_USE;
                pitch = 0.6f;
            }
            default -> {
                sound = SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value();
                pitch = 1.5f;
            }
        }
        client.getSoundManager().play(PositionedSoundInstance.master(sound, pitch, 0.6f));
    }
}
