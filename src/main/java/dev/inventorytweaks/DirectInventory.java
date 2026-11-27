package dev.inventorytweaks;

import net.minecraft.world.item.ItemStack;

public interface DirectInventory {
    void inventorytweaks$directSlot(int index, ItemStack contents);
    void inventorytweaks$afterDirect(int index, ItemStack contents);
}
