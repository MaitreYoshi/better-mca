package com.maitreyoshi.mcavie.economy;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

public class CoinItem extends Item {
    private final long value;

    public CoinItem(Properties settings, long value) {
        super(settings);
        this.value = value;
    }

    public long value() {
        return value;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Item target = player.isShiftKeyDown() ? Coins.smaller(this) : Coins.bigger(this);
        int cost = player.isShiftKeyDown() ? 1 : 10;
        if (target == null || stack.getCount() < cost || !Coins.isCoin(stack)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!world.isClientSide()) {
            stack.shrink(cost);
            player.getInventory().placeItemBackInInventory(new ItemStack(target, player.isShiftKeyDown() ? 10 : 1));
            world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.6F);
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (Coins.smaller(this) != null) {
            tooltip.add(Component.translatable(Coins.smaller(this) == Coins.SILVER ? "item.better_mca.coin.worth_silver" : "item.better_mca.coin.worth_bronze")
                    .withStyle(ChatFormatting.GOLD));
        }
    }
}
