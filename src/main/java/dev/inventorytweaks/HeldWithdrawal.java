package dev.inventorytweaks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Executes one directed leg of a storage withdrawal while preserving the carried stack. */
final class HeldWithdrawal {
    private HeldWithdrawal() {}

    static boolean move(AbstractContainerMenu menu, Player player, Slot source, Slot target,
                        Reservations homes, PickupBatch.Click click) {
        Inventory inventory = player.getInventory();
        boolean fromOffhand = source.container == inventory && source.getContainerSlot() == Inventory.SLOT_OFFHAND;
        if (!target.hasItem()) {
            if (fromOffhand) {
                swapOffhand(click, target);
                return true;
            }
            int destination = target.getContainerSlot();
            if (target.container == inventory && Inventory.isHotbarSlot(destination)) {
                click.send(source.index, destination, ContainerInput.SWAP);
            } else if (source.container == inventory && Inventory.isHotbarSlot(source.getContainerSlot())) {
                click.send(target.index, source.getContainerSlot(), ContainerInput.SWAP);
            } else {
                // An ender chest slot can have the same numeric index as a hotbar slot.
                // Keep the relay on the player's side when depositing into storage.
                boolean deposit = target.container != inventory;
                ItemStack relay = inventory.getItem(Inventory.SLOT_OFFHAND);
                if (deposit && !relay.isEmpty() && !canHold(source, relay)) return false;
                if (!deposit && !relay.isEmpty() && !canHold(target, relay)) return false;
                if (!deposit && !relay.isEmpty()) swapOffhand(click, target);
                swapOffhand(click, source);
                swapOffhand(click, target);
                if (deposit && !relay.isEmpty()) swapOffhand(click, source);
            }
            return true;
        }

        ItemStack held = menu.getCarried();
        // Prefer keeping carried items on the player's side of a shared container.
        Slot emptyStorage = null;
        Slot exchangeBuffer = null;
        Slot compatibleBuffer = null;
        for (Slot buffer : menu.slots) {
            if (menu instanceof InventoryMenu && !Routing.playerSlot(buffer, inventory)) continue;
            if (buffer == source || buffer == target || !buffer.isActive() || !buffer.mayPickup(player)
                    || !buffer.mayPlace(held) || held.getCount() > buffer.getMaxStackSize(held)) continue;
            if (buffer.container == inventory && homes.rank(buffer.getContainerSlot(), held) == ReservationRule.OVERFLOW) continue;
            if (!buffer.hasItem()) {
                if (buffer.container == inventory) {
                    mergeWithBuffer(click, source, target, buffer);
                    return true;
                }
                emptyStorage = buffer;
            } else if (buffer.container == inventory && exchangeBuffer == null
                    && canExchange(buffer, held) && canExchange(source, buffer.getItem())) {
                exchangeBuffer = buffer;
            } else if (ItemStack.isSameItemSameComponents(buffer.getItem(), held)
                    && buffer.getItem().getCount() + held.getCount() <= buffer.getMaxStackSize(held)) {
                compatibleBuffer = buffer;
            }
        }
        // Reach the offhand through the destination slot. Each three-click exchange
        // leaves the destination in place and exchanges the cursor with the offhand.
        var offhand = inventory.getItem(Inventory.SLOT_OFFHAND);
        if (!fromOffhand && (offhand.isEmpty() || (!ItemStack.isSameItemSameComponents(held, offhand)
                && !held.has(DataComponents.BUNDLE_CONTENTS) && canExchange(source, offhand)))) {
            exchangeOffhand(click, target);
            merge(click, source, target);
            exchangeOffhand(click, target);
            return true;
        }
        if (canExchange(source, held)) {
            merge(click, source, target);
            return true;
        }
        Slot buffer = exchangeBuffer != null ? exchangeBuffer : emptyStorage;
        if (buffer != null) {
            mergeWithBuffer(click, source, target, buffer);
            return true;
        }
        if (compatibleBuffer == null) return false;
        // A right-click pickup often leaves the other half in its original slot.
        // Combine there temporarily, then lift exactly the original cursor quantity.
        int heldCount = held.getCount();
        click.pickup(compatibleBuffer.index, 0);
        merge(click, source, target);
        int half = (compatibleBuffer.getItem().getCount() + 1) / 2;
        click.pickup(compatibleBuffer.index, half >= heldCount ? 1 : 0);
        int excess = menu.getCarried().getCount() - heldCount;
        for (int i = 0; i < excess; i++) click.pickup(compatibleBuffer.index, 1);
        return true;
    }

    private static void mergeWithBuffer(PickupBatch.Click click, Slot source, Slot target, Slot buffer) {
        click.pickup(buffer.index, 0);
        merge(click, source, target);
        click.pickup(buffer.index, 0);
    }

    private static void exchangeOffhand(PickupBatch.Click click, Slot target) {
        swapOffhand(click, target);
        click.pickup(target.index, 0);
        swapOffhand(click, target);
    }

    private static void swapOffhand(PickupBatch.Click click, Slot slot) {
        click.send(slot.index, Inventory.SLOT_OFFHAND, ContainerInput.SWAP);
    }

    private static boolean canHold(Slot slot, ItemStack stack) {
        return slot.mayPlace(stack) && slot.getMaxStackSize(stack) >= stack.getCount();
    }

    private static boolean canExchange(Slot slot, ItemStack carried) {
        return !carried.has(DataComponents.BUNDLE_CONTENTS) && !slot.getItem().has(DataComponents.BUNDLE_CONTENTS)
                && !ItemStack.isSameItemSameComponents(slot.getItem(), carried)
                && slot.mayPlace(carried) && carried.getCount() <= slot.getMaxStackSize(carried);
    }

    private static void merge(PickupBatch.Click click, Slot source, Slot target) {
        click.pickup(source.index, 0);
        click.pickup(target.index, 0);
        click.pickup(source.index, 0);
    }
}
