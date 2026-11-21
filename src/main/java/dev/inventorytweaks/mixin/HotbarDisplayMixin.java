package dev.inventorytweaks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.inventorytweaks.PickupDisplay;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class HotbarDisplayMixin {
    @Unique private ItemStack[] inventorytweaks$view;

    @Inject(method = "extractItemHotbar", at = @At("HEAD"))
    private void inventorytweaks$beginFrame(CallbackInfo ci) { inventorytweaks$view = PickupDisplay.current(); }

    @Inject(method = "extractItemHotbar", at = @At("RETURN"))
    private void inventorytweaks$endFrame(CallbackInfo ci) { inventorytweaks$view = null; }

    @WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;getItem(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorytweaks$hotbar(Inventory inventory, int slot, Operation<ItemStack> original) {
        return PickupDisplay.forInventory(inventorytweaks$view, inventory, slot, original.call(inventory, slot));
    }

    @WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorytweaks$offhand(net.minecraft.world.entity.player.Player player, Operation<ItemStack> original) {
        return PickupDisplay.forInventory(inventorytweaks$view, player.getInventory(), Inventory.SLOT_OFFHAND, original.call(player));
    }

    @WrapOperation(method = "tick()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorytweaks$itemName(Inventory inventory, Operation<ItemStack> original) {
        return PickupDisplay.forInventory(PickupDisplay.current(), inventory, inventory.getSelectedSlot(), original.call(inventory));
    }
}
