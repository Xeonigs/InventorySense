package dev.inventorysense.mixin;

import dev.inventorysense.EnderChestReservations;
import dev.inventorysense.HotbarRefill;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Unique;
import dev.inventorysense.PickupBatch;
import dev.inventorysense.ArmorEquipSync;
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
    @Unique private ItemStack inventorysense$lastItem = ItemStack.EMPTY;
    @Unique private HotbarRefill inventorysense$refill;

    @Unique private void inventorysense$captureUse(InteractionHand hand) {
        inventorysense$refill = HotbarRefill.forHand(hand);
        inventorysense$lastItem = inventorysense$refill.beforeUse(Minecraft.getInstance());
    }

    @Inject(method = "useItem", at = @At("HEAD"))
    private void inventorysense$use(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
        inventorysense$captureUse(hand);
    }

    @Inject(method = "interact", at = @At("HEAD"))
    private void inventorysense$interact(Player player, Entity entity, EntityHitResult hit, InteractionHand hand,
                                          CallbackInfoReturnable<InteractionResult> ci) {
        inventorysense$captureUse(hand);
    }

    @Inject(method = {"useItemOn", "useItem", "interact"}, at = @At("RETURN"))
    private void inventorysense$used(CallbackInfoReturnable<InteractionResult> ci) {
        inventorysense$refill.afterUse(Minecraft.getInstance(), inventorysense$lastItem, ci.getReturnValue());
        inventorysense$lastItem = ItemStack.EMPTY;
    }

    @Inject(method = "dropItem", at = @At("HEAD"))
    private void inventorysense$drop(CallbackInfo ci) {
        HotbarRefill.MAIN.cancel();
    }

    @ModifyExpressionValue(method = "handleContainerInput", at = @At(value = "NEW",
            target = "net/minecraft/network/protocol/game/ServerboundContainerClickPacket"))
    private ServerboundContainerClickPacket inventorysense$trackLaterClicks(ServerboundContainerClickPacket packet) {
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.getConnection() instanceof ArmorEquipSync.Session session) {
            var sync = session.inventorysense$equipSync();
            sync.clicked(mc.player.containerMenu, packet.changedSlots().keySet());
            if (packet.containerInput() == net.minecraft.world.inventory.ContainerInput.SWAP
                    && packet.buttonNum() == net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND) sync.swappedOffhand();
        }
        return packet;
    }
    @Inject(method = "handleContainerInput", at = @At("HEAD"))
    private void inventorysense$manualClick(int menuId, int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        var connection = Minecraft.getInstance().getConnection();
        boolean refillSwap = HotbarRefill.isSendingSwap();
        if (!refillSwap && !(connection instanceof PickupBatch.Session pickups && pickups.inventorysense$isRoutingPickup()))
            HotbarRefill.cancelBoth();
        dev.inventorysense.CraftingChain.beforeContainerClick(player.containerMenu, slot, input);
        if (connection instanceof PickupBatch.Session session) {
            if (refillSwap) {
                session.inventorysense$forgetSlot(slot);
                player.containerMenu.findSlot(player.getInventory(), button).ifPresent(session::inventorysense$forgetSlot);
            } else if (input == ContainerInput.THROW) session.inventorysense$forgetSlot(slot);
            else session.inventorysense$cancelPickups();
        }
    }

    @Inject(method = "handleContainerInput", at = @At("RETURN"))
    private void inventorysense$afterClick(int menuId, int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        dev.inventorysense.CraftingChain.afterContainerClick(Minecraft.getInstance());
    }

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void inventorysense$rememberBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                                CallbackInfoReturnable<InteractionResult> callback) {
        EnderChestReservations.interacted(Minecraft.getInstance().level, hit.getBlockPos());
        inventorysense$captureUse(hand);
    }
}
