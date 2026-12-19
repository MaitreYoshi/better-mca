package com.maitreyoshi.mcavie.phone;

import com.maitreyoshi.mcavie.compat.Nbt;
import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.calendar.WorldCalendar.CalendarDate;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class PhotoItem extends Item {
    private static final String PHOTO_KEY = "better_mca_photo";

    public PhotoItem(Properties settings) {
        super(settings);
    }

    public static ItemStack create(UUID photo, String author, long date) {
        ItemStack stack = new ItemStack(PhoneServer.PHOTO);
        CompoundTag nbt = new CompoundTag();
        Nbt.putUUID(nbt, "id", photo);
        nbt.putString("author", author);
        nbt.putLong("date", date);
        Nbt.update(stack, tag -> tag.put(PHOTO_KEY, nbt));
        return stack;
    }

    @Nullable
    public static UUID photoOf(ItemStack stack) {
        CompoundTag nbt = stack.getItem() instanceof PhotoItem ? Nbt.element(stack, PHOTO_KEY) : null;
        return nbt != null && Nbt.hasUUID(nbt, "id") ? Nbt.getUUID(nbt, "id") : null;
    }

    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        UUID photo = photoOf(stack);
        if (photo == null) {
            return net.minecraft.world.InteractionResultHolder.pass(stack);
        }
        if (user instanceof ServerPlayer player) {
            PhoneServer.viewPrint(player, photo);
        }
        return net.minecraft.world.InteractionResultHolder.success(stack);
    }

    public interface Placer {
        void open(BlockPos clicked, Direction side, InteractionHand hand, UUID photo, Direction top);
    }

    @Nullable
    public static Placer placer;

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Direction side = context.getClickedFace();
        ItemStack stack = context.getItemInHand();
        UUID photo = photoOf(stack);
        Player player = context.getPlayer();
        if (photo == null || player == null) {
            return InteractionResult.PASS;
        }
        if (!player.mayUseItemAt(context.getClickedPos().relative(side), side, stack)) {
            return InteractionResult.FAIL;
        }
        if (context.getLevel().isClientSide()) {
            if (placer != null) {
                placer.open(context.getClickedPos(), side, context.getHand(), photo, PhotoFrameEntity.topFor(side, player.getDirection()));
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.CONSUME;
    }

    public static void place(ServerPlayer player, BlockPos clicked, Direction side, InteractionHand hand, int width, int height) {
        ItemStack stack = player.getItemInHand(hand);
        UUID photo = photoOf(stack);
        BlockPos pos = clicked.relative(side);
        Level world = player.level();
        if (photo == null || player.distanceToSqr(Vec3.atCenterOf(pos)) > 64 || !player.mayUseItemAt(pos, side, stack)
                || !world.mayInteract(player, clicked)) {
            return;
        }
        CompoundTag nbt = Nbt.element(stack, PHOTO_KEY);
        Direction top = PhotoFrameEntity.topFor(side, player.getDirection());
        PhotoFrameEntity frame = new PhotoFrameEntity(world, pos, side, top, width, height, photo, com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "author", ""), com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "date", 0L));
        if (!frame.survives()) {
            player.displayClientMessage(Component.translatable("msg.better_mca.photo.no_support"), true);
            return;
        }
        frame.playPlacementSound();
        world.addFreshEntity(frame);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext world, List<Component> tooltip, TooltipFlag context) {
        CompoundTag nbt = Nbt.element(stack, PHOTO_KEY);
        if (nbt == null) {
            return;
        }
        if (!com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "author", "").isEmpty()) {
            tooltip.add(Component.translatable("item.better_mca.photo.author", com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "author", "")).withStyle(ChatFormatting.GRAY));
        }
        CalendarDate date = WorldCalendar.flowingFromTicks(com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "date", 0L));
        tooltip.add(Component.translatable("item.better_mca.photo.date", date.day() + "/" + date.month() + "/" + date.year()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.better_mca.photo.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
