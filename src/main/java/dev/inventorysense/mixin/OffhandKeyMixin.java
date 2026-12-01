package dev.inventorysense.mixin;

import dev.inventorysense.PickupBatch;
import dev.inventorysense.HotbarRefill;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class OffhandKeyMixin {
    @Shadow private int rightClickDelay;

    @Inject(method = "tick", at = @At("HEAD"))
    private void inventorysense$validateRefill(CallbackInfo ci) {
        dev.inventorysense.CraftingChain.tick(Minecraft.getInstance());
        HotbarRefill.MAIN.tick(Minecraft.getInstance());
        HotbarRefill.OFFHAND.tick(Minecraft.getInstance());
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;startUseItem()V", ordinal = 0))
    private void inventorysense$pressedUse(Minecraft mc, Operation<Void> original) {
        if (HotbarRefill.interceptUse(mc, true)) rightClickDelay = 4;
        else original.call(mc);
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;startUseItem()V", ordinal = 1))
    private void inventorysense$heldUse(Minecraft mc, Operation<Void> original) {
        if (!HotbarRefill.interceptUse(mc, false)) original.call(mc);
    }

    @Inject(method = "handleKeybinds", at = @At(value = "FIELD",
            target = "Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;SWAP_ITEM_WITH_OFFHAND:Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;"))
    private void inventorysense$manualSwap(CallbackInfo ci) {
        HotbarRefill.cancelBoth();
        if (Minecraft.getInstance().getConnection() instanceof PickupBatch.Session session)
            session.inventorysense$cancelPickups();
    }
}
