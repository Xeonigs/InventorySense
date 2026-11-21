package dev.inventorytweaks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.inventorytweaks.PickupDisplay;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FirstPersonHandsAndItems.class)
abstract class HandDisplayMixin {
    @WrapOperation(method = {"tick", "evaluateWhichHandsToRender"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack inventorytweaks$visibleOffhand(LocalPlayer player, Operation<ItemStack> original) {
        return PickupDisplay.forInventory(PickupDisplay.current(), player.getInventory(), Inventory.SLOT_OFFHAND, original.call(player));
    }

    @WrapOperation(method = {"tick", "evaluateWhichHandsToRender"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack inventorytweaks$visibleHand(LocalPlayer player, Operation<ItemStack> original) {
        var inventory = player.getInventory();
        return PickupDisplay.forInventory(PickupDisplay.current(), inventory, inventory.getSelectedSlot(), original.call(player));
    }
}
