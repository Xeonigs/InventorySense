package dev.inventorytweaks.mixin;

import dev.inventorytweaks.HotbarRefill;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerDropMixin {
    @Inject(method = "drop(Z)Z", at = @At("HEAD"))
    private void inventorytweaks$drop(CallbackInfoReturnable<Boolean> ci) {
        HotbarRefill.MAIN.cancel();
    }
}
