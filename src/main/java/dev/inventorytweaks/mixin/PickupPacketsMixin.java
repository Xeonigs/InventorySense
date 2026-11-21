package dev.inventorytweaks.mixin;

import dev.inventorytweaks.ClientReservations;
import dev.inventorytweaks.OffhandReservations;
import dev.inventorytweaks.ArmorEquipSync;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import dev.inventorytweaks.PickupBatch;
import dev.inventorytweaks.Routing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class PickupPacketsMixin implements PickupBatch.Session, ArmorEquipSync.Session {
    @Unique private final ArmorEquipSync inventorytweaks$equip = new ArmorEquipSync();
    @Override public ArmorEquipSync inventorytweaks$equipSync() { return inventorytweaks$equip; }

    @ModifyExpressionValue(method = "handleContainerContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundContainerSetContentPacket;items()Ljava/util/List;", ordinal = 0))
    private List<ItemStack> inventorytweaks$equipSnapshot(List<ItemStack> received) {
        return inventorytweaks$equip.reconcile(Minecraft.getInstance().player.inventoryMenu, received);
    }

    @Inject(method = "handleBlockChangedAck", at = @At("RETURN"))
    private void inventorytweaks$equipAck(ClientboundBlockChangedAckPacket packet, CallbackInfo ci) {
        inventorytweaks$equip.acknowledged(packet.sequence());
    }
    @Unique private final PickupBatch inventorytweaks$batch = new PickupBatch();
    @Unique private AbstractContainerMenu inventorytweaks$menu;
    @Unique private boolean inventorytweaks$routing;

    @Override public ItemStack[] inventorytweaks$preview() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (inventorytweaks$menu == null || player == null || player.containerMenu != inventorytweaks$menu
                || !player.isAlive() || player.isCreative() || player.isSpectator()) return null;
        return inventorytweaks$batch.preview(player, inventorytweaks$menu, ClientReservations.store(mc));
    }

    @Override public void inventorytweaks$cancelPickups() {
        if (inventorytweaks$routing) return;
        inventorytweaks$batch.clear();
        inventorytweaks$menu = null;
    }

    @Inject(method = "handleTakeItemEntity", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundTakeItemEntityPacket;getItemId()I", ordinal = 0))
    private void inventorytweaks$collected(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || packet.getPlayerId() != player.getId()) return;
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        if (!player.containerMenu.getCarried().isEmpty()) { inventorytweaks$cancelPickups(); return; }
        if (!(mc.level.getEntity(packet.getItemId()) instanceof ItemEntity entity)) return;
        if (inventorytweaks$menu != player.containerMenu) inventorytweaks$cancelPickups();
        inventorytweaks$menu = player.containerMenu;
        var held = player.getInventory().getItem(Inventory.SLOT_OFFHAND);
        boolean eligible = OffhandReservations.capacity(ClientReservations.store(mc), entity.getItem(), held) > 0;
        inventorytweaks$batch.collected(entity.getItem(), packet.getAmount(), eligible);
    }

    @Inject(method = "handleContainerSetSlot", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundContainerSetSlotPacket;getItem()Lnet/minecraft/world/item/ItemStack;", ordinal = 0))
    private void inventorytweaks$slotChange(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || inventorytweaks$menu != player.containerMenu) return;
        AbstractContainerMenu menu = packet.getContainerId() == 0 ? player.inventoryMenu : player.containerMenu;
        if (menu.containerId != packet.getContainerId() || packet.getSlot() < 0 || packet.getSlot() >= menu.slots.size()) return;
        Slot slot = menu.getSlot(packet.getSlot());
        if (Routing.playerSlot(slot, player.getInventory()) || (slot.container == player.getInventory() && slot.getContainerSlot() == Inventory.SLOT_OFFHAND))
            inventorytweaks$batch.updated(slot.getContainerSlot(), slot.getItem(), packet.getItem());
    }

    @Inject(method = "handleSetPlayerInventory", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundSetPlayerInventoryPacket;slot()I", ordinal = 0))
    private void inventorytweaks$inventoryChange(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && inventorytweaks$menu == player.containerMenu && packet.slot() >= 0 && (packet.slot() < Inventory.INVENTORY_SIZE || packet.slot() == Inventory.SLOT_OFFHAND))
            inventorytweaks$batch.updated(packet.slot(), player.getInventory().getItem(packet.slot()), packet.contents());
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void inventorytweaks$routePickups(CallbackInfo ci) {
        if (inventorytweaks$menu == null) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || !player.isAlive() || player.isSpectator() || player.isCreative()
                || player.containerMenu != inventorytweaks$menu) {
            inventorytweaks$cancelPickups();
            return;
        }
        inventorytweaks$batch.tickReceipt();
        if (inventorytweaks$batch.ready()) {
            inventorytweaks$routing = true;
            try {
                inventorytweaks$batch.route(player, player.containerMenu, ClientReservations.store(mc),
                    (id, button, action) -> mc.gameMode.handleContainerInput(player.containerMenu.containerId,
                        id, button, action, player),
                    () -> ArmorEquipSync.use(mc, player));
            } finally {
                inventorytweaks$routing = false;
            }
        }
        if (inventorytweaks$batch.finished()) inventorytweaks$menu = null;
    }

    @Inject(method = {"clearLevel", "close"}, at = @At("HEAD"))
    private void inventorytweaks$leave(CallbackInfo ci) {
        inventorytweaks$equip.clear();
        inventorytweaks$cancelPickups();
    }

    @Inject(method = "handleContainerContent", at = @At("RETURN"))
    private void inventorytweaks$resynced(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        inventorytweaks$cancelPickups();
    }
}
