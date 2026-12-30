package com.maitreyoshi.mcavie.economy;

import com.maitreyoshi.mcavie.compat.Registration;
import com.maitreyoshi.mcavie.village.VillageConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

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
        Registration.register(Registries.ITEM, "bronze_coin", () -> new CoinItem(Registration.item("bronze_coin"), BRONZE_VALUE), item -> BRONZE = item);
        Registration.register(Registries.ITEM, "silver_coin", () -> new CoinItem(Registration.item("silver_coin"), SILVER_VALUE), item -> SILVER = item);
        Registration.register(Registries.ITEM, "gold_coin", () -> new CoinItem(Registration.item("gold_coin"), GOLD_VALUE), item -> GOLD = item);
        Registration.register(Registries.ITEM, "purse", () -> new PurseItem(Registration.item("purse").stacksTo(1)), item -> PURSE = item);
    }

    public static void addTrades(Villager villager, net.minecraft.util.RandomSource random) {
        var data = villager.getVillagerData();
        if (data.level() < 1 || data.level() > 2 || SILVER == null) {
            return;
        }
        var profession = data.profession();
        if ((profession.is(VillagerProfession.ARMORER) || profession.is(VillagerProfession.TOOLSMITH)
                || profession.is(VillagerProfession.WEAPONSMITH) || profession.is(VillagerProfession.CLERIC)) && random.nextFloat() < 0.3F) {
            villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 1), new ItemStack(SILVER, 1), 16, 1, 0.05F));
        }
    }

    public static boolean enabled() {
        return !"emeralds".equalsIgnoreCase(VillageConfig.get().currency);
    }

    private static boolean plain(ItemStack stack) {
        return !stack.has(DataComponents.CUSTOM_DATA);
    }

    public static boolean isCoin(ItemStack stack) {
        return stack.getItem() instanceof CoinItem && plain(stack);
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

    public static long total(Container inventory) {
        long total = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            total += stack.getItem() instanceof PurseItem ? PurseItem.money(stack) : value(stack);
        }
        return total;
    }

    public static ItemStack findPurse(Container inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof PurseItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static void deposit(Inventory inventory, long amount) {
        if (amount <= 0) {
            return;
        }
        ItemStack purse = findPurse(inventory);
        if (!purse.isEmpty()) {
            PurseItem.add(purse, amount);
            inventory.setChanged();
            return;
        }
        stacks(amount).forEach(inventory::placeItemBackInInventory);
    }

    public static long balance(Player player) {
        return enabled() ? total(player.getInventory()) : player.getInventory().countItem(Items.EMERALD) * SILVER_VALUE;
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
            int n = (int) Math.min(item.getDefaultMaxStackSize(), count);
            result.add(new ItemStack(item, n));
            count -= n;
        }
    }

    public static void give(Player player, long amount) {
        if (amount <= 0) {
            return;
        }
        if (!enabled()) {
            List<ItemStack> emeralds = new ArrayList<>();
            addStacks(emeralds, Items.EMERALD, amount / SILVER_VALUE);
            emeralds.forEach(player.getInventory()::placeItemBackInInventory);
            return;
        }
        deposit(player.getInventory(), amount);
    }

    public static boolean take(Player player, long amount) {
        if (amount <= 0) {
            return true;
        }
        Inventory inventory = player.getInventory();
        if (!enabled()) {
            int emeralds = (int) ((amount + SILVER_VALUE - 1) / SILVER_VALUE);
            if (inventory.countItem(Items.EMERALD) < emeralds) {
                return false;
            }
            for (int slot = 0; slot < inventory.getContainerSize() && emeralds > 0; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.is(Items.EMERALD) && plain(stack)) {
                    int n = Math.min(emeralds, stack.getCount());
                    stack.shrink(n);
                    emeralds -= n;
                }
            }
            inventory.setChanged();
            return true;
        }
        long total = total(inventory);
        if (total < amount) {
            return false;
        }
        long rest = total - amount;
        long direct = takeExact(inventory, amount);
        if (direct == 0) {
            inventory.setChanged();
            return true;
        }
        removeAll(inventory);
        deposit(inventory, rest);
        inventory.setChanged();
        return true;
    }

    private static long takeExact(Inventory inventory, long amount) {
        for (Item coin : new Item[]{GOLD, SILVER, BRONZE}) {
            long unit = unitValue(coin);
            long wanted = amount / unit;
            long available = inventory.countItem(coin);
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

    private static boolean canPayExact(Inventory inventory, Item above, long amount) {
        Item coin = smaller(above);
        while (coin != null && amount > 0) {
            long unit = unitValue(coin);
            amount -= Math.min(amount / unit, inventory.countItem(coin)) * unit;
            coin = smaller(coin);
        }
        return amount == 0;
    }

    private static void removeCoins(Inventory inventory, Item coin, long count) {
        for (int slot = 0; slot < inventory.getContainerSize() && count > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(coin) && plain(stack)) {
                int n = (int) Math.min(count, stack.getCount());
                stack.shrink(n);
                count -= n;
            }
        }
    }

    private static void removeAll(Inventory inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (isCoin(stack)) {
                inventory.setItem(slot, ItemStack.EMPTY);
            } else if (stack.getItem() instanceof PurseItem) {
                PurseItem.setMoney(stack, 0);
            }
        }
    }

    public static boolean prepare(Player player, Item coin, int needed) {
        if (!enabled() || !(coin instanceof CoinItem) || needed <= 0) {
            return false;
        }
        Inventory inventory = player.getInventory();
        int have = inventory.countItem(coin);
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
        change.forEach(inventory::placeItemBackInInventory);
        deposit(inventory, total - goal);
        inventory.setChanged();
        return true;
    }

    public static void insert(Container inventory, long amount, List<ItemStack> overflow) {
        List<ItemStack> pending = enabled() ? stacks(amount) : emeraldStacks(amount);
        for (ItemStack stack : pending) {
            for (int slot = 0; slot < inventory.getContainerSize() && !stack.isEmpty(); slot++) {
                ItemStack existing = inventory.getItem(slot);
                if (existing.isEmpty()) {
                    inventory.setItem(slot, stack.copy());
                    stack.setCount(0);
                } else if (ItemStack.isSameItemSameComponents(existing, stack) && existing.getCount() < existing.getMaxStackSize()) {
                    int n = Math.min(existing.getMaxStackSize() - existing.getCount(), stack.getCount());
                    existing.grow(n);
                    stack.shrink(n);
                }
            }
            if (!stack.isEmpty()) {
                overflow.add(stack);
            }
        }
        inventory.setChanged();
    }

    public static void replaceEmeralds(Container inventory) {
        if (SILVER == null || !enabled()) {
            return;
        }
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(Items.EMERALD) && plain(stack)) {
                inventory.setItem(slot, lootCoins(stack.getCount()));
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

    public static MutableComponent format(long amount) {
        long gold = amount / GOLD_VALUE;
        long silver = amount % GOLD_VALUE / SILVER_VALUE;
        long bronze = amount % SILVER_VALUE;
        MutableComponent text = Component.empty();
        boolean first = true;
        if (gold > 0) {
            text.append(Component.translatable("money.better_mca.gold", gold));
            first = false;
        }
        if (silver > 0) {
            text.append(first ? Component.empty() : Component.literal(" ")).append(Component.translatable("money.better_mca.silver", silver));
            first = false;
        }
        if (bronze > 0 || first) {
            text.append(first ? Component.empty() : Component.literal(" ")).append(Component.translatable("money.better_mca.bronze", bronze));
        }
        return text;
    }
}
