package dev.inventorytweaks.mixin;

import dev.inventorytweaks.DirectInventory;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class DirectInventoryMixin implements DirectInventory {
    @Inject(method = "handleSetPlayerInventory", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundSetPlayerInventoryPacket;slot()I", ordinal = 0))
    private void inventorytweaks$before(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
        inventorytweaks$directSlot(packet.slot(), packet.contents());
    }

    @Inject(method = "handleSetPlayerInventory", at = @At("RETURN"))
    private void inventorytweaks$after(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
        inventorytweaks$afterDirect(packet.slot(), packet.contents());
    }
}
