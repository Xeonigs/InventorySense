package dev.inventorytweaks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;

/** Plain double-click. The first click is manual; only the subsequent gather is reordered. */
public final class CursorGather {
    private CursorGather() {}

    public static Routing.Result gather(AbstractContainerMenu menu, Slot clicked, int button, Player player,
                                        Reservations homes, Reservations ender, PickupBatch.Click click) {
        ItemStack held = menu.getCarried();
        if (clicked == null || held.isEmpty()
                || held.getCount() >= held.getMaxStackSize()) return Routing.Result.VANILLA;
        var ordinary = new ArrayList<Slot>();
        var reserved = new ArrayList<Slot>();
        for (Slot slot : button == 0 ? menu.slots : menu.slots.reversed()) {
            if (!slot.isActive() || !slot.mayPickup(player) || !menu.canTakeItemForPickAll(held, slot)
                    || !ItemStack.isSameItemSameComponents(held, slot.getItem())) continue;
            Reservations store = Routing.reservableSlot(slot, player.getInventory()) ? homes : ender;
            if (store != null && store.rule(slot.getContainerSlot()) != null) reserved.add(slot);
            else ordinary.add(slot);
        }
        boolean vanillaCanGather = !clicked.hasItem() || !clicked.mayPickup(player);
        if (vanillaCanGather && (reserved.isEmpty() || ordinary.isEmpty())) return Routing.Result.VANILLA;
        Comparator<Slot> partialFirst = Comparator.comparing(slot -> slot.getItem().getCount() == slot.getItem().getMaxStackSize());
        ordinary.sort(partialFirst);
        if (!vanillaCanGather) {
            // The first click can leave the old cursor stack in the clicked slot.
            // Vanilla PICKUP_ALL would do nothing there, so finish both groups explicitly.
            reserved.sort(partialFirst);
            ordinary.addAll(reserved);
        }
        for (Slot source : ordinary) {
            held = menu.getCarried();
            if (held.getCount() == held.getMaxStackSize()) return Routing.Result.HANDLED;
            int total = held.getCount() + source.getItem().getCount();
            if (source.mayPlace(held) && total <= source.getMaxStackSize(held)) {
                click.pickup(source.index, 0);
                click.pickup(source.index, 0);
                continue;
            }
            Slot buffer = buffer(menu, player, source, held);
            if (buffer == null) return Routing.Result.CURSOR_BUSY;
            // Temporarily park the cursor, merge into it, return excess, then lift it again.
            click.pickup(buffer.index, 0);
            click.pickup(source.index, 0);
            click.pickup(buffer.index, 0);
            if (source.hasItem() || !menu.getCarried().isEmpty()) click.pickup(source.index, 0);
            click.pickup(buffer.index, 0);
        }
        // Vanilla can now gather from any remaining compatible reserved stacks.
        if (vanillaCanGather && menu.getCarried().getCount() < menu.getCarried().getMaxStackSize())
            click.send(clicked.index, button, ContainerInput.PICKUP_ALL);
        return Routing.Result.HANDLED;
    }

    private static Slot buffer(AbstractContainerMenu menu, Player player, Slot source, ItemStack held) {
        Slot exchange = null;
        for (Slot slot : menu.slots) {
            if (menu instanceof InventoryMenu && !Routing.reservableSlot(slot, player.getInventory())) continue;
            if (slot == source || !slot.isActive() || !slot.mayPickup(player) || !slot.mayPlace(held)
                    || slot.getMaxStackSize(held) < held.getMaxStackSize()) continue;
            if (!slot.hasItem()) return slot;
            ItemStack other = slot.getItem();
            if (exchange == null && !other.has(DataComponents.BUNDLE_CONTENTS)
                    && !ItemStack.isSameItemSameComponents(other, held) && source.mayPlace(other)
                    && source.getMaxStackSize(other) >= other.getCount()) exchange = slot;
        }
        return exchange;
    }
}
