package dev.grim.invsee;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;

public final class SavingChestMenu extends ChestMenu {
    private final Runnable save;
    private boolean saved;

    public SavingChestMenu(MenuType<?> type, int syncId, Inventory playerInventory,
                           Container container, int rows, Runnable save) {
        super(type, syncId, playerInventory, container, rows);
        this.save = save;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!saved) {
            saved = true;
            save.run();
        }
    }
}
