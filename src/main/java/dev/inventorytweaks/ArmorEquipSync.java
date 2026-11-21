package dev.inventorytweaks;

import dev.inventorytweaks.mixin.ClientLevelAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** A vanilla hand equip sends a player-inventory snapshot before the following chest clicks run. */
public final class ArmorEquipSync {
    public interface Session { ArmorEquipSync inventorytweaks$equipSync(); }

    private record Equip(int sequence, Inventory inventory, int hand, int armor, ItemStack[] atUse, BitSet laterClicks) {}
    private final ArrayDeque<Equip> pending = new ArrayDeque<>();

    public static void use(Minecraft mc, LocalPlayer player) {
        Inventory inventory = player.getInventory();
        ItemStack held = inventory.getSelectedItem().copy();
        var wearable = held.get(DataComponents.EQUIPPABLE);
        mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        if (wearable == null || !(player.connection instanceof Session session)) return;
        int armor = wearable.slot().getIndex(Inventory.INVENTORY_SIZE);
        if (!ItemStack.matches(held.copyWithCount(1), inventory.getItem(armor))
                || inventory.getSelectedItem().getCount() != held.getCount() - 1) return;
        int sequence = ((ClientLevelAccessor)mc.level).inventorytweaks$prediction().currentSequence();
        session.inventorytweaks$equipSync().equipped(inventory, armor, sequence);
    }

    public void equipped(Inventory inventory, int armor, int sequence) {
        int hand = inventory.getSelectedSlot();
        for (Equip earlier : pending) {
            earlier.laterClicks().set(hand);
            earlier.laterClicks().set(armor);
        }
        ItemStack[] atUse = new ItemStack[Reservations.SIZE];
        for (int i = 0; i < atUse.length; i++) atUse[i] = inventory.getItem(i).copy();
        pending.addLast(new Equip(sequence, inventory, hand, armor, atUse, new BitSet()));
    }

    public void clicked(AbstractContainerMenu menu, Iterable<Integer> changed) {
        if (pending.isEmpty()) return;
        for (int id : changed) {
            Slot slot = menu.getSlot(id);
            for (Equip equip : pending) {
                if (Routing.reservableSlot(slot, equip.inventory())) equip.laterClicks().set(slot.getContainerSlot());
            }
        }
    }

    public void swappedOffhand() {
        for (Equip equip : pending) equip.laterClicks().set(Inventory.SLOT_OFFHAND);
    }

    public List<ItemStack> reconcile(InventoryMenu menu, List<ItemStack> received) {
        Equip equip = pending.peekFirst();
        if (equip == null || received.size() != menu.slots.size()) return received;
        int handId = InventoryMenu.USE_ROW_SLOT_START + equip.hand();
        int armorId = InventoryMenu.ARMOR_SLOT_END - 1 - (equip.armor() - Inventory.INVENTORY_SIZE);
        if (!ItemStack.matches(received.get(armorId), equip.atUse()[equip.armor()])
                || !ItemStack.matches(received.get(handId), equip.atUse()[equip.hand()])) return received;
        pending.removeFirst();
        // Preserve only later local moves whose earlier state the server just confirmed.
        // A different value is a server correction and must pass through unchanged.
        var result = new ArrayList<>(received);
        for (Slot slot : menu.slots) {
            int i = slot.getContainerSlot();
            if (Routing.reservableSlot(slot, equip.inventory()) && equip.laterClicks().get(i)
                    && ItemStack.matches(received.get(slot.index), equip.atUse()[i]))
                result.set(slot.index, slot.getItem().copy());
        }
        return result;
    }

    public void acknowledged(int sequence) {
        while (!pending.isEmpty() && pending.getFirst().sequence() <= sequence) pending.removeFirst();
    }

    public void clear() { pending.clear(); }
}
