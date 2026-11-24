package dev.inventorytweaks.mixin;

import dev.inventorytweaks.PickupBatch;
import dev.inventorytweaks.HotbarRefill;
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
    private void inventorytweaks$validateRefill(CallbackInfo ci) {
        HotbarRefill.INSTANCE.active(Minecraft.getInstance());
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;startUseItem()V", ordinal = 0))
    private void inventorytweaks$pressedUse(Minecraft mc, Operation<Void> original) {
        if (HotbarRefill.INSTANCE.interceptUse(mc, true)) rightClickDelay = 4;
        else original.call(mc);
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;startUseItem()V", ordinal = 1))
    private void inventorytweaks$heldUse(Minecraft mc, Operation<Void> original) {
        if (!HotbarRefill.INSTANCE.interceptUse(mc, false)) original.call(mc);
    }

    @Inject(method = "handleKeybinds", at = @At(value = "FIELD",
            target = "Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;SWAP_ITEM_WITH_OFFHAND:Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;"))
    private void inventorytweaks$manualSwap(CallbackInfo ci) {
        HotbarRefill.INSTANCE.cancel();
        if (Minecraft.getInstance().getConnection() instanceof PickupBatch.Session session)
            session.inventorytweaks$cancelPickups();
    }
}
