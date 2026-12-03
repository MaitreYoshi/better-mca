package com.maitreyoshi.mcavie.life.client;

import net.minecraft.client.input.MouseButtonEvent;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.life.Rebirth;
import net.conczin.mca.registry.EntitiesMCA;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import com.maitreyoshi.mcavie.tree.client.TreeClient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Choix du corps dans lequel renaître (mode génération). */
public class RebirthScreen extends Screen {
    private static final int MAX_CARD_W = 74;
    private static final int CARD_H = 118;
    private static final int GAP = 6;

    private final List<RebirthClient.Candidate> candidates;
    private final List<VillagerEntityMCA> portraits = new ArrayList<>();
    private boolean sent;
    private int selected = -1;
    private boolean confirmNormal;
    @Nullable
    private Button wakeButton;

    public RebirthScreen(List<RebirthClient.Candidate> candidates) {
        super(Component.translatable("gui.mca_vie.rebirth.title"));
        this.candidates = candidates;
    }

    @Override
    protected void init() {
        if (portraits.isEmpty() && minecraft != null && minecraft.level != null) {
            for (RebirthClient.Candidate candidate : candidates) {
                VillagerEntityMCA villager = (candidate.female() ? EntitiesMCA.FEMALE_VILLAGER : EntitiesMCA.MALE_VILLAGER).create(minecraft.level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
                if (villager != null) {
                    // sans identifiant, le rendu MCA 8 lève une exception et le corps reste invisible
                    villager.setId(com.maitreyoshi.mcavie.compat.client.GuiEntity.fakeId());
                    try {
                        villager.readAdditionalSaveData(com.maitreyoshi.mcavie.compat.Nbt.input(candidate.look(), minecraft.level.registryAccess()));
                    } catch (RuntimeException ignored) {
                        // apparence partielle : le portrait reste celui par défaut
                    }
                }
                portraits.add(villager);
            }
        }
        confirmNormal = false;
        addRenderableWidget(Button.builder(Component.translatable("gui.mca_vie.rebirth.normal"), b -> {
            if (!confirmNormal) {
                confirmNormal = true;
                select(-1);
                b.setMessage(Component.translatable("gui.mca_vie.rebirth.normal_confirm"));
                return;
            }
            pick(null);
        }).bounds(width / 2 - 155, height - 30, 150, 20).build());
        wakeButton = addRenderableWidget(Button.builder(Component.translatable("gui.mca_vie.rebirth.choose"), b -> {
            if (selected >= 0 && selected < candidates.size()) {
                pick(candidates.get(selected).id());
            }
        }).bounds(width / 2 + 5, height - 30, 150, 20).build());
        select(selected);
    }

    private void select(int index) {
        selected = index;
        if (wakeButton == null) {
            return;
        }
        wakeButton.active = index >= 0 && index < candidates.size();
        wakeButton.setMessage(wakeButton.active
                ? Component.translatable("gui.mca_vie.rebirth.wake_as", candidates.get(index).name())
                : Component.translatable("gui.mca_vie.rebirth.choose"));
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Une seule ligne de cartes (5 au plus), qui rétrécit si l'écran est étroit. */
    private int cardWidth() {
        int n = Math.max(1, candidates.size());
        return Math.max(40, Math.min(MAX_CARD_W, (width - 16 - GAP * (n - 1)) / n));
    }

    private int cardX(int index) {
        int n = candidates.size();
        int w = cardWidth();
        int rowWidth = n * w + (n - 1) * GAP;
        return (width - rowWidth) / 2 + index * (w + GAP);
    }

    private int cardY(int index) {
        return Math.max(40, Math.min(48, height - 36 - CARD_H));
    }

    private int indexAt(double mouseX, double mouseY) {
        for (int i = 0; i < candidates.size(); i++) {
            int x = cardX(i);
            int y = cardY(i);
            if (mouseX >= x && mouseX < x + cardWidth() && mouseY >= y && mouseY < y + CARD_H) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, width, height, 0xE0100808, 0xF0000000);
        context.centeredText(font, title, width / 2, 14, 0xFFF0E0C0);
        Component hint = sent ? Component.translatable("gui.mca_vie.rebirth.waking") : Component.translatable("gui.mca_vie.rebirth.hint");
        context.centeredText(font, hint, width / 2, 28, 0xFFA09890);
        int hovered = sent ? -1 : indexAt(mouseX, mouseY);
        int treeHintY = cardY(0) + CARD_H + 16;
        if (!sent && treeHintY + 9 < height - 32) {
            context.centeredText(font, Component.translatable("gui.mca_vie.rebirth.tree_hint"), width / 2, treeHintY, 0xFF807868);
        }
        if (grow.length != candidates.size()) {
            grow = new float[candidates.size()];
        }
        for (int i = 0; i < grow.length; i++) {
            grow[i] = Mth.clamp(grow[i] + (i == hovered ? 0.2f : -0.2f) * delta, 0, 1);
        }
        // la carte survolée est dessinée en dernier, par-dessus ses voisines
        for (int i = 0; i < candidates.size(); i++) {
            if (i != hovered) {
                drawCard(context, i, i == selected, mouseX, mouseY);
            }
        }
        if (hovered >= 0) {
            drawCard(context, hovered, true, mouseX, mouseY);
        }
        super.extractRenderState(context, mouseX, mouseY, delta);
    }

    private float[] grow = new float[0];

    private void drawCard(GuiGraphicsExtractor context, int i, boolean hovered, int mouseX, int mouseY) {
        RebirthClient.Candidate candidate = candidates.get(i);
        int cardW = cardWidth();
        int x = cardX(i);
        int y = cardY(i);
        float g = grow[i] * grow[i] * (3 - 2 * grow[i]);
        float scale = 1 + 0.18f * g;
        context.pose().pushMatrix();
        if (g > 0) {
            float cx = x + cardW / 2f;
            float cy = y + CARD_H / 2f;
            context.pose().translate(cx, cy);
            context.pose().scale(scale, scale);
            context.pose().translate(-cx, -cy);
        }
        {
            context.fill(x, y, x + cardW, y + CARD_H, hovered ? 0xE0302418 : 0x40FFFFFF);
            context.outline(x, y, cardW, CARD_H, hovered ? 0xFFF0D090 : 0x60FFFFFF);
            VillagerEntityMCA portrait = i < portraits.size() ? portraits.get(i) : null;
            if (portrait != null) {
                try {
                    // le portrait ignore la transformation : on agrandit nous-mêmes son cadre
                    float cx = x + cardW / 2f;
                    float cy = y + CARD_H / 2f;
                    InventoryScreen.extractEntityInInventoryFollowsMouse(context,
                            Math.round(cx + (x + 1 - cx) * scale), Math.round(cy + (y + 4 - cy) * scale),
                            Math.round(cx + (x + cardW - 1 - cx) * scale), Math.round(cy + (y + 86 - cy) * scale),
                            Math.round(Math.min(34, cardW / 2) * scale), 0.0625f, mouseX, mouseY, portrait);
                } catch (RuntimeException ignored) {
                    // rendu MCA impossible pour ce portrait
                }
            }
            drawCentered(context, Component.literal(candidate.name()), x, y + 88, 0xFFFFFFFF);
            drawCentered(context, relation(candidate), x, y + 98, 0xFFC0B090);
            if (candidate.years() >= 0) {
                drawCentered(context, Component.translatable("gui.mca_vie.rebirth.age", candidate.years()), x, y + 108, 0xFF909090);
            }
        }
        context.pose().popMatrix();
    }

    /** Texte centré ; trop long, il défile vers la gauche puis revient. */
    private void drawCentered(GuiGraphicsExtractor context, Component text, int cardX, int y, int color) {
        int cardW = cardWidth();
        String line = text.getString();
        int textW = font.width(line);
        int avail = cardW - 4;
        if (textW <= avail) {
            context.text(font, line, cardX + (cardW - textW) / 2, y, color);
            return;
        }
        // glisse lentement vers la gauche jusqu'à la fin du nom, s'arrête, puis revient au début
        int overflow = textW - avail;
        float speed = 12f;
        float travel = overflow / speed;
        float pause = 1.5f;
        float t = (net.minecraft.util.Util.getMillis() / 1000f) % (2 * (travel + pause));
        float shift = t < pause ? 0 : t < pause + travel ? (t - pause) / travel
                : t < 2 * pause + travel ? 1 : 1 - (t - 2 * pause - travel) / travel;
        int offset = -Math.round(overflow * shift);
        // en 26.2 la zone de découpe suit d'elle-même la transformation (carte agrandie)
        context.enableScissor(cardX + 2, y - 1, cardX + 2 + avail, y + 10);
        context.text(font, line, cardX + 2 + offset, y, color);
        context.disableScissor();
    }

    private static Component relation(RebirthClient.Candidate candidate) {
        int generation = candidate.generation();
        String key = generation < 0 ? "relative" : generation == 0 ? "stranger" : generation == 1 ? "child" : generation == 2 ? "grandchild"
                : generation == 3 ? "great_grandchild" : "descendant";
        return Component.translatable("gui.mca_vie.rebirth." + key + (candidate.female() ? ".female" : ".male"));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int index = !sent && (button == 0 || button == 1) ? indexAt(mouseX, mouseY) : -1;
        if (index < 0) {
            return false;
        }
        if (button == 1) {
            // arbre généalogique centré sur la personne ; « Terminé » ramène ici
            TreeClient.open(candidates.get(index).id(), this);
            return true;
        }
        if (index == selected) {
            pick(candidates.get(index).id());
        } else {
            select(index);
            if (confirmNormal) {
                confirmNormal = false;
                rebuildWidgets();
            }
        }
        return true;
    }

    private void pick(@Nullable UUID id) {
        if (sent) {
            return;
        }
        sent = true;
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(id != null);
        if (id != null) {
            buf.writeUUID(id);
        }
        ClientPlayNetworking.send(Rebirth.CHOOSE, buf);
        clearWidgets();
        RebirthClient.chosen();
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.respawn();
        }
        if (id == null) {
            client.gui.setScreen(null);
        }
    }
}
