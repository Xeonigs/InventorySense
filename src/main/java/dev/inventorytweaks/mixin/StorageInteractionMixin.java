package dev.inventorytweaks.mixin;

import dev.inventorytweaks.EnderChestReservations;
import dev.inventorytweaks.PickupBatch;
import dev.inventorytweaks.ArmorEquipSync;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class StorageInteractionMixin {
    @ModifyExpressionValue(method = "handleContainerInput", at = @At(value = "NEW",
            target = "net/minecraft/network/protocol/game/ServerboundContainerClickPacket"))
    private ServerboundContainerClickPacket inventorytweaks$trackLaterClicks(ServerboundContainerClickPacket packet) {
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.getConnection() instanceof ArmorEquipSync.Session session) {
            var sync = session.inventorytweaks$equipSync();
            sync.clicked(mc.player.containerMenu, packet.changedSlots().keySet());
            if (packet.containerInput() == net.minecraft.world.inventory.ContainerInput.SWAP
                    && packet.buttonNum() == net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND) sync.swappedOffhand();
        }
        return packet;
    }
    @Inject(method = "handleContainerInput", at = @At("HEAD"))
    private void inventorytweaks$manualClick(int menuId, int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        if (Minecraft.getInstance().getConnection() instanceof PickupBatch.Session session) {
            if (input == ContainerInput.THROW) session.inventorytweaks$droppedFrom(slot);
            else session.inventorytweaks$cancelPickups();
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void inventorytweaks$rememberBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                                CallbackInfoReturnable<InteractionResult> callback) {
        EnderChestReservations.interacted(Minecraft.getInstance().level, hit.getBlockPos());
    }
}
