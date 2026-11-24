package dev.inventorytweaks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class ArmorReservations {
    private ArmorReservations() {}

    static Slot destination(Player player, AbstractContainerMenu menu, Reservations homes, ItemStack item) {
        var wearable = item.get(DataComponents.EQUIPPABLE);
        if (wearable == null) return null;
        int index = wearable.slot().getIndex(Inventory.INVENTORY_SIZE);
        if (index < Inventory.INVENTORY_SIZE || index >= Inventory.SLOT_OFFHAND
                || Inventory.EQUIPMENT_SLOT_MAPPING.get(index) != wearable.slot()) return null;
        if (homes.rank(index, item) >= ReservationRule.ORDINARY || !player.getInventory().getItem(index).isEmpty()) return null;
        InventoryMenu inventoryMenu = menu instanceof InventoryMenu visible ? visible : player.inventoryMenu;
        if (inventoryMenu != menu) {
            // Storage menus have no clickable armor slots. Only use items that normally equip from the hand.
            var standard = item.getItem().components().get(DataComponents.EQUIPPABLE);
            if (standard == null || standard.slot() != wearable.slot() || !wearable.swappable()
                    || item.has(DataComponents.CONSUMABLE) || player.isUsingItem()
                    || player.getCooldowns().isOnCooldown(item)) return null;
        }
        for (int i = InventoryMenu.ARMOR_SLOT_START; i < InventoryMenu.ARMOR_SLOT_END; i++) {
            Slot slot = inventoryMenu.getSlot(i);
            if (slot.getContainerSlot() == index && slot.isActive() && slot.mayPlace(item)) return slot;
        }
        return null;
    }

    public static Routing.Result withdraw(Player player, AbstractContainerMenu menu, Slot source, Reservations homes,
                                   PickupBatch.Click click, Runnable useHeld) {
        if (source == null || !source.hasItem() || !source.mayPickup(player)
                || player.isCreative() || player.isSpectator()) return Routing.Result.VANILLA;
        if (menu instanceof InventoryMenu ? !Routing.playerSlot(source, player.getInventory())
                : source.container == player.getInventory()) return Routing.Result.VANILLA;
        Slot armor = destination(player, menu, homes, source.getItem());
        if (armor == null) return Routing.Result.VANILLA;
        if (!menu.getCarried().isEmpty())
            return equipWithCursor(player, menu, source, armor, click, useHeld);
        if (menu instanceof InventoryMenu) {
            click.pickup(source.index, 0);
            click.pickup(armor.index, 0);
            if (!menu.getCarried().isEmpty()) click.pickup(source.index, 0);
        } else {
            equipFromHand(player, menu, source, click, useHeld);
        }
        return Routing.Result.HANDLED;
    }

    private static Routing.Result equipWithCursor(Player player, AbstractContainerMenu menu, Slot source, Slot armor,
                                                  PickupBatch.Click click, Runnable useHeld) {
        Inventory inventory = player.getInventory();
        if (menu instanceof InventoryMenu) {
            // A targeted hotbar swap obeys the armor slot's one-item limit, even for pumpkins.
            if (Inventory.isHotbarSlot(source.getContainerSlot())) {
                click.send(armor.index, source.getContainerSlot(), ContainerInput.SWAP);
            } else {
                int hand = inventory.getSelectedSlot();
                click.send(source.index, hand, ContainerInput.SWAP);
                click.send(armor.index, hand, ContainerInput.SWAP);
                click.send(source.index, hand, ContainerInput.SWAP);
            }
            return Routing.Result.HANDLED;
        }
        int hand = inventory.getSelectedSlot();
        Slot buffer = null;
        if (!inventory.getSelectedItem().isEmpty()) {
            for (Slot slot : menu.slots) {
                if (!Routing.playerSlot(slot, inventory) || slot.getContainerSlot() == hand || !slot.isActive()
                        || !slot.mayPickup(player) || !slot.mayPlace(inventory.getSelectedItem())) continue;
                if (!slot.hasItem()) { buffer = slot; break; }
                if (buffer == null && source.mayPlace(slot.getItem())
                        && source.getMaxStackSize(slot.getItem()) >= slot.getItem().getCount()) buffer = slot;
            }
            if (buffer == null) return Routing.Result.CURSOR_BUSY;
            click.send(buffer.index, hand, ContainerInput.SWAP);
        }
        ItemStack expected = source.getItem().copy();
        click.send(source.index, hand, ContainerInput.SWAP);
        try {
            if (ItemStack.matches(expected, inventory.getSelectedItem())) useHeld.run();
        } finally {
            if (source.hasItem() || !inventory.getSelectedItem().isEmpty()) click.send(source.index, hand, ContainerInput.SWAP);
            if (buffer != null) click.send(buffer.index, hand, ContainerInput.SWAP);
        }
        return Routing.Result.HANDLED;
    }

    // Park the selected stack on the cursor so it never enters the chest. All actions address
    // slots in the open menu. Vanilla handles equipping and keeps the selected hotbar index.
    static void equipFromHand(Player player, AbstractContainerMenu menu, Slot source, PickupBatch.Click click, Runnable useHeld) {
        Inventory inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        Slot hand = menu.slots.stream().filter(s -> s.container == inventory && s.getContainerSlot() == selected)
                .findFirst().orElse(null);
        if (hand == null || !menu.getCarried().isEmpty()) return;
        if (hand == source) { useHeld.run(); return; }
        ItemStack expected = source.getItem().copy();
        boolean parked = hand.hasItem();
        if (parked) click.pickup(hand.index, 0);
        if (hand.hasItem()) return;
        try {
            click.send(source.index, selected, ContainerInput.SWAP);
            if (ItemStack.matches(expected, hand.getItem())) {
                useHeld.run();
            }
        } finally {
            if (hand.hasItem() && !source.hasItem()) click.send(source.index, selected, ContainerInput.SWAP);
            if (parked && !hand.hasItem() && !menu.getCarried().isEmpty()) click.pickup(hand.index, 0);
        }
    }
}
