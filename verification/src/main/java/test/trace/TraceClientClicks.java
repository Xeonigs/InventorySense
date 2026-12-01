package test.trace;

import test.TraceState;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class TraceClientClicks {
    @Inject(method = "handleContainerInput", at = @At("HEAD"))
    private void before(int menu, int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        if (Boolean.getBoolean("inventorysense.tracePickups"))
            System.out.println("TRACE CLIENT BEFORE " + slot + " " + button + " " + input + " " + TraceState.describe(player.containerMenu));
    }
    @Inject(method = "handleContainerInput", at = @At("RETURN"))
    private void after(int menu, int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        if (Boolean.getBoolean("inventorysense.tracePickups"))
            System.out.println("TRACE CLIENT AFTER " + slot + " " + button + " " + input + " " + TraceState.describe(player.containerMenu));
    }
}
