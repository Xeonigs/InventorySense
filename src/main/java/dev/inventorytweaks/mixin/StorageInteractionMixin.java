package dev.inventorytweaks.mixin;

import dev.inventorytweaks.EnderChestReservations;
import dev.inventorytweaks.HotbarRefill;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Unique;
import dev.inventorytweaks.PickupBatch;
import dev.inventorytweaks.ArmorEquipSync;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class StorageInteractionMixin {
    @Unique private ItemStack inventorytweaks$lastItem = ItemStack.EMPTY;
    @Unique private HotbarRefill inventorytweaks$refill;

    @Unique private void inventorytweaks$captureUse(InteractionHand hand) {
        inventorytweaks$refill = HotbarRefill.forHand(hand);
        inventorytweaks$lastItem = inventorytweaks$refill.beforeUse(Minecraft.getInstance());
    }

    @Inject(method = "useItem", at = @At("HEAD"))
    private void inventorytweaks$use(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
        inventorytweaks$captureUse(hand);
    }

    @Inject(method = "interact", at = @At("HEAD"))
    private void inventorytweaks$interact(Player player, Entity entity, InteractionHand hand,
                                          CallbackInfoReturnable<InteractionResult> ci) {
        inventorytweaks$captureUse(hand);
    }

    @Inject(method = "interactAt", at = @At("HEAD"))
    private void inventorytweaks$interactAt(Player player, Entity entity, EntityHitResult hit, InteractionHand hand,
                                            CallbackInfoReturnable<InteractionResult> ci) {
        inventorytweaks$captureUse(hand);
    }

    @Inject(method = {"useItemOn", "useItem", "interact", "interactAt"}, at = @At("RETURN"))
    private void inventorytweaks$used(CallbackInfoReturnable<InteractionResult> ci) {
        inventorytweaks$refill.afterUse(Minecraft.getInstance(), inventorytweaks$lastItem, ci.getReturnValue());
        inventorytweaks$lastItem = ItemStack.EMPTY;
    }

    @ModifyExpressionValue(method = "handleInventoryMouseClick", at = @At(value = "NEW",
            target = "net/minecraft/network/protocol/game/ServerboundContainerClickPacket"))
    private ServerboundContainerClickPacket inventorytweaks$trackLaterClicks(ServerboundContainerClickPacket packet) {
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.getConnection() instanceof ArmorEquipSync.Session session) {
            var sync = session.inventorytweaks$equipSync();
            sync.clicked(mc.player.containerMenu, packet.getChangedSlots().keySet());
            if (packet.getClickType() == net.minecraft.world.inventory.ClickType.SWAP
                    && packet.getButtonNum() == net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND) sync.swappedOffhand();
        }
        return packet;
    }
    @Inject(method = "handleInventoryMouseClick", at = @At("HEAD"))
    private void inventorytweaks$manualClick(int menuId, int slot, int button, ClickType input, Player player, CallbackInfo ci) {
        var connection = Minecraft.getInstance().getConnection();
        boolean refillSwap = HotbarRefill.isSendingSwap();
        if (!refillSwap && !(connection instanceof PickupBatch.Session pickups && pickups.inventorytweaks$isRoutingPickup()))
            HotbarRefill.cancelBoth();
        dev.inventorytweaks.CraftingChain.beforeContainerClick(player.containerMenu, slot, input);
        if (connection instanceof PickupBatch.Session session) {
            if (refillSwap) {
                session.inventorytweaks$forgetSlot(slot);
                player.containerMenu.findSlot(player.getInventory(), button).ifPresent(session::inventorytweaks$forgetSlot);
            } else if (input == ClickType.THROW) session.inventorytweaks$forgetSlot(slot);
            else session.inventorytweaks$cancelPickups();
        }
    }

    @Inject(method = "handleInventoryMouseClick", at = @At("RETURN"))
    private void inventorytweaks$afterClick(int menuId, int slot, int button, ClickType input, Player player, CallbackInfo ci) {
        dev.inventorytweaks.CraftingChain.afterContainerClick(Minecraft.getInstance());
    }

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void inventorytweaks$rememberBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                                CallbackInfoReturnable<InteractionResult> callback) {
        EnderChestReservations.interacted(Minecraft.getInstance().level, hit.getBlockPos());
        inventorytweaks$captureUse(hand);
    }
}
