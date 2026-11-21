package dev.inventorytweaks.mixin;

import dev.inventorytweaks.PickupBatch;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class OffhandKeyMixin {
    @Inject(method = "handleKeybinds", at = @At(value = "FIELD",
            target = "Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;SWAP_ITEM_WITH_OFFHAND:Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;"))
    private void inventorytweaks$manualSwap(CallbackInfo ci) {
        if (Minecraft.getInstance().getConnection() instanceof PickupBatch.Session session)
            session.inventorytweaks$cancelPickups();
    }
}
