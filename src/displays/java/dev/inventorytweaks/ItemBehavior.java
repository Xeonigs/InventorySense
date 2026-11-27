package dev.inventorytweaks;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;

final class ItemBehavior {
    static final int SWAP_OCCUPIED_BUTTON = 1;
    static EquipmentSlot equipmentSlot(ItemStack item) {
        var wearable = item.get(DataComponents.EQUIPPABLE);
        return wearable == null ? null : wearable.slot();
    }
    static boolean canEquipFromHand(Player player, ItemStack item, EquipmentSlot slot) {
        var wearable = item.get(DataComponents.EQUIPPABLE);
        var standard = item.getItem().components().get(DataComponents.EQUIPPABLE);
        return standard != null && standard.slot() == slot && wearable.swappable()
                && !item.has(DataComponents.CONSUMABLE) && !player.getCooldowns().isOnCooldown(item);
    }
    static boolean consumable(ItemStack stack) { return stack.has(DataComponents.CONSUMABLE); }
    static boolean extraSupply(ItemStack stack) {
        return stack.has(DataComponents.USE_REMAINDER) || stack.has(DataComponents.DEATH_PROTECTION);
    }
    static boolean used(InteractionResult result) {
        return result instanceof InteractionResult.Success success && success.wasItemInteraction();
    }
    static void digit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int digit) {
        graphics.blit(net.minecraft.client.renderer.RenderType::guiTextured, texture, x, y, digit * 4, 0, 3, 5, 40, 5);
    }
}
