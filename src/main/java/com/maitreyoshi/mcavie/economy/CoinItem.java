package com.maitreyoshi.mcavie.economy;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class CoinItem extends Item {
    private final long value;

    public CoinItem(Settings settings, long value) {
        super(settings);
        this.value = value;
    }

    public long value() {
        return value;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        Item target = player.isSneaking() ? Coins.smaller(this) : Coins.bigger(this);
        int cost = player.isSneaking() ? 1 : 10;
        if (target == null || stack.getCount() < cost || stack.hasNbt()) {
            return TypedActionResult.pass(stack);
        }
        if (!world.isClient) {
            stack.decrement(cost);
            player.getInventory().offerOrDrop(new ItemStack(target, player.isSneaking() ? 10 : 1));
            world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.4F, 1.6F);
        }
        return TypedActionResult.success(stack, world.isClient);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        if (Coins.smaller(this) != null) {
            tooltip.add(Text.translatable(Coins.smaller(this) == Coins.SILVER ? "item.better_mca.coin.worth_silver" : "item.better_mca.coin.worth_bronze")
                    .formatted(Formatting.GOLD));
        }
    }
}
