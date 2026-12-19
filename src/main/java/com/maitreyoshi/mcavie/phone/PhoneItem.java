package com.maitreyoshi.mcavie.phone;

import com.maitreyoshi.mcavie.compat.Nbt;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public class PhoneItem extends Item {
    public static final String NUMBER_KEY = "better_mca_number";

    public PhoneItem(Properties settings) {
        super(settings);
    }

    public static int numberOf(ItemStack stack) {
        if (!(stack.getItem() instanceof PhoneItem)) {
            return -1;
        }
        CompoundTag nbt = Nbt.tag(stack);
        if (nbt == null || !nbt.contains(NUMBER_KEY)) {
            return -1;
        }
        int number = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, NUMBER_KEY, 0);
        return PhoneNetwork.validNumber(number) ? number : -1;
    }

    public static void setNumber(ItemStack stack, int number) {
        com.maitreyoshi.mcavie.compat.Nbt.update(stack, tag -> tag.putInt(NUMBER_KEY, number));
    }

    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (user instanceof ServerPlayer player) {
            PhoneServer.open(player, stack);
        }
        return net.minecraft.world.InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext world, List<Component> tooltip, TooltipFlag context) {
        int number = numberOf(stack);
        if (number >= 0) {
            tooltip.add(Component.translatable("item.better_mca.phone.number", PhoneRegistry.format(number)).withStyle(ChatFormatting.GRAY));
        }
    }
}
