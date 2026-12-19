package com.maitreyoshi.mcavie.mixin.client;

import com.maitreyoshi.mcavie.SurnameText;
import com.maitreyoshi.mcavie.client.SurnameFieldHolder;
import com.maitreyoshi.mcavie.life.EditorAge;
import com.maitreyoshi.mcavie.life.LifeCycle;
import net.conczin.mca.client.gui.VillagerEditorScreen;
import net.conczin.mca.client.gui.widget.GeneSliderWidget;
import com.maitreyoshi.mcavie.client.CalendarAgeSlider;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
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
    protected net.minecraft.nbt.NbtCompound villagerData;

    @Shadow
    @Final
    protected net.conczin.mca.entity.VillagerEntityMCA villager;

    @Shadow
    @Final
    protected net.conczin.mca.entity.VillagerEntityMCA villagerVisualization;

    @Unique
    @Nullable
    private TextFieldWidget mcavie$editorSurnameField;

    @Unique
    private String mcavie$initialSurname = "";

    protected VillagerEditorScreenMixin(Text title) {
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
        TextFieldWidget nameField = ((VillagerEditorScreenAccessor) this).mcavie$getNameField();
        if (nameField == null) {
            return;
        }

        boolean self = villagerUUID.equals(playerUUID);
        boolean ageRow = self && com.maitreyoshi.mcavie.life.client.RebirthClient.generationMode()
                && villagerData != null && villagerData.contains(EditorAge.YEARS);
        int x = nameField.getX();
        int nameY = nameField.getY();
        for (Element element : new ArrayList<>(children())) {
            if (element instanceof ClickableWidget widget && widget.getX() >= x && widget.getY() > nameY + 10) {
                widget.setY(widget.getY() + ROW_HEIGHT * (ageRow ? 2 : 1));
            }
        }

        String full = nameField.getText().trim();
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

        TextFieldWidget field = new TextFieldWidget(textRenderer, x, nameY + ROW_HEIGHT, FIELD_WIDTH, 18, Text.translatable("gui.better_mca.surname"));
        field.setMaxLength(SurnameText.MAX_LENGTH);
        field.setPlaceholder(Text.translatable("gui.better_mca.surname"));
        field.setText(surname);
        mcavie$editorSurnameField = field;
        field.setChangedListener(s -> {
            TextFieldWidget name = ((VillagerEditorScreenAccessor) this).mcavie$getNameField();
            if (name != null) {
                ((VillagerEditorScreen) (Object) this).updateName(name.getText());
            }
        });
        addDrawableChild(field);

        for (Element element : new ArrayList<>(children())) {
            if (element instanceof net.minecraft.client.gui.widget.ButtonWidget random && random.getX() > x && Math.abs(random.getY() - nameY) <= 4) {
                addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(random.getMessage(),
                                b -> com.maitreyoshi.mcavie.client.MCAVieClient.requestRandomSurname(villagerUUID))
                        .dimensions(random.getX(), nameY + ROW_HEIGHT, random.getWidth(), random.getHeight()).build());
                break;
            }
        }

        if (ageRow) {
            int min = villagerData.getInt(EditorAge.MIN_YEARS);
            int years = villagerData.contains(EditorAge.SET_YEARS) ? villagerData.getInt(EditorAge.SET_YEARS) : villagerData.getInt(EditorAge.YEARS);
            addDrawableChild(new CalendarAgeSlider(x, nameY + ROW_HEIGHT * 2, nameField.getWidth(), 20, min, years,
                    chosen -> villagerData.putInt(EditorAge.SET_YEARS, Math.min(com.maitreyoshi.mcavie.life.PlayerAges.MAX_AGE, chosen))));
        }

        if (!first.isBlank() && !first.equals(full)) {
            nameField.setText(first);
        }
    }

    @Inject(method = "setPage", at = @At("TAIL"))
    private void mcavie$calendarAgeSlider(String newPage, CallbackInfo ci) {
        if ((Object) getClass() != VillagerEditorScreen.class || !"general".equals(page) || villagerUUID.equals(playerUUID)
                || villagerData == null || !villagerData.contains(EditorAge.YEARS)) {
            return;
        }
        for (Element element : new ArrayList<>(children())) {
            if (element instanceof GeneSliderWidget old && old.getMessage().getContent() instanceof net.minecraft.text.TranslatableTextContent key
                    && "gui.villager_editor.age".equals(key.getKey())) {
                int min = villagerData.getInt(EditorAge.MIN_YEARS);
                int years = villagerData.contains(EditorAge.SET_YEARS) ? villagerData.getInt(EditorAge.SET_YEARS) : villagerData.getInt(EditorAge.YEARS);
                remove(old);
                mcavie$previewYears(Math.max(min, Math.min(EditorAge.MAX_YEARS, years)));
                addDrawableChild(new CalendarAgeSlider(old.getX(), old.getY(), old.getWidth(), old.getHeight(), min, years, chosen -> {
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
                String cleaned = SurnameText.sanitize(mcavie$editorSurnameField.getText());
                if (!cleaned.isEmpty() && !cleaned.equals(mcavie$initialSurname)) {
                    com.maitreyoshi.mcavie.client.MCAVieClient.sendSurname(cleaned);
                    mcavie$initialSurname = cleaned;
                }
            }
            if (villagerData != null && villagerData.contains(EditorAge.SET_YEARS) && com.maitreyoshi.mcavie.life.client.RebirthClient.generationMode()) {
                com.maitreyoshi.mcavie.client.MCAVieClient.sendAge(villagerData.getInt(EditorAge.SET_YEARS));
                villagerData.remove(EditorAge.SET_YEARS);
            }
            return;
        }
        if (villagerData != null && villagerData.contains(EditorAge.SET_YEARS) && !villagerUUID.equals(playerUUID)) {
            net.minecraft.network.PacketByteBuf buf = new net.minecraft.network.PacketByteBuf(io.netty.buffer.Unpooled.buffer());
            buf.writeUuid(villagerUUID);
            buf.writeVarInt(villagerData.getInt(EditorAge.SET_YEARS));
            com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking.send(EditorAge.SET, buf);
        }
    }

    @Unique
    private void mcavie$previewYears(int years) {
        for (net.conczin.mca.entity.VillagerEntityMCA preview : new net.conczin.mca.entity.VillagerEntityMCA[]{villager, villagerVisualization}) {
            preview.setBreedingAge(LifeCycle.targetBreedingAge(years));
            ((com.maitreyoshi.mcavie.aging.AgeHolder) preview).mcavie$setAgeYears(years);
            villagerData.putInt(com.maitreyoshi.mcavie.life.PlayerAges.YEARS_KEY, years);
            preview.calculateDimensions();
        }
    }

    @Override
    @Nullable
    public String mcavie$getSurname() {
        return mcavie$editorSurnameField == null ? null : mcavie$editorSurnameField.getText();
    }

    @Override
    public void mcavie$setSurname(String surname) {
        if (mcavie$editorSurnameField != null) {
            mcavie$editorSurnameField.setText(surname);
        }
    }
}
