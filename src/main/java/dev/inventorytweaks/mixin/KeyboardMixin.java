package dev.inventorytweaks.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.inventorytweaks.ClientReservations;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardMixin {
    @Inject(method = "keyPress", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"),
        cancellable = true)
    private void inventorytweaks$hoverKey(long window, int action, KeyEvent event, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof ClientReservations.HoverAction screen) {
            double x = mc.mouseHandler.getScaledXPos(mc.getWindow());
            double y = mc.mouseHandler.getScaledYPos(mc.getWindow());
            if (ClientReservations.SORT.matches(event) && screen.inventorytweaks$pressSort(x, y, action == InputConstants.REPEAT)) ci.cancel();
            else if (ClientReservations.TOGGLE.matches(event) && screen.inventorytweaks$press(x, y, action == InputConstants.REPEAT)) ci.cancel();
        }
    }

    @Inject(method = "keyPress", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;keyReleased(Lnet/minecraft/client/input/KeyEvent;)Z"),
        cancellable = true)
    private void inventorytweaks$keyUp(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof ClientReservations.HoverAction screen) {
            if (ClientReservations.SORT.matches(event) && screen.inventorytweaks$releaseSort()) ci.cancel();
            else if (ClientReservations.TOGGLE.matches(event) && screen.inventorytweaks$release()) ci.cancel();
        }
    }
}
