package com.maitreyoshi.mcavie.life.client;

import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.life.TombEpitaphs;
import com.maitreyoshi.mcavie.life.TombstoneDetails;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.InteractionEvent;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.EditBoxWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

public class TombEpitaphScreen extends Screen {
    private final BlockPos pos;
    private final String initial;
    private EditBoxWidget box;

    public TombEpitaphScreen(BlockPos pos, String initial) {
        super(Text.translatable("gui.better_mca.epitaph.title"));
        this.pos = pos;
        this.initial = initial;
    }

    public static void register() {
        InteractionEvent.RIGHT_CLICK_BLOCK.register((player, hand, pos, face) -> {
            if (!player.getWorld().isClient || hand != Hand.MAIN_HAND || player.isSneaking() || !player.getMainHandStack().isEmpty()) {
                return EventResult.pass();
            }
            BlockState state = player.getWorld().getBlockState(pos);
            BlockEntity entity = player.getWorld().getBlockEntity(pos);
            if (!TombEpitaphs.editable(state, entity) || !(entity instanceof TombstoneDetails.Holder holder)) {
                return EventResult.pass();
            }
            MinecraftClient.getInstance().setScreen(new TombEpitaphScreen(pos.toImmutable(), holder.mcavie$epitaph()));
            return EventResult.interruptTrue();
        });
    }

    @Override
    protected void init() {
        int w = Math.min(260, width - 40);
        box = new EditBoxWidget(textRenderer, (width - w) / 2, height / 2 - 50, w, 100,
                Text.translatable("gui.better_mca.epitaph.hint"), Text.translatable("gui.better_mca.epitaph.title"));
        box.setMaxLength(TombEpitaphs.MAX_LENGTH);
        box.setText(initial);
        addDrawableChild(box);
        addDrawableChild(ButtonWidget.builder(ScreenTexts.DONE, b -> save()).dimensions(width / 2 - 102, height / 2 + 60, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(ScreenTexts.CANCEL, b -> close()).dimensions(width / 2 + 2, height / 2 + 60, 100, 20).build());
        setInitialFocus(box);
    }

    private void save() {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(pos);
        buf.writeString(TombEpitaphs.clean(box.getText()), TombEpitaphs.MAX_LENGTH * 4);
        ClientPlayNetworking.send(TombEpitaphs.EDIT, buf);
        close();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 70, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
