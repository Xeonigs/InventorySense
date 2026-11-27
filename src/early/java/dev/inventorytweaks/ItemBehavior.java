package dev.inventorytweaks;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;

final class ItemBehavior {
    static final int SWAP_OCCUPIED_BUTTON = 0;
    static EquipmentSlot equipmentSlot(ItemStack item) {
        var wearable = Equipable.get(item);
        return wearable == null ? null : wearable.getEquipmentSlot();
    }
    static boolean canEquipFromHand(Player player, ItemStack item, EquipmentSlot slot) {
        // ArmorItem and ElytraItem implement vanilla's use-to-equip interaction.
        return (item.getItem() instanceof ArmorItem || item.getItem() instanceof ElytraItem)
                && !player.getCooldowns().isOnCooldown(item.getItem());
    }
    static boolean consumable(ItemStack stack) {
        return stack.has(DataComponents.FOOD) || stack.getItem() instanceof PotionItem
                || stack.getItem() instanceof MilkBucketItem;
    }
    static boolean extraSupply(ItemStack stack) {
        return stack.is(Items.TOTEM_OF_UNDYING) || stack.getItem().hasCraftingRemainingItem();
    }
    static boolean used(InteractionResult result) { return result.consumesAction(); }
    static void digit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int digit) {
        graphics.blit(texture, x, y, digit * 4, 0, 3, 5, 40, 5);
    }
}
