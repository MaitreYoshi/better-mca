package com.maitreyoshi.mcavie.life.client;

import net.minecraft.client.input.KeyEvent;
import com.maitreyoshi.mcavie.aging.AgeHolder;
import com.maitreyoshi.mcavie.client.MCAVieClient;
import com.maitreyoshi.mcavie.life.PlayerAges;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** Mode génération : le joueur sans âge choisit le sien (sa date de naissance en découle), avec un aperçu de son corps à cet âge. */
public class AgeScreen extends Screen {
    private static final int START_AGE = PlayerAges.DEFAULT_AGE;

    private EditBox field;
    private AgeSlider slider;
    private Button confirm;
    @Nullable
    private VillagerEntityMCA preview;
    private boolean previewTried;
    private boolean syncing;
    private int shownYears = -1;

    public AgeScreen() {
        super(Component.translatable("gui.mca_vie.ask_age.title"));
    }

    @Override
    protected void init() {
        int bottom = height - 30;
        String text = field != null ? field.getValue() : String.valueOf(START_AGE);
        slider = addRenderableWidget(new AgeSlider(width / 2 - 100, bottom - 26, 200, 20));
        field = new EditBox(font, width / 2 - 100, bottom, 60, 20, Component.translatable("gui.mca_vie.player_age"));
        field.setMaxLength(3);
        field.setHint(Component.translatable("gui.mca_vie.player_age"));
        field.setValue(text);
        field.setResponder(t -> {
            String digits = t.replaceAll("[^0-9]", "");
            if (!digits.equals(t)) {
                field.setValue(digits);
                return;
            }
            update();
        });
        addRenderableWidget(field);
        setInitialFocus(field);
        confirm = addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> send())
                .bounds(width / 2 - 34, bottom, 134, 20).build());
        update();
    }

    private int value() {
        try {
            int years = Integer.parseInt(field.getValue().trim());
            return years >= 0 && years <= PlayerAges.MAX_AGE ? years : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void update() {
        if (confirm == null) {
            return;
        }
        int years = value();
        confirm.active = years >= 0;
        if (years >= 0 && !syncing) {
            syncing = true;
            slider.setYears(years);
            syncing = false;
        }
        if (years >= 0) {
            showAge(years);
        }
    }

    /** Copie de l'apparence MCA du joueur, pour ne pas toucher à son vrai modèle. */
    @Nullable
    private VillagerEntityMCA preview() {
        if (!previewTried && minecraft != null && minecraft.player != null && minecraft.level != null) {
            previewTried = true;
            try {
                if (net.conczin.mca.MCAClient.getPlayerData(minecraft.player.getUUID()).orElse(null) instanceof VillagerEntityMCA look) {
                    @SuppressWarnings("unchecked")
                    VillagerEntityMCA copy = ((EntityType<VillagerEntityMCA>) look.getType()).create(minecraft.level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
                    if (copy != null) {
                        // sans identifiant, le rendu MCA 8 lève une exception et le corps reste invisible
                        copy.setId(com.maitreyoshi.mcavie.compat.client.GuiEntity.fakeId());
                        net.minecraft.world.level.storage.TagValueOutput output = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                                net.minecraft.util.ProblemReporter.DISCARDING, minecraft.level.registryAccess());
                        look.addAdditionalSaveData(output);
                        CompoundTag nbt = output.buildResult();
                        nbt.remove("Inventory");
                        copy.readAdditionalSaveData(com.maitreyoshi.mcavie.compat.Nbt.input(nbt, minecraft.level.registryAccess()));
                        preview = copy;
                    }
                }
            } catch (RuntimeException ignored) {
                preview = null;
            }
        }
        return preview;
    }

    private void showAge(int years) {
        if (years == shownYears) {
            return;
        }
        VillagerEntityMCA body = preview();
        if (body == null) {
            return;
        }
        shownYears = years;
        try {
            body.setAge(PlayerAges.breedingAgeFor(years));
            ((AgeHolder) body).mcavie$setAgeYears(years);
            body.refreshDimensions();
        } catch (RuntimeException ignored) {
            // aperçu figé à l'âge précédent
        }
    }

    private void send() {
        int years = value();
        if (years >= 0) {
            MCAVieClient.sendAge(years);
            onClose();
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        int scanCode = event.scancode();
        int modifiers = event.modifiers();
        if ((keyCode == 257 || keyCode == 335) && value() >= 0) {
            send();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        context.centeredText(font, title, width / 2, 14, 0xFFF0E0C0);
        context.centeredText(font, Component.translatable("gui.mca_vie.ask_age.hint"), width / 2, 28, 0xFFA0A0A0);
        LivingEntity body = preview();
        if (body == null && minecraft != null) {
            body = minecraft.player;
        }
        if (body != null) {
            int feet = height - 66;
            int size = Mth.clamp((feet - 46) / 2, 20, 60);
            try {
                InventoryScreen.extractEntityInInventoryFollowsMouse(context, width / 2 - size * 2, feet - size * 9 / 4, width / 2 + size * 2, feet + size / 4, size, 0.0625f, mouseX, mouseY, body);
            } catch (RuntimeException ignored) {
                // rendu MCA impossible : pas d'aperçu
            }
        }
        super.extractRenderState(context, mouseX, mouseY, delta);
    }

    private class AgeSlider extends AbstractSliderButton {
        AgeSlider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), START_AGE / (double) PlayerAges.MAX_AGE);
            updateMessage();
        }

        int years() {
            return (int) Math.round(value * PlayerAges.MAX_AGE);
        }

        void setYears(int years) {
            value = Mth.clamp(years / (double) PlayerAges.MAX_AGE, 0, 1);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("gui.mca_vie.rebirth.age", years()));
        }

        @Override
        protected void applyValue() {
            if (syncing || field == null) {
                return;
            }
            syncing = true;
            field.setValue(String.valueOf(years()));
            syncing = false;
            update();
        }
    }
}
