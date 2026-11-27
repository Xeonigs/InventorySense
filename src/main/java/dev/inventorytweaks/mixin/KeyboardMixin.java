package dev.inventorytweaks.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.inventorytweaks.ClientReservations;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardMixin {
    @Inject(method = "keyPress", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;keyPressed(III)Z"),
        cancellable = true)
    private void inventorytweaks$hoverKey(long window, int key, int scan, int action, int mods, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ClientReservations.HoverAction screen) {
            double x = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
            double y = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
            if (ClientReservations.SORT.matches(key, scan) && screen.inventorytweaks$pressSort(x, y, action == InputConstants.REPEAT)) ci.cancel();
            else if (ClientReservations.TOGGLE.matches(key, scan) && screen.inventorytweaks$press(x, y, action == InputConstants.REPEAT)) ci.cancel();
        }
    }

    @Inject(method = "keyPress", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;keyReleased(III)Z"),
        cancellable = true)
    private void inventorytweaks$keyUp(long window, int key, int scan, int action, int mods, CallbackInfo ci) {
        if (Minecraft.getInstance().screen instanceof ClientReservations.HoverAction screen) {
            if (ClientReservations.SORT.matches(key, scan) && screen.inventorytweaks$releaseSort()) ci.cancel();
            else if (ClientReservations.TOGGLE.matches(key, scan) && screen.inventorytweaks$release()) ci.cancel();
        }
    }
}
