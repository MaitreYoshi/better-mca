package com.maitreyoshi.mcavie.economy;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;

public final class PurseScreen {
    private PurseScreen() {
    }

    public static void open(ServerPlayerEntity player, ItemStack purse) {
        long money = PurseItem.money(purse);
        SimpleInventory inventory = new SimpleInventory(9);
        List<ItemStack> stacks = Coins.stacks(money);
        long shown = 0;
        for (int i = 0; i < stacks.size() && i < 9; i++) {
            inventory.setStack(i, stacks.get(i));
            shown += Coins.value(stacks.get(i));
        }
        PurseItem.setMoney(purse, money - shown);
        player.getInventory().markDirty();
        player.openHandledScreen(new SimpleNamedScreenHandlerFactory((id, playerInventory, p) ->
                new GenericContainerScreenHandler(net.minecraft.screen.ScreenHandlerType.GENERIC_9X1, id, playerInventory, inventory, 1) {
                    @Override
                    public void onClosed(PlayerEntity closing) {
                        super.onClosed(closing);
                        long back = 0;
                        for (int i = 0; i < inventory.size(); i++) {
                            ItemStack stack = inventory.removeStack(i);
                            if (Coins.isCoin(stack)) {
                                back += Coins.value(stack);
                            } else if (!stack.isEmpty()) {
                                closing.getInventory().offerOrDrop(stack);
                            }
                        }
                        Coins.deposit(closing.getInventory(), back);
                    }
                }, purse.getName()));
    }
}
