package com.maitreyoshi.mcavie.life.client;

import com.maitreyoshi.mcavie.aging.AgeHolder;
import com.maitreyoshi.mcavie.client.MCAVieClient;
import com.maitreyoshi.mcavie.life.PlayerAges;
import net.conczin.mca.client.model.CommonVillagerModel;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

/** Mode génération : le joueur sans âge choisit le sien (sa date de naissance en découle), avec un aperçu de son corps à cet âge. */
public class AgeScreen extends Screen {
    private static final int START_AGE = PlayerAges.DEFAULT_AGE;

    private TextFieldWidget field;
    private AgeSlider slider;
    private ButtonWidget confirm;
    @Nullable
    private VillagerEntityMCA preview;
    private boolean previewTried;
    private boolean syncing;
    private int shownYears = -1;

    public AgeScreen() {
        super(Text.translatable("gui.mca_vie.ask_age.title"));
    }

    @Override
    protected void init() {
        int bottom = height - 30;
        String text = field != null ? field.getText() : String.valueOf(START_AGE);
        slider = addDrawableChild(new AgeSlider(width / 2 - 100, bottom - 26, 200, 20));
        field = new TextFieldWidget(textRenderer, width / 2 - 100, bottom, 60, 20, Text.translatable("gui.mca_vie.player_age"));
        field.setMaxLength(3);
        field.setPlaceholder(Text.translatable("gui.mca_vie.player_age"));
        field.setTextPredicate(t -> t.chars().allMatch(Character::isDigit));
        field.setText(text);
        field.setChangedListener(t -> update());
        addDrawableChild(field);
        setInitialFocus(field);
        confirm = addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), b -> send())
                .dimensions(width / 2 - 34, bottom, 134, 20).build());
        update();
    }

    private int value() {
        try {
            int years = Integer.parseInt(field.getText().trim());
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
        if (!previewTried && client != null && client.player != null && client.world != null) {
            previewTried = true;
            try {
                if (CommonVillagerModel.getVillager(client.player) instanceof VillagerEntityMCA look) {
                    @SuppressWarnings("unchecked")
                    VillagerEntityMCA copy = ((EntityType<VillagerEntityMCA>) look.getType()).create(client.world);
                    if (copy != null) {
                        NbtCompound nbt = new NbtCompound();
                        look.writeCustomDataToNbt(nbt);
                        nbt.remove("Inventory");
                        copy.readCustomDataFromNbt(nbt);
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
            body.setBreedingAge(PlayerAges.breedingAgeFor(years));
            ((AgeHolder) body).mcavie$setAgeYears(years);
            body.calculateDimensions();
        } catch (RuntimeException ignored) {
            // aperçu figé à l'âge précédent
        }
    }

    private void send() {
        int years = value();
        if (years >= 0) {
            MCAVieClient.sendAge(years);
            close();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335) && value() >= 0) {
            send();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 14, 0xF0E0C0);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("gui.mca_vie.ask_age.hint"), width / 2, 28, 0xA0A0A0);
        LivingEntity body = preview();
        if (body == null && client != null) {
            body = client.player;
        }
        if (body != null) {
            int feet = height - 66;
            int size = MathHelper.clamp((feet - 46) / 2, 20, 60);
            try {
                InventoryScreen.drawEntity(context, width / 2, feet, size, width / 2f - mouseX, feet - size * 1.6f - mouseY, body);
            } catch (RuntimeException ignored) {
                // rendu MCA impossible : pas d'aperçu
            }
        }
        super.render(context, mouseX, mouseY, delta);
    }

    private class AgeSlider extends SliderWidget {
        AgeSlider(int x, int y, int w, int h) {
            super(x, y, w, h, Text.empty(), START_AGE / (double) PlayerAges.MAX_AGE);
            updateMessage();
        }

        int years() {
            return (int) Math.round(value * PlayerAges.MAX_AGE);
        }

        void setYears(int years) {
            value = MathHelper.clamp(years / (double) PlayerAges.MAX_AGE, 0, 1);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.translatable("gui.mca_vie.rebirth.age", years()));
        }

        @Override
        protected void applyValue() {
            if (syncing || field == null) {
                return;
            }
            syncing = true;
            field.setText(String.valueOf(years()));
            syncing = false;
            update();
        }
    }
}
