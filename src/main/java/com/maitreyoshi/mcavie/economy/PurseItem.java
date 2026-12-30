package com.maitreyoshi.mcavie.economy;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

public class PurseItem extends Item {
    private static final String KEY = "Money";

    public PurseItem(Properties settings) {
        super(settings);
    }

    public static long money(ItemStack purse) {
        CustomData data = purse.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Math.max(0, data.copyTag().getLongOr(KEY, 0));
    }

    public static void setMoney(ItemStack purse, long amount) {
        CompoundTag tag = purse.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (amount <= 0) {
            tag.remove(KEY);
        } else {
            tag.putLong(KEY, amount);
        }
        if (tag.isEmpty()) {
            purse.remove(DataComponents.CUSTOM_DATA);
        } else {
            purse.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    public static void add(ItemStack purse, long amount) {
        setMoney(purse, money(purse) + amount);
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack purse, Slot slot, ClickAction clickType, Player player) {
        if (clickType != ClickAction.PRIMARY) {
            return false;
        }
        ItemStack coins = slot.getItem();
        if (!Coins.isCoin(coins) || !slot.mayPickup(player)) {
            return false;
        }
        add(purse, Coins.value(coins));
        slot.setByPlayer(ItemStack.EMPTY);
        player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack purse, ItemStack coins, Slot slot, ClickAction clickType, Player player, SlotAccess cursor) {
        if (clickType != ClickAction.PRIMARY || !Coins.isCoin(coins) || !slot.allowModification(player)) {
            return false;
        }
        add(purse, Coins.value(coins));
        cursor.set(ItemStack.EMPTY);
        player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        return true;
    }

    @Override
    public InteractionResult use(Level world, Player player, InteractionHand hand) {
        ItemStack purse = player.getItemInHand(hand);
        if (player instanceof net.minecraft.server.level.ServerPlayer server) {
            PurseScreen.open(server, purse);
            player.playSound(SoundEvents.BUNDLE_DROP_CONTENTS, 0.6F, 1.2F);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> tooltip, TooltipFlag flag) {
        long money = money(stack);
        tooltip.accept(money > 0 ? Component.translatable("item.better_mca.purse.content", Coins.format(money)).withStyle(ChatFormatting.GOLD)
                : Component.translatable("item.better_mca.purse.empty").withStyle(ChatFormatting.GRAY));
    }
}
