package dev.inventorytweaks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.inventorytweaks.PickupDisplay;
import dev.inventorytweaks.HotbarBlockCounts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class HotbarDisplayMixin {
    @Unique private ItemStack[] inventorytweaks$view;
    @Unique private final HotbarBlockCounts inventorytweaks$counts = new HotbarBlockCounts();

    @Inject(method = "extractItemHotbar", at = @At("HEAD"))
    private void inventorytweaks$beginFrame(CallbackInfo ci) {
        inventorytweaks$view = PickupDisplay.current();
        var player = Minecraft.getInstance().player;
        if (player != null) inventorytweaks$counts.update(player.getInventory());
    }

    @WrapOperation(method = "extractSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"))
    private void inventorytweaks$blockCount(GuiGraphicsExtractor graphics, Font font, ItemStack displayed,
                                             int x, int y, Operation<Void> original,
                                             @Local(argsOnly = true) Player player) {
        int total = player == Minecraft.getInstance().player ? inventorytweaks$counts.total(displayed) : 0;
        if (total == 0) {
            original.call(graphics, font, displayed, x, y);
            return;
        }
        // Keep cooldown and durability overlays anchored, with room below the stack count for the total.
        graphics.itemDecorations(font, displayed, x, y, "");
        if (displayed.getCount() > 1) {
            String stackSize = Integer.toString(displayed.getCount());
            graphics.text(font, stackSize, x + 17 - font.width(stackSize), y + 5, 0xFFFFFFFF, true);
        }
        HotbarBlockCounts.draw(graphics, x - 1, y + 14, total);
    }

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
