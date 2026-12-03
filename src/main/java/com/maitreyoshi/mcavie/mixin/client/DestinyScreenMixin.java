package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.SurnameText;
import com.maitreyoshi.mcavie.client.MCAVieClient;
import com.maitreyoshi.mcavie.client.SurnameFieldHolder;
import net.conczin.mca.MCA;
import net.conczin.mca.client.gui.DestinyScreen;
import net.conczin.mca.client.gui.VillagerEditorScreen;
import net.conczin.mca.util.compat.ButtonWidget;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.UUID;

@Mixin(DestinyScreen.class)
public abstract class DestinyScreenMixin extends VillagerEditorScreen implements SurnameFieldHolder {
    @Unique
    private static final int ROW_HEIGHT = 22;

    @Shadow(remap = false)
    private ButtonWidget acceptWidget;

    @Unique
    @Nullable
    private EditBox mcavie$surnameField;

    @Unique
    @Nullable
    private String mcavie$typedSurname;

    @Unique
    @Nullable
    private String mcavie$typedAge;

    private DestinyScreenMixin(UUID villagerUUID, UUID playerUUID) {
        super(villagerUUID, playerUUID);
    }

    @Inject(method = "setPage", at = @At("HEAD"), remap = false)
    private void mcavie$commitOnLeave(String newPage, CallbackInfo ci) {
        if ("intro".equals(page) && !"intro".equals(newPage)) {
            mcavie$commitSurname();
        }
    }

    @Override
    public void removed() {
        mcavie$commitSurname();
        super.removed();
    }

    @Unique
    private void mcavie$commitSurname() {
        mcavie$commitAge();
        if (mcavie$typedSurname == null) {
            return;
        }
        String cleaned = SurnameText.sanitize(mcavie$typedSurname);
        if (!cleaned.isEmpty() && !cleaned.equals(MCAVieClient.getOwnSurname())) {
            MCAVieClient.sendSurname(cleaned);
        }
    }

    @Inject(method = "setPage", at = @At("TAIL"), remap = false)
    private void mcavie$addSurnameField(String newPage, CallbackInfo ci) {
        if (!"intro".equals(page)) {
            mcavie$surnameField = null;
            return;
        }

        int x = width / 2 - DATA_WIDTH / 2;
        int nameY = height / 2;

        for (GuiEventListener element : new ArrayList<>(children())) {
            if (element instanceof AbstractWidget widget && widget.getY() > nameY + 10) {
                widget.setY(widget.getY() + ROW_HEIGHT);
            }
        }

        EditBox field = new EditBox(font, x, nameY + ROW_HEIGHT,
                com.maitreyoshi.mcavie.life.client.RebirthClient.generationMode() ? DATA_WIDTH / 2 - 1 : DATA_WIDTH / 3 * 2 - 1, 18, Component.translatable("gui.mca_vie.surname"));
        field.setMaxLength(SurnameText.MAX_LENGTH);
        field.setHint(Component.translatable("gui.mca_vie.surname"));
        field.setValue(mcavie$typedSurname != null ? mcavie$typedSurname : MCAVieClient.getOwnSurname());
        mcavie$surnameField = field;
        field.setResponder(surname -> {
            mcavie$typedSurname = surname;
            mcavie$refreshName();
        });
        addRenderableWidget(field);

        addRenderableWidget(new ButtonWidget(x + DATA_WIDTH / 3 * 2 + 1, nameY + ROW_HEIGHT - 1, DATA_WIDTH / 3 - 2, 20,
                Component.translatable("gui.button.random"), b -> MCAVieClient.requestRandomSurname()));

        // âge du personnage (mode génération seulement) : la date de naissance en découle ; jeune, il a l'apparence d'un enfant
        EditBox age = new EditBox(font, x + DATA_WIDTH / 2 + 1, nameY + ROW_HEIGHT, DATA_WIDTH / 3 * 2 - DATA_WIDTH / 2 - 2, 18, Component.translatable("gui.mca_vie.player_age"));
        age.setMaxLength(3);
        age.setHint(Component.translatable("gui.mca_vie.player_age"));
        age.setValue(mcavie$typedAge != null ? mcavie$typedAge : "");
        age.setResponder(text -> {
            String digits = text.replaceAll("[^0-9]", "");
            mcavie$typedAge = digits;
            if (!digits.equals(text)) {
                age.setValue(digits);
            }
        });
        if (com.maitreyoshi.mcavie.life.client.RebirthClient.generationMode()) {
            addRenderableWidget(age);
        }

        EditBox nameField = ((VillagerEditorScreenAccessor) this).mcavie$getNameField();
        String surname = field.getValue();
        if (nameField != null && !surname.isBlank()) {
            String first = SurnameText.firstName(nameField.getValue(), surname);
            if (!first.isBlank() && !first.equals(nameField.getValue())) {
                nameField.setValue(first);
            }
        }
    }

    @Unique
    private void mcavie$commitAge() {
        if (mcavie$typedAge == null || mcavie$typedAge.isBlank() || !com.maitreyoshi.mcavie.life.client.RebirthClient.generationMode()) {
            return;
        }
        try {
            int years = Integer.parseInt(mcavie$typedAge.trim());
            if (years >= 0 && years <= com.maitreyoshi.mcavie.life.PlayerAges.MAX_AGE) {
                MCAVieClient.sendAge(years);
            }
        } catch (NumberFormatException ignored) {
            // champ vide ou trop long
        }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void mcavie$updateAcceptButton(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if ("intro".equals(page) && acceptWidget != null && mcavie$surnameField != null) {
            EditBox nameField = ((VillagerEditorScreenAccessor) this).mcavie$getNameField();
            boolean nameOk = nameField != null && !MCA.isBlankString(nameField.getValue());
            boolean surnameOk = !MCA.isBlankString(mcavie$surnameField.getValue());
            acceptWidget.active = nameOk && surnameOk;
        }
    }

    @Unique
    private void mcavie$refreshName() {
        EditBox nameField = ((VillagerEditorScreenAccessor) this).mcavie$getNameField();
        if (nameField != null) {
            updateName(nameField.getValue());
        }
    }

    @Override
    @Nullable
    public String mcavie$getSurname() {
        return mcavie$surnameField == null ? null : mcavie$surnameField.getValue();
    }

    @Override
    public void mcavie$setSurname(String surname) {
        if (mcavie$surnameField != null) {
            mcavie$surnameField.setValue(surname);
        }
    }
}
