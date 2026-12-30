package com.maitreyoshi.mcavie.economy;

import com.maitreyoshi.mcavie.compat.Registration;
import com.maitreyoshi.mcavie.village.VillageConfig;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOffers;
import net.minecraft.village.VillagerProfession;
import dev.architectury.registry.level.entity.trade.TradeRegistry;

import java.util.ArrayList;
import java.util.List;

public final class Coins {
    public static final long BRONZE_VALUE = 1;
    public static final long SILVER_VALUE = 10;
    public static final long GOLD_VALUE = 100;

    public static final ThreadLocal<Boolean> READING_PACKET = ThreadLocal.withInitial(() -> false);

    public static Item BRONZE;
    public static Item SILVER;
    public static Item GOLD;
    public static Item PURSE;

    private Coins() {
    }

    public static void register() {
        Registration.register(RegistryKeys.ITEM, "bronze_coin", () -> new CoinItem(new Item.Settings(), BRONZE_VALUE), item -> BRONZE = item);
        Registration.register(RegistryKeys.ITEM, "silver_coin", () -> new CoinItem(new Item.Settings(), SILVER_VALUE), item -> SILVER = item);
        Registration.register(RegistryKeys.ITEM, "gold_coin", () -> new CoinItem(new Item.Settings(), GOLD_VALUE), item -> GOLD = item);
        Registration.register(RegistryKeys.ITEM, "purse", () -> new PurseItem(new Item.Settings().maxCount(1)), item -> PURSE = item);
        TradeOffers.Factory emerald = (entity, random) -> new TradeOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(SILVER, 1), 16, 1, 0.05F);
        for (VillagerProfession profession : new VillagerProfession[]{VillagerProfession.ARMORER, VillagerProfession.TOOLSMITH,
                VillagerProfession.WEAPONSMITH, VillagerProfession.CLERIC}) {
            TradeRegistry.registerVillagerTrade(profession, 1, emerald);
            TradeRegistry.registerVillagerTrade(profession, 2, emerald);
        }
    }

    public static boolean enabled() {
        return !"emeralds".equalsIgnoreCase(VillageConfig.get().currency);
    }

    public static boolean isCoin(ItemStack stack) {
        return stack.getItem() instanceof CoinItem && !stack.hasNbt();
    }

    public static long unitValue(Item item) {
        return item instanceof CoinItem coin ? coin.value() : 0;
    }

    public static long value(ItemStack stack) {
        return isCoin(stack) ? unitValue(stack.getItem()) * stack.getCount() : 0;
    }

    public static Item smaller(Item coin) {
        return coin == GOLD ? SILVER : coin == SILVER ? BRONZE : null;
    }

    public static Item bigger(Item coin) {
        return coin == BRONZE ? SILVER : coin == SILVER ? GOLD : null;
    }

    public static long total(Inventory inventory) {
        long total = 0;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            total += stack.getItem() instanceof PurseItem ? PurseItem.money(stack) : value(stack);
        }
        return total;
    }

    public static ItemStack findPurse(Inventory inventory) {
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.getItem() instanceof PurseItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static void deposit(PlayerInventory inventory, long amount) {
        if (amount <= 0) {
            return;
        }
        ItemStack purse = findPurse(inventory);
        if (!purse.isEmpty()) {
            PurseItem.add(purse, amount);
            inventory.markDirty();
            return;
        }
        stacks(amount).forEach(inventory::offerOrDrop);
    }

    public static long balance(PlayerEntity player) {
        return enabled() ? total(player.getInventory()) : player.getInventory().count(Items.EMERALD) * SILVER_VALUE;
    }

    public static List<ItemStack> stacks(long amount) {
        List<ItemStack> result = new ArrayList<>();
        addStacks(result, GOLD, amount / GOLD_VALUE);
        addStacks(result, SILVER, amount % GOLD_VALUE / SILVER_VALUE);
        addStacks(result, BRONZE, amount % SILVER_VALUE);
        return result;
    }

    private static void addStacks(List<ItemStack> result, Item item, long count) {
        while (count > 0) {
            int n = (int) Math.min(item.getMaxCount(), count);
            result.add(new ItemStack(item, n));
            count -= n;
        }
    }

    public static void give(PlayerEntity player, long amount) {
        if (amount <= 0) {
            return;
        }
        if (!enabled()) {
            List<ItemStack> emeralds = new ArrayList<>();
            addStacks(emeralds, Items.EMERALD, amount / SILVER_VALUE);
            emeralds.forEach(player.getInventory()::offerOrDrop);
            return;
        }
        deposit(player.getInventory(), amount);
    }

    public static boolean take(PlayerEntity player, long amount) {
        if (amount <= 0) {
            return true;
        }
        PlayerInventory inventory = player.getInventory();
        if (!enabled()) {
            int emeralds = (int) ((amount + SILVER_VALUE - 1) / SILVER_VALUE);
            if (inventory.count(Items.EMERALD) < emeralds) {
                return false;
            }
            for (int slot = 0; slot < inventory.size() && emeralds > 0; slot++) {
                ItemStack stack = inventory.getStack(slot);
                if (stack.isOf(Items.EMERALD) && !stack.hasNbt()) {
                    int n = Math.min(emeralds, stack.getCount());
                    stack.decrement(n);
                    emeralds -= n;
                }
            }
            inventory.markDirty();
            return true;
        }
        long total = total(inventory);
        if (total < amount) {
            return false;
        }
        long rest = total - amount;
        long direct = takeExact(inventory, amount);
        if (direct == 0) {
            inventory.markDirty();
            return true;
        }
        removeAll(inventory);
        deposit(inventory, rest);
        inventory.markDirty();
        return true;
    }

    private static long takeExact(PlayerInventory inventory, long amount) {
        for (Item coin : new Item[]{GOLD, SILVER, BRONZE}) {
            long unit = unitValue(coin);
            long wanted = amount / unit;
            long available = inventory.count(coin);
            if (wanted > available) {
                continue;
            }
            long remaining = amount - wanted * unit;
            if (remaining != 0 && !canPayExact(inventory, coin, remaining)) {
                continue;
            }
            removeCoins(inventory, coin, wanted);
            amount = remaining;
            if (amount == 0) {
                return 0;
            }
        }
        return amount;
    }

    private static boolean canPayExact(PlayerInventory inventory, Item above, long amount) {
        Item coin = smaller(above);
        while (coin != null && amount > 0) {
            long unit = unitValue(coin);
            amount -= Math.min(amount / unit, inventory.count(coin)) * unit;
            coin = smaller(coin);
        }
        return amount == 0;
    }

    private static void removeCoins(PlayerInventory inventory, Item coin, long count) {
        for (int slot = 0; slot < inventory.size() && count > 0; slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.isOf(coin) && !stack.hasNbt()) {
                int n = (int) Math.min(count, stack.getCount());
                stack.decrement(n);
                count -= n;
            }
        }
    }

    private static void removeAll(PlayerInventory inventory) {
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (isCoin(stack)) {
                inventory.setStack(slot, ItemStack.EMPTY);
            } else if (stack.getItem() instanceof PurseItem) {
                PurseItem.setMoney(stack, 0);
            }
        }
    }

    public static boolean prepare(PlayerEntity player, Item coin, int needed) {
        if (!enabled() || !(coin instanceof CoinItem) || needed <= 0) {
            return false;
        }
        PlayerInventory inventory = player.getInventory();
        int have = inventory.count(coin);
        if (have >= needed) {
            return false;
        }
        long unit = unitValue(coin);
        long total = total(inventory);
        long goal = unit * needed;
        if (total < goal) {
            return false;
        }
        removeAll(inventory);
        List<ItemStack> change = new ArrayList<>();
        addStacks(change, coin, needed);
        change.forEach(inventory::offerOrDrop);
        deposit(inventory, total - goal);
        inventory.markDirty();
        return true;
    }

    public static void insert(Inventory inventory, long amount, List<ItemStack> overflow) {
        List<ItemStack> pending = enabled() ? stacks(amount) : emeraldStacks(amount);
        for (ItemStack stack : pending) {
            for (int slot = 0; slot < inventory.size() && !stack.isEmpty(); slot++) {
                ItemStack existing = inventory.getStack(slot);
                if (existing.isEmpty()) {
                    inventory.setStack(slot, stack.copy());
                    stack.setCount(0);
                } else if (ItemStack.canCombine(existing, stack) && existing.getCount() < existing.getMaxCount()) {
                    int n = Math.min(existing.getMaxCount() - existing.getCount(), stack.getCount());
                    existing.increment(n);
                    stack.decrement(n);
                }
            }
            if (!stack.isEmpty()) {
                overflow.add(stack);
            }
        }
        inventory.markDirty();
    }

    public static void replaceEmeralds(Inventory inventory) {
        if (SILVER == null || !enabled()) {
            return;
        }
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.isOf(Items.EMERALD) && !stack.hasNbt()) {
                inventory.setStack(slot, lootCoins(stack.getCount()));
            }
        }
    }

    private static ItemStack lootCoins(int emeralds) {
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        float roll = random.nextFloat();
        if (roll < 0.05F) {
            return new ItemStack(GOLD, Math.max(1, emeralds / 3));
        }
        if (roll < 0.30F) {
            return new ItemStack(SILVER, emeralds);
        }
        return new ItemStack(BRONZE, Math.min(64, emeralds * random.nextInt(3, 8)));
    }

    private static List<ItemStack> emeraldStacks(long amount) {
        List<ItemStack> result = new ArrayList<>();
        addStacks(result, Items.EMERALD, amount / SILVER_VALUE);
        return result;
    }

    public static MutableText format(long amount) {
        long gold = amount / GOLD_VALUE;
        long silver = amount % GOLD_VALUE / SILVER_VALUE;
        long bronze = amount % SILVER_VALUE;
        MutableText text = Text.empty();
        boolean first = true;
        if (gold > 0) {
            text.append(Text.translatable("money.better_mca.gold", gold));
            first = false;
        }
        if (silver > 0) {
            text.append(first ? Text.empty() : Text.literal(" ")).append(Text.translatable("money.better_mca.silver", silver));
            first = false;
        }
        if (bronze > 0 || first) {
            text.append(first ? Text.empty() : Text.literal(" ")).append(Text.translatable("money.better_mca.bronze", bronze));
        }
        return text;
    }
}
