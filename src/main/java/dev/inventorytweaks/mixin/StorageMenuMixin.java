package dev.inventorytweaks.mixin;

import dev.inventorytweaks.EnderChestReservations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class StorageMenuMixin {
    @Inject(method = {"close", "clearLevel"}, at = @At("HEAD"))
    private void inventorytweaks$leaveWorld(CallbackInfo callback) {
        EnderChestReservations.clear();
    }

    @Inject(method = "handleOpenScreen", at = @At("RETURN"))
    private void inventorytweaks$bindStorage(ClientboundOpenScreenPacket packet, CallbackInfo callback) {
        EnderChestReservations.opened(Minecraft.getInstance(), packet);
    }
}
