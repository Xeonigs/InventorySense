package dev.inventorysense.mixin;

import dev.inventorysense.ClientReservations;
import dev.inventorysense.OffhandReservations;
import dev.inventorysense.ArmorEquipSync;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import dev.inventorysense.PickupBatch;
import dev.inventorysense.Routing;
import dev.inventorysense.HotbarRefill;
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
    @Unique private final ArmorEquipSync inventorysense$equip = new ArmorEquipSync();
    @Override public ArmorEquipSync inventorysense$equipSync() { return inventorysense$equip; }

    @ModifyExpressionValue(method = "handleContainerContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundContainerSetContentPacket;items()Ljava/util/List;", ordinal = 0))
    private List<ItemStack> inventorysense$equipSnapshot(List<ItemStack> received, ClientboundContainerSetContentPacket packet) {
        var player = Minecraft.getInstance().player;
        var contents = inventorysense$equip.reconcile(player.inventoryMenu, received);
        inventorysense$snapshot(player, player.inventoryMenu, contents, packet);
        return contents;
    }

    @ModifyExpressionValue(method = "handleContainerContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundContainerSetContentPacket;items()Ljava/util/List;", ordinal = 1))
    private List<ItemStack> inventorysense$containerSnapshot(List<ItemStack> received, ClientboundContainerSetContentPacket packet) {
        var player = Minecraft.getInstance().player;
        inventorysense$snapshot(player, player.containerMenu, received, packet);
        return received;
    }

    @Unique private void inventorysense$snapshot(LocalPlayer player, AbstractContainerMenu menu, List<ItemStack> received,
                                                   ClientboundContainerSetContentPacket packet) {
        boolean initialized = inventorysense$lastSnapshotMenu == menu;
        inventorysense$lastSnapshotMenu = menu;
        if (!packet.carriedItem().isEmpty()) { inventorysense$cancelPickups(); return; }
        // The first complete contents of a newly opened menu are its baseline.
        if (received.size() != menu.slots.size() || (!initialized && inventorysense$menu != player.containerMenu)
                || !inventorysense$tracking(player)) return;
        for (Slot slot : menu.slots)
            inventorysense$observe(player, slot, received.get(slot.index));
    }

    @Unique private boolean inventorysense$tracking(LocalPlayer player) {
        if (player == null || player.isCreative() || player.isSpectator() || !player.isAlive()
                || !player.containerMenu.getCarried().isEmpty()) return false;
        if (inventorysense$menu != player.containerMenu) {
            inventorysense$cancelPickups();
            inventorysense$menu = player.containerMenu;
        }
        return true;
    }

    @Unique private void inventorysense$observe(LocalPlayer player, Slot slot, ItemStack received) {
        if (Routing.reservableSlot(slot, player.getInventory()))
            inventorysense$batch.updated(slot.getContainerSlot(), slot.getItem(), received);
    }

    @Override public void inventorysense$forgetSlot(int menuSlot) {
        if (inventorysense$routing || inventorysense$menu == null || menuSlot < 0
                || menuSlot >= inventorysense$menu.slots.size()) return;
        Slot slot = inventorysense$menu.getSlot(menuSlot);
        var player = Minecraft.getInstance().player;
        if (player != null && Routing.reservableSlot(slot, player.getInventory()))
            inventorysense$batch.droppedFrom(slot.getContainerSlot());
    }

    @Inject(method = "handleBlockChangedAck", at = @At("RETURN"))
    private void inventorysense$equipAck(ClientboundBlockChangedAckPacket packet, CallbackInfo ci) {
        inventorysense$equip.acknowledged(packet.sequence());
    }
    @Unique private final PickupBatch inventorysense$batch = new PickupBatch();
    @Unique private AbstractContainerMenu inventorysense$menu;
    @Unique private boolean inventorysense$routing;
    @Override public boolean inventorysense$isRoutingPickup() { return inventorysense$routing; }
    @Unique private AbstractContainerMenu inventorysense$lastSnapshotMenu;

    @Override public ItemStack[] inventorysense$preview() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (inventorysense$menu == null || player == null || player.containerMenu != inventorysense$menu
                || !player.isAlive() || player.isCreative() || player.isSpectator()) return null;
        return inventorysense$batch.preview(player, inventorysense$menu, ClientReservations.store(mc));
    }

    @Override public void inventorysense$cancelPickups() {
        if (inventorysense$routing) return;
        inventorysense$batch.clear();
        inventorysense$menu = null;
    }

    @Inject(method = "handleTakeItemEntity", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundTakeItemEntityPacket;getItemId()I", ordinal = 0))
    private void inventorysense$collected(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || packet.getPlayerId() != player.getId()) return;
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        if (!player.containerMenu.getCarried().isEmpty()) { inventorysense$cancelPickups(); return; }
        if (!(mc.level.getEntity(packet.getItemId()) instanceof ItemEntity entity)) return;
        if (inventorysense$menu != player.containerMenu) inventorysense$cancelPickups();
        inventorysense$menu = player.containerMenu;
        var held = player.getInventory().getItem(Inventory.SLOT_OFFHAND);
        boolean eligible = OffhandReservations.capacity(ClientReservations.store(mc), entity.getItem(), held) > 0;
        inventorysense$batch.collected(entity.getItem(), packet.getAmount(), eligible);
    }

    @Inject(method = "handleContainerSetSlot", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundContainerSetSlotPacket;getItem()Lnet/minecraft/world/item/ItemStack;", ordinal = 0))
    private void inventorysense$slotChange(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!inventorysense$tracking(player)) return;
        AbstractContainerMenu menu = packet.getContainerId() == 0 ? player.inventoryMenu : player.containerMenu;
        if (menu.containerId != packet.getContainerId() || packet.getSlot() < 0 || packet.getSlot() >= menu.slots.size()) return;
        Slot slot = menu.getSlot(packet.getSlot());
        inventorysense$observe(player, slot, packet.getItem());
    }

    @Inject(method = "handleSetPlayerInventory", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundSetPlayerInventoryPacket;slot()I", ordinal = 0))
    private void inventorysense$inventoryChange(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (inventorysense$tracking(player) && packet.slot() >= 0 && packet.slot() <= Inventory.SLOT_OFFHAND)
            inventorysense$batch.updated(packet.slot(), player.getInventory().getItem(packet.slot()), packet.contents());
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void inventorysense$routePickups(CallbackInfo ci) {
        inventorysense$dispatch(false);
    }

    @Inject(method = "handleContainerSetSlot", at = @At("RETURN"))
    private void inventorysense$refillSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (packet.getContainerId() == 0)
            HotbarRefill.inventoryUpdate(Minecraft.getInstance(), packet.getSlot() == InventoryMenu.SHIELD_SLOT
                    ? Inventory.SLOT_OFFHAND : packet.getSlot() - InventoryMenu.USE_ROW_SLOT_START, packet.getItem());
    }

    @Inject(method = "handleSetPlayerInventory", at = @At("RETURN"))
    private void inventorysense$refillInventory(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
        HotbarRefill.inventoryUpdate(Minecraft.getInstance(), packet.slot(), packet.contents());
    }

    @Inject(method = "handleContainerContent", at = @At("RETURN"))
    private void inventorysense$refillSnapshot(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (packet.containerId() != 0 || mc.player == null || packet.items().size() != mc.player.inventoryMenu.slots.size()) return;
        int selected = mc.player.getInventory().getSelectedSlot();
        HotbarRefill.inventoryUpdate(mc, selected, packet.items().get(InventoryMenu.USE_ROW_SLOT_START + selected));
        HotbarRefill.inventoryUpdate(mc, Inventory.SLOT_OFFHAND, packet.items().get(InventoryMenu.SHIELD_SLOT));
    }

    @Inject(method = {"handleTakeItemEntity", "handleContainerSetSlot", "handleSetPlayerInventory", "handleContainerContent"}, at = @At("RETURN"))
    private void inventorysense$afterPickupPacket(CallbackInfo ci) {
        if (inventorysense$batch.takeImmediateCandidate()) inventorysense$dispatch(true);
    }

    @Unique private void inventorysense$dispatch(boolean immediate) {
        if (inventorysense$menu == null || inventorysense$routing) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || !player.isAlive() || player.isSpectator() || player.isCreative()
                || player.containerMenu != inventorysense$menu) {
            inventorysense$cancelPickups();
            return;
        }
        if (!immediate) inventorysense$batch.tickReceipt();
        if (immediate || inventorysense$batch.ready()) {
            inventorysense$routing = true;
            try {
                var homes = ClientReservations.store(mc);
                PickupBatch.Click click = (id, button, action) -> mc.gameMode.handleContainerInput(
                        player.containerMenu.containerId, id, button, action, player);
                Runnable useHeld = () -> ArmorEquipSync.use(mc, player);
                if (immediate) inventorysense$batch.routeImmediate(player, player.containerMenu, homes, click, useHeld);
                else inventorysense$batch.route(player, player.containerMenu, homes, click, useHeld);
            } finally {
                inventorysense$routing = false;
            }
        }
        if (inventorysense$batch.finished()) inventorysense$menu = null;
    }

    @Inject(method = {"clearLevel", "close"}, at = @At("HEAD"))
    private void inventorysense$leave(CallbackInfo ci) {
        HotbarRefill.cancelBoth();
        inventorysense$lastSnapshotMenu = null;
        inventorysense$equip.clear();
        inventorysense$cancelPickups();
    }

}
