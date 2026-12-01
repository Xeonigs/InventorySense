package dev.inventorysense.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.inventorysense.PickupDisplay;
import dev.inventorysense.HotbarCounts;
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
    @Unique private ItemStack[] inventorysense$view;
    @Unique private final HotbarCounts inventorysense$counts = new HotbarCounts();

    @Inject(method = "extractItemHotbar", at = @At("HEAD"))
    private void inventorysense$beginFrame(CallbackInfo ci) {
        inventorysense$view = PickupDisplay.current();
        var player = Minecraft.getInstance().player;
        if (player != null) inventorysense$counts.update(player.getInventory());
    }

    @WrapOperation(method = "extractSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"))
    private void inventorysense$carriedCount(GuiGraphicsExtractor graphics, Font font, ItemStack displayed,
                                             int x, int y, Operation<Void> original,
                                             @Local(argsOnly = true) Player player) {
        int total = player == Minecraft.getInstance().player ? inventorysense$counts.countFor(displayed) : HotbarCounts.HIDDEN;
        if (total == HotbarCounts.HIDDEN) {
            original.call(graphics, font, displayed, x, y);
            return;
        }
        // Keep cooldown and durability overlays anchored, with room below the stack count for the total.
        if (displayed.getCount() > 1) {
            graphics.itemDecorations(font, displayed, x, y, "");
            String stackSize = Integer.toString(displayed.getCount());
            graphics.text(font, stackSize, x + 17 - font.width(stackSize), y + 5, 0xFFFFFFFF, true);
        } else original.call(graphics, font, displayed, x, y);
        HotbarCounts.draw(graphics, x - 1, y + (displayed.isBarVisible() ? 7 : 14), total);
    }

    @Inject(method = "extractItemHotbar", at = @At("RETURN"))
    private void inventorysense$endFrame(CallbackInfo ci) { inventorysense$view = null; }

    @WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;getItem(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorysense$hotbar(Inventory inventory, int slot, Operation<ItemStack> original) {
        return PickupDisplay.forInventory(inventorysense$view, inventory, slot, original.call(inventory, slot));
    }

    @WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorysense$offhand(net.minecraft.world.entity.player.Player player, Operation<ItemStack> original) {
        return PickupDisplay.forInventory(inventorysense$view, player.getInventory(), Inventory.SLOT_OFFHAND, original.call(player));
    }

    @WrapOperation(method = "tick()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorysense$itemName(Inventory inventory, Operation<ItemStack> original) {
        return PickupDisplay.forInventory(PickupDisplay.current(), inventory, inventory.getSelectedSlot(), original.call(inventory));
    }
}
