package dev.inventorytweaks;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.IntConsumer;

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
        return playerSlot(slot, inventory) || (slot instanceof ArmorSlot && slot.container == inventory
                && slot.getContainerSlot() >= Inventory.INVENTORY_SIZE && slot.getContainerSlot() < Reservations.SIZE);
    }

    private record Target(Slot slot, int priority) {}

    public enum Result { VANILLA, HANDLED, RESERVED_SPACE, CURSOR_BUSY }

    public static Result transfer(AbstractContainerMenu menu, Slot source, Player player,
                                   Reservations reservations, Reservations ender,
                                   boolean protectWithdrawals, IntConsumer pickup) {
        if (!supported(menu) || source == null || !source.hasItem()
                || !source.mayPickup(player)) return Result.VANILLA;
        Inventory inventory = player.getInventory();
        boolean betweenRows = menu instanceof InventoryMenu;
        boolean fromPlayer = playerSlot(source, inventory);
        if (betweenRows && !fromPlayer) return Result.VANILLA;
        boolean deposit = !betweenRows && fromPlayer;
        if (deposit && ender == null) return Result.VANILLA;

        boolean protect = protectWithdrawals && !betweenRows && !fromPlayer;
        boolean holdingStack = !menu.getCarried().isEmpty();
        if (holdingStack && !protect) return Result.VANILLA;
        ItemStack incoming = source.getItem();
        boolean fromHotbar = betweenRows && Inventory.isHotbarSlot(source.getContainerSlot());
        var targets = new ArrayList<Target>();
        boolean hasReservation = false;
        boolean hasMatchingSpace = false;
        boolean skippedReservedSpace = false;
        var ordered = betweenRows || deposit ? menu.slots : menu.slots.reversed();
        for (Slot slot : ordered) {
            if (!slot.isActive() || (deposit ? slot.container == inventory : !playerSlot(slot, inventory))) continue;
            int index = slot.getContainerSlot();
            if (betweenRows && Inventory.isHotbarSlot(index) == fromHotbar) continue;
            ItemStack pattern = deposit ? ender.icon(index) : reservations.icon(index);
            hasReservation |= !pattern.isEmpty();
            if (!accepts(slot, incoming)) continue;
            int group = (deposit ? ender : reservations).rank(index, incoming);
            if (protect && group == ReservationRule.OVERFLOW) {
                skippedReservedSpace = true;
                continue;
            }
            hasMatchingSpace |= group < ReservationRule.ORDINARY;
            // Within each group, fill an existing compatible stack before opening a new one.
            targets.add(new Target(slot, group * 2 + (slot.hasItem() ? 0 : 1)));
        }
        if (!hasReservation) return Result.VANILLA;
        if (betweenRows && !hasMatchingSpace) {
            EquipmentSlot equipment = player.getEquipmentSlotForItem(incoming);
            if ((equipment.isArmor() || equipment == EquipmentSlot.OFFHAND) && player.getItemBySlot(equipment).isEmpty())
                return Result.VANILLA;
        }
        if (targets.isEmpty()) return skippedReservedSpace ? Result.RESERVED_SPACE : Result.HANDLED;
        // Vanilla quick-move can run with a held stack. Never pick up another stack over it.
        if (holdingStack) return skippedReservedSpace ? Result.CURSOR_BUSY : Result.VANILLA;
        targets.sort(Comparator.comparingInt(Target::priority));
        pickup.accept(source.index);
        for (Target target : targets) {
            ItemStack carried = menu.getCarried();
            if (carried.isEmpty()) break;
            if (accepts(target.slot(), carried)) pickup.accept(target.slot().index);
        }
        // A partial transfer returns its remainder to the source, just like a vanilla shift-click.
        if (!menu.getCarried().isEmpty()) {
            pickup.accept(source.index);
            if (skippedReservedSpace) return Result.RESERVED_SPACE;
        }
        return Result.HANDLED;
    }

    private static boolean accepts(Slot slot, ItemStack stack) {
        return slot.mayPlace(stack) && (!slot.hasItem() ||
            (ItemStack.isSameItemSameComponents(slot.getItem(), stack)
                && slot.getItem().getCount() < slot.getMaxStackSize(stack)));
    }
}
