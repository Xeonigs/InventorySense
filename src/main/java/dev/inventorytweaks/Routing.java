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

    public static boolean transfer(AbstractContainerMenu menu, Slot source, Player player,
                                   Reservations reservations, Reservations ender,
                                   IntConsumer pickup) {
        if (!supported(menu) || source == null || !source.hasItem() || !menu.getCarried().isEmpty()
                || !source.mayPickup(player)) return false;
        Inventory inventory = player.getInventory();
        boolean betweenRows = menu instanceof InventoryMenu;
        boolean fromPlayer = playerSlot(source, inventory);
        if (betweenRows && !fromPlayer) return false;
        boolean deposit = !betweenRows && fromPlayer;
        if (deposit && ender == null) return false;

        ItemStack incoming = source.getItem();
        boolean fromHotbar = betweenRows && Inventory.isHotbarSlot(source.getContainerSlot());
        var targets = new ArrayList<Target>();
        boolean hasReservation = false;
        boolean hasMatchingSpace = false;
        var ordered = betweenRows || deposit ? menu.slots : menu.slots.reversed();
        for (Slot slot : ordered) {
            if (!slot.isActive() || (deposit ? slot.container == inventory : !playerSlot(slot, inventory))) continue;
            int index = slot.getContainerSlot();
            if (betweenRows && Inventory.isHotbarSlot(index) == fromHotbar) continue;
            ItemStack pattern = deposit ? ender.icon(index) : reservations.icon(index);
            hasReservation |= !pattern.isEmpty();
            if (!accepts(slot, incoming)) continue;
            boolean home = Reservations.matches(pattern, incoming);
            hasMatchingSpace |= home;
            // Within each group, fill an existing compatible stack before opening a new one.
            int group = home ? 0 : pattern.isEmpty() ? 1 : 2;
            targets.add(new Target(slot, group * 2 + (slot.hasItem() ? 0 : 1)));
        }
        if (!hasReservation) return false;
        if (betweenRows && !hasMatchingSpace) {
            EquipmentSlot equipment = player.getEquipmentSlotForItem(incoming);
            if ((equipment.isArmor() || equipment == EquipmentSlot.OFFHAND) && player.getItemBySlot(equipment).isEmpty())
                return false;
        }
        if (targets.isEmpty()) return true;
        targets.sort(Comparator.comparingInt(Target::priority));
        pickup.accept(source.index);
        for (Target target : targets) {
            ItemStack carried = menu.getCarried();
            if (carried.isEmpty()) break;
            if (accepts(target.slot(), carried)) pickup.accept(target.slot().index);
        }
        // A partial transfer returns its remainder to the source, just like a vanilla shift-click.
        if (!menu.getCarried().isEmpty()) pickup.accept(source.index);
        return true;
    }

    private static boolean accepts(Slot slot, ItemStack stack) {
        return slot.mayPlace(stack) && (!slot.hasItem() ||
            (ItemStack.isSameItemSameComponents(slot.getItem(), stack)
                && slot.getItem().getCount() < slot.getMaxStackSize(stack)));
    }
}
