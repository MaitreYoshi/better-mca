package com.maitreyoshi.mcavie.economy;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public final class PurseScreen {
    private PurseScreen() {
    }

    public static void open(ServerPlayer player, ItemStack purse) {
        long money = PurseItem.money(purse);
        SimpleContainer inventory = new SimpleContainer(9);
        List<ItemStack> stacks = Coins.stacks(money);
        long shown = 0;
        for (int i = 0; i < stacks.size() && i < 9; i++) {
            inventory.setItem(i, stacks.get(i));
            shown += Coins.value(stacks.get(i));
        }
        PurseItem.setMoney(purse, money - shown);
        player.getInventory().setChanged();
        player.openMenu(new SimpleMenuProvider((id, playerInventory, p) ->
                new ChestMenu(MenuType.GENERIC_9x1, id, playerInventory, inventory, 1) {
                    @Override
                    public void removed(Player closing) {
                        super.removed(closing);
                        long back = 0;
                        for (int i = 0; i < inventory.getContainerSize(); i++) {
                            ItemStack stack = inventory.removeItemNoUpdate(i);
                            if (Coins.isCoin(stack)) {
                                back += Coins.value(stack);
                            } else if (!stack.isEmpty()) {
                                closing.getInventory().placeItemBackInInventory(stack);
                            }
                        }
                        Coins.deposit(closing.getInventory(), back);
                    }
                }, purse.getHoverName()));
    }
}
