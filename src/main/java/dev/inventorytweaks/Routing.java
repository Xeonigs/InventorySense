package dev.inventorytweaks;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Routing {
    private Routing() {}

    public static boolean supported(AbstractContainerMenu menu) {
        return menu instanceof InventoryMenu || menu instanceof ChestMenu || menu instanceof HopperMenu
            || menu instanceof DispenserMenu || menu instanceof ShulkerBoxMenu;
    }

    public static boolean playerSlot(Slot slot, Inventory inventory) {
        return slot != null && slot.container == inventory && slot.getContainerSlot() >= 0
            && slot.getContainerSlot() < Inventory.INVENTORY_SIZE;
    }

    public static boolean reservableSlot(Slot slot, Inventory inventory) {
        return slot != null && slot.container == inventory && (playerSlot(slot, inventory)
                || slot.getContainerSlot() == Inventory.SLOT_OFFHAND
                || playerArmorSlot(slot));
    }

    static boolean playerArmorSlot(Slot slot) {
        return slot.container instanceof Inventory
                && slot.index >= InventoryMenu.ARMOR_SLOT_START && slot.index < InventoryMenu.ARMOR_SLOT_END
                && slot.getContainerSlot() >= Inventory.INVENTORY_SIZE && slot.getContainerSlot() < Inventory.SLOT_OFFHAND;
    }

    private record Target(Slot slot, int priority) {}

    public enum Result { VANILLA, HANDLED, RESERVED_SPACE, CURSOR_BUSY }

    public static Result transfer(AbstractContainerMenu menu, Slot source, Player player,
                                   Reservations reservations, Reservations ender,
                                   boolean protectWithdrawals, PickupBatch.Click click) {
        if (!supported(menu) || source == null || !source.hasItem()
                || !source.mayPickup(player)) return Result.VANILLA;
        Inventory inventory = player.getInventory();
        boolean personalMenu = menu instanceof InventoryMenu;
        boolean fromPlayer = playerSlot(source, inventory);
        boolean betweenRows = personalMenu && fromPlayer;
        boolean removingEquipment = personalMenu && !fromPlayer && reservableSlot(source, inventory);
        if (personalMenu && !betweenRows && !removingEquipment) return Result.VANILLA;
        boolean deposit = !personalMenu && fromPlayer;
        if (deposit && ender == null) return Result.VANILLA;

        boolean protect = protectWithdrawals && !personalMenu && !fromPlayer;
        boolean holdingStack = !menu.getCarried().isEmpty();
        if (!removingEquipment && !deposit && !player.isCreative() && !player.isSpectator()) {
            int amount = Math.min(source.getItem().getCount(), OffhandReservations.capacity(
                    reservations, source.getItem(), inventory.getItem(Inventory.SLOT_OFFHAND)));
            if (amount > 0 && OffhandReservations.move(player, menu, source, amount, reservations, click)
                    && !source.hasItem()) return Result.HANDLED;
        }
        ItemStack incoming = source.getItem();
        boolean fromHotbar = betweenRows && Inventory.isHotbarSlot(source.getContainerSlot());
        var targets = new ArrayList<Target>();
        var vanillaOrder = new ArrayList<Slot>();
        boolean hasReservation = false;
        boolean hasMatchingSpace = false;
        boolean skippedReservedSpace = false;
        var ordered = personalMenu || deposit ? menu.slots : menu.slots.reversed();
        for (Slot slot : ordered) {
            if (!slot.isActive() || (deposit ? slot.container == inventory : !playerSlot(slot, inventory))) continue;
            int index = slot.getContainerSlot();
            if (betweenRows && Inventory.isHotbarSlot(index) == fromHotbar) continue;
            ItemStack pattern = deposit ? ender.icon(index) : reservations.icon(index);
            hasReservation |= !pattern.isEmpty();
            if (!accepts(slot, incoming)) continue;
            if (holdingStack) vanillaOrder.add(slot);
            int group = (deposit ? ender : reservations).rank(index, incoming);
            if (protect && group == ReservationRule.OVERFLOW) {
                skippedReservedSpace = true;
                continue;
            }
            hasMatchingSpace |= group < ReservationRule.ORDINARY;
            // Within each group, fill an existing compatible stack before opening a new one.
            targets.add(new Target(slot, group * 2 + (slot.hasItem() ? 0 : 1)));
        }
        boolean reservedOffhand = betweenRows && reservations.rule(Inventory.SLOT_OFFHAND) != null
                && inventory.getItem(Inventory.SLOT_OFFHAND).isEmpty()
                && player.getEquipmentSlotForItem(incoming) == EquipmentSlot.OFFHAND;
        if (!hasReservation && !reservedOffhand) return Result.VANILLA;
        if (betweenRows && !hasMatchingSpace) {
            EquipmentSlot equipment = player.getEquipmentSlotForItem(incoming);
            if ((equipment.isArmor() || (equipment == EquipmentSlot.OFFHAND && !reservedOffhand)) && player.getItemBySlot(equipment).isEmpty())
                return Result.VANILLA;
        }
        if (targets.isEmpty()) return skippedReservedSpace ? Result.RESERVED_SPACE : Result.HANDLED;
        targets.sort(Comparator.comparingInt(Target::priority));
        if (holdingStack) {
            // Vanilla visits compatible stacks first, then empty slots, in reverse menu order.
            vanillaOrder.sort(Comparator.comparing(slot -> !slot.hasItem()));
            if (!personalMenu && !deposit && sameWithdrawal(vanillaOrder, targets, incoming)) return Result.VANILLA;
            for (Target target : targets) {
                if (!source.hasItem()) return Result.HANDLED;
                if (!HeldWithdrawal.move(menu, player, source, target.slot(), reservations, click)) return Result.CURSOR_BUSY;
            }
            if (!source.hasItem()) return Result.HANDLED;
            return skippedReservedSpace ? Result.RESERVED_SPACE : Result.HANDLED;
        }
        click.pickup(source.index, 0);
        for (Target target : targets) {
            ItemStack carried = menu.getCarried();
            if (carried.isEmpty()) break;
            if (accepts(target.slot(), carried)) click.pickup(target.slot().index, 0);
        }
        // A partial transfer returns its remainder to the source, just like a vanilla shift-click.
        if (!menu.getCarried().isEmpty()) {
            click.pickup(source.index, 0);
            if (skippedReservedSpace) return Result.RESERVED_SPACE;
        }
        return Result.HANDLED;
    }

    private static boolean sameWithdrawal(List<Slot> vanilla, List<Target> allowed, ItemStack incoming) {
        int remaining = incoming.getCount();
        for (int i = 0; i < vanilla.size(); i++) {
            Slot slot = vanilla.get(i);
            if (i >= allowed.size() || allowed.get(i).slot() != slot) return false;
            remaining -= slot.getMaxStackSize(incoming) - slot.getItem().getCount();
            if (remaining <= 0) break;
        }
        return true;
    }

    private static boolean accepts(Slot slot, ItemStack stack) {
        return slot.mayPlace(stack) && (!slot.hasItem() ||
            (ItemStack.isSameItemSameComponents(slot.getItem(), stack)
                && slot.getItem().getCount() < slot.getMaxStackSize(stack)));
    }
}
