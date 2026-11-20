package dev.inventorytweaks;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Overrides used only while Minecraft extracts visuals for the local player. */
public final class PickupDisplay {
    private PickupDisplay() {}

    public static ItemStack[] current() {
        return Minecraft.getInstance().getConnection() instanceof PickupBatch.Session session
                ? session.inventorytweaks$preview() : null;
    }

    public static ItemStack forSlot(ItemStack[] view, Slot slot) {
        if (view == null) return null;
        var player = Minecraft.getInstance().player;
        return player != null && Routing.reservableSlot(slot, player.getInventory()) ? view[slot.getContainerSlot()] : null;
    }

    public static ItemStack forInventory(ItemStack[] view, Inventory inventory, int index, ItemStack original) {
        if (view == null || index < 0 || index >= view.length || view[index] == null) return original;
        var player = Minecraft.getInstance().player;
        return player != null && player.getInventory() == inventory ? view[index] : original;
    }
}
