package test.trace;

import test.TraceState;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class TraceServerClicks {
    @Shadow public ServerPlayer player;
    @Inject(method = "handleContainerClick", at = @At("HEAD"))
    private void before(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (Boolean.getBoolean("inventorysense.tracePickups") && server != null && server.isSameThread())
            System.out.println("TRACE SERVER BEFORE " + packet.slotNum() + " " + packet.buttonNum() + " " + packet.containerInput() + " " + TraceState.describe(player.containerMenu));
    }
    @Inject(method = "handleContainerClick", at = @At("RETURN"))
    private void after(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        if (Boolean.getBoolean("inventorysense.tracePickups"))
            System.out.println("TRACE SERVER AFTER " + packet.slotNum() + " " + packet.buttonNum() + " " + packet.containerInput() + " " + TraceState.describe(player.containerMenu));
    }
}
