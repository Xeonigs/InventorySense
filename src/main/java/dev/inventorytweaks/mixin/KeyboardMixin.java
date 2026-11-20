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
        if (mc.gui.screen() instanceof ClientReservations.HoverAction screen && ClientReservations.TOGGLE.matches(event)) {
            double x = mc.mouseHandler.getScaledXPos(mc.getWindow());
            double y = mc.mouseHandler.getScaledYPos(mc.getWindow());
            if (screen.inventorytweaks$toggleAt(x, y, action == InputConstants.REPEAT)) ci.cancel();
        }
    }
}
