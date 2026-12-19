package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.SurnameText;
import com.maitreyoshi.mcavie.client.SurnameFieldHolder;
import com.maitreyoshi.mcavie.life.EditorAge;
import com.maitreyoshi.mcavie.life.LifeCycle;
import net.conczin.mca.client.gui.VillagerEditorScreen;
import net.conczin.mca.client.gui.widget.GeneSliderWidget;
import com.maitreyoshi.mcavie.client.CalendarAgeSlider;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.UUID;

@Mixin(value = VillagerEditorScreen.class, remap = false)
public abstract class VillagerEditorScreenMixin extends Screen implements SurnameFieldHolder {
    @Unique
    private static final int ROW_HEIGHT = 22;
    @Unique
    private static final int FIELD_WIDTH = 175 / 3 * 2;

    @Shadow
    protected String page;

    @Shadow
    @Final
    UUID villagerUUID;

    @Shadow
    @Final
    UUID playerUUID;

    @Shadow
    protected net.minecraft.nbt.CompoundTag villagerData;

    @Shadow
    @Final
    protected net.conczin.mca.entity.VillagerEntityMCA villager;

    @Shadow
    @Final
    protected net.conczin.mca.entity.VillagerEntityMCA villagerVisualization;

    @Unique
    @Nullable
    private EditBox mcavie$editorSurnameField;

    @Unique
    private String mcavie$initialSurname = "";

    protected VillagerEditorScreenMixin(Component title) {
        super(title);
    }

    @ModifyVariable(method = "updateName", at = @At("HEAD"), argsOnly = true)
    private String mcavie$appendSurname(String name) {
        if ((Object) this instanceof SurnameFieldHolder holder) {
            String surname = holder.mcavie$getSurname();
            if (surname != null && !surname.isBlank() && name != null && !name.isBlank()) {
                return SurnameText.withSurname(name, SurnameText.sanitize(surname));
            }
        }
        return name;
    }

    @Inject(method = "setPage", at = @At("TAIL"))
    private void mcavie$addVillagerSurnameField(String newPage, CallbackInfo ci) {
        mcavie$editorSurnameField = null;
        if ((Object) getClass() != VillagerEditorScreen.class || !"general".equals(page)) {
            return;
        }
        EditBox nameField = ((VillagerEditorScreenAccessor) this).mcavie$getNameField();
        if (nameField == null) {
            return;
        }

        boolean self = villagerUUID.equals(playerUUID);
        boolean ageRow = self && com.maitreyoshi.mcavie.life.client.RebirthClient.generationMode()
                && villagerData != null && villagerData.contains(EditorAge.YEARS);
        int x = nameField.getX();
        int nameY = nameField.getY();
        for (GuiEventListener element : new ArrayList<>(children())) {
            if (element instanceof AbstractWidget widget && widget.getX() >= x && widget.getY() > nameY + 10) {
                widget.setY(widget.getY() + ROW_HEIGHT * (ageRow ? 2 : 1));
            }
        }

        String full = nameField.getValue().trim();
        String first;
        String surname;
        if (self) {
            String own = com.maitreyoshi.mcavie.client.MCAVieClient.getOwnSurname();
            surname = own == null ? "" : own;
            first = SurnameText.firstName(full, surname);
        } else {
            int space = full.lastIndexOf(' ');
            first = space > 0 ? full.substring(0, space).trim() : full;
            surname = space > 0 ? full.substring(space + 1).trim() : "";
        }
        mcavie$initialSurname = surname;

        EditBox field = new EditBox(font, x, nameY + ROW_HEIGHT, FIELD_WIDTH, 18, Component.translatable("gui.better_mca.surname"));
        field.setMaxLength(SurnameText.MAX_LENGTH);
        field.setHint(Component.translatable("gui.better_mca.surname"));
        field.setValue(surname);
        mcavie$editorSurnameField = field;
        field.setResponder(s -> {
            EditBox name = ((VillagerEditorScreenAccessor) this).mcavie$getNameField();
            if (name != null) {
                ((VillagerEditorScreen) (Object) this).updateName(name.getValue());
            }
        });
        addRenderableWidget(field);

        for (GuiEventListener element : new ArrayList<>(children())) {
            if (element instanceof net.minecraft.client.gui.components.Button random && random.getX() > x && Math.abs(random.getY() - nameY) <= 4) {
                addRenderableWidget(net.minecraft.client.gui.components.Button.builder(random.getMessage(),
                                b -> com.maitreyoshi.mcavie.client.MCAVieClient.requestRandomSurname(villagerUUID))
                        .bounds(random.getX(), nameY + ROW_HEIGHT, random.getWidth(), random.getHeight()).build());
                break;
            }
        }

        if (ageRow) {
            int min = villagerData.getIntOr(EditorAge.MIN_YEARS, 0);
            int years = villagerData.contains(EditorAge.SET_YEARS) ? villagerData.getIntOr(EditorAge.SET_YEARS, 0) : villagerData.getIntOr(EditorAge.YEARS, 0);
            addRenderableWidget(new CalendarAgeSlider(x, nameY + ROW_HEIGHT * 2, nameField.getWidth(), 20, min, years,
                    chosen -> villagerData.putInt(EditorAge.SET_YEARS, Math.min(com.maitreyoshi.mcavie.life.PlayerAges.MAX_AGE, chosen))));
        }

        if (!first.isBlank() && !first.equals(full)) {
            nameField.setValue(first);
        }
    }

    @Inject(method = "setPage", at = @At("TAIL"))
    private void mcavie$calendarAgeSlider(String newPage, CallbackInfo ci) {
        if ((Object) getClass() != VillagerEditorScreen.class || !"general".equals(page) || villagerUUID.equals(playerUUID)
                || villagerData == null || !villagerData.contains(EditorAge.YEARS)) {
            return;
        }
        for (GuiEventListener element : new ArrayList<>(children())) {
            if (element instanceof GeneSliderWidget old && old.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents key
                    && "gui.villager_editor.age".equals(key.getKey())) {
                int min = villagerData.getIntOr(EditorAge.MIN_YEARS, 0);
                int years = villagerData.contains(EditorAge.SET_YEARS) ? villagerData.getIntOr(EditorAge.SET_YEARS, 0) : villagerData.getIntOr(EditorAge.YEARS, 0);
                removeWidget(old);
                mcavie$previewYears(Math.max(min, Math.min(EditorAge.MAX_YEARS, years)));
                addRenderableWidget(new CalendarAgeSlider(old.getX(), old.getY(), old.getWidth(), old.getHeight(), min, years, chosen -> {
                    villagerData.putInt(EditorAge.SET_YEARS, chosen);
                    mcavie$previewYears(chosen);
                }));
                return;
            }
        }
    }

    @Inject(method = "syncVillagerData", at = @At("TAIL"))
    private void mcavie$sendCalendarAge(CallbackInfo ci) {
        if ((Object) getClass() == VillagerEditorScreen.class && villagerUUID.equals(playerUUID)) {
            if (mcavie$editorSurnameField != null) {
                String cleaned = SurnameText.sanitize(mcavie$editorSurnameField.getValue());
                if (!cleaned.isEmpty() && !cleaned.equals(mcavie$initialSurname)) {
                    com.maitreyoshi.mcavie.client.MCAVieClient.sendSurname(cleaned);
                    mcavie$initialSurname = cleaned;
                }
            }
            if (villagerData != null && villagerData.contains(EditorAge.SET_YEARS) && com.maitreyoshi.mcavie.life.client.RebirthClient.generationMode()) {
                com.maitreyoshi.mcavie.client.MCAVieClient.sendAge(villagerData.getIntOr(EditorAge.SET_YEARS, 0));
                villagerData.remove(EditorAge.SET_YEARS);
            }
            return;
        }
        if (villagerData != null && villagerData.contains(EditorAge.SET_YEARS) && !villagerUUID.equals(playerUUID)) {
            net.minecraft.network.FriendlyByteBuf buf = com.maitreyoshi.mcavie.compat.PacketByteBufs.create();
            buf.writeUUID(villagerUUID);
            buf.writeVarInt(villagerData.getIntOr(EditorAge.SET_YEARS, 0));
            com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking.send(EditorAge.SET, buf);
        }
    }

    @Unique
    private void mcavie$previewYears(int years) {
        for (net.conczin.mca.entity.VillagerEntityMCA preview : new net.conczin.mca.entity.VillagerEntityMCA[]{villager, villagerVisualization}) {
            preview.setAge(LifeCycle.targetBreedingAge(years));
            ((com.maitreyoshi.mcavie.aging.AgeHolder) preview).mcavie$setAgeYears(years);
            villagerData.putInt(com.maitreyoshi.mcavie.life.PlayerAges.YEARS_KEY, years);
            preview.refreshDimensions();
        }
    }

    @Override
    @Nullable
    public String mcavie$getSurname() {
        return mcavie$editorSurnameField == null ? null : mcavie$editorSurnameField.getValue();
    }

    @Override
    public void mcavie$setSurname(String surname) {
        if (mcavie$editorSurnameField != null) {
            mcavie$editorSurnameField.setValue(surname);
        }
    }
}
