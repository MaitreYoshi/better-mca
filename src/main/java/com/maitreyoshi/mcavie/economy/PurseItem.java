package com.maitreyoshi.mcavie.economy;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.StackReference;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ClickType;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class PurseItem extends Item {
    private static final String KEY = "Money";

    public PurseItem(Settings settings) {
        super(settings);
    }

    public static long money(ItemStack purse) {
        return purse.hasNbt() ? Math.max(0, purse.getNbt().getLong(KEY)) : 0;
    }

    public static void setMoney(ItemStack purse, long amount) {
        if (amount <= 0) {
            if (purse.hasNbt()) {
                purse.getNbt().remove(KEY);
                if (purse.getNbt().isEmpty()) {
                    purse.setNbt(null);
                }
            }
            return;
        }
        purse.getOrCreateNbt().putLong(KEY, amount);
    }

    public static void add(ItemStack purse, long amount) {
        setMoney(purse, money(purse) + amount);
    }

    @Override
    public boolean onStackClicked(ItemStack purse, Slot slot, ClickType clickType, PlayerEntity player) {
        if (clickType != ClickType.LEFT) {
            return false;
        }
        ItemStack coins = slot.getStack();
        if (!Coins.isCoin(coins) || !slot.canTakeItems(player)) {
            return false;
        }
        add(purse, Coins.value(coins));
        slot.setStack(ItemStack.EMPTY);
        player.playSound(SoundEvents.ITEM_BUNDLE_INSERT, 0.8F, 0.8F + player.getWorld().getRandom().nextFloat() * 0.4F);
        return true;
    }

    @Override
    public boolean onClicked(ItemStack purse, ItemStack coins, Slot slot, ClickType clickType, PlayerEntity player, StackReference cursor) {
        if (clickType != ClickType.LEFT || !Coins.isCoin(coins) || !slot.canTakePartial(player)) {
            return false;
        }
        add(purse, Coins.value(coins));
        cursor.set(ItemStack.EMPTY);
        player.playSound(SoundEvents.ITEM_BUNDLE_INSERT, 0.8F, 0.8F + player.getWorld().getRandom().nextFloat() * 0.4F);
        return true;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        ItemStack purse = player.getStackInHand(hand);
        if (player instanceof net.minecraft.server.network.ServerPlayerEntity server) {
            PurseScreen.open(server, purse);
            player.playSound(SoundEvents.ITEM_BUNDLE_DROP_CONTENTS, 0.6F, 1.2F);
        }
        return TypedActionResult.success(purse, world.isClient);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        long money = money(stack);
        tooltip.add(money > 0 ? Text.translatable("item.better_mca.purse.content", Coins.format(money)).formatted(Formatting.GOLD)
                : Text.translatable("item.better_mca.purse.empty").formatted(Formatting.GRAY));
    }
}
