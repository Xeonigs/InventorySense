package dev.inventorytweaks;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Offhand transfers use standard inventory inputs, including while a storage menu hides the slot. */
public final class OffhandReservations {
    private OffhandReservations() {}

    public static int capacity(Reservations homes, ItemStack incoming, ItemStack offhand) {
        if (homes.rank(Inventory.SLOT_OFFHAND, incoming) >= ReservationRule.ORDINARY
                || (!offhand.isEmpty() && !ItemStack.isSameItemSameComponents(incoming, offhand))) return 0;
        return Math.max(0, incoming.getMaxStackSize() - offhand.getCount());
    }

    static boolean move(Player player, AbstractContainerMenu menu, Slot source, int amount,
                        Reservations homes, PickupBatch.Click click) {
        var inventory = player.getInventory();
        var offhand = inventory.getItem(Inventory.SLOT_OFFHAND);
        var stack = source.getItem();
        if (amount <= 0 || amount > stack.getCount() || !source.mayPickup(player)
                || capacity(homes, stack, offhand) < amount) return false;
        if (offhand.isEmpty() && amount == stack.getCount()) {
            click.send(source.index, Inventory.SLOT_OFFHAND, ContainerInput.SWAP);
            return true;
        }
        if (menu instanceof InventoryMenu && menu.getCarried().isEmpty()) {
            PickupBatch.move(source, menu.getSlot(InventoryMenu.SHIELD_SLOT), amount, click);
            return true;
        }
        // Expose the offhand in a backpack slot just for the merge. Both swaps address
        // the open menu. The selected hand and all storage slots except the source stay in place.
        Slot relay = null;
        for (Slot slot : menu.slots) {
            if (slot == source || !Routing.playerSlot(slot, inventory) || !slot.isActive()
                    || Inventory.isHotbarSlot(slot.getContainerSlot()) || !slot.mayPickup(player)) continue;
            relay = slot;
            if (!slot.hasItem()) break;
        }
        if (relay == null) return false;
        click.send(relay.index, Inventory.SLOT_OFFHAND, ContainerInput.SWAP);
        try {
            if (!menu.getCarried().isEmpty())
                return HeldWithdrawal.move(menu, player, source, relay, homes, click);
            PickupBatch.move(source, relay, amount, click);
            return true;
        } finally {
            click.send(relay.index, Inventory.SLOT_OFFHAND, ContainerInput.SWAP);
        }
    }
}
