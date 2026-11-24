package dev.inventorytweaks.mixin;

import dev.inventorytweaks.ClientReservations;
import dev.inventorytweaks.OffhandReservations;
import dev.inventorytweaks.ArmorEquipSync;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import dev.inventorytweaks.PickupBatch;
import dev.inventorytweaks.Routing;
import dev.inventorytweaks.HotbarRefill;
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
    private List<ItemStack> inventorytweaks$equipSnapshot(List<ItemStack> received, ClientboundContainerSetContentPacket packet) {
        var player = Minecraft.getInstance().player;
        var contents = inventorytweaks$equip.reconcile(player.inventoryMenu, received);
        inventorytweaks$snapshot(player, player.inventoryMenu, contents, packet);
        return contents;
    }

    @ModifyExpressionValue(method = "handleContainerContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundContainerSetContentPacket;items()Ljava/util/List;", ordinal = 1))
    private List<ItemStack> inventorytweaks$containerSnapshot(List<ItemStack> received, ClientboundContainerSetContentPacket packet) {
        var player = Minecraft.getInstance().player;
        inventorytweaks$snapshot(player, player.containerMenu, received, packet);
        return received;
    }

    @Unique private void inventorytweaks$snapshot(LocalPlayer player, AbstractContainerMenu menu, List<ItemStack> received,
                                                   ClientboundContainerSetContentPacket packet) {
        boolean initialized = inventorytweaks$lastSnapshotMenu == menu;
        inventorytweaks$lastSnapshotMenu = menu;
        if (!packet.carriedItem().isEmpty()) { inventorytweaks$cancelPickups(); return; }
        // The first complete contents of a newly opened menu are its baseline.
        if (received.size() != menu.slots.size() || (!initialized && inventorytweaks$menu != player.containerMenu)
                || !inventorytweaks$tracking(player)) return;
        for (Slot slot : menu.slots)
            inventorytweaks$observe(player, slot, received.get(slot.index));
    }

    @Unique private boolean inventorytweaks$tracking(LocalPlayer player) {
        if (player == null || player.isCreative() || player.isSpectator() || !player.isAlive()
                || !player.containerMenu.getCarried().isEmpty()) return false;
        if (inventorytweaks$menu != player.containerMenu) {
            inventorytweaks$cancelPickups();
            inventorytweaks$menu = player.containerMenu;
        }
        return true;
    }

    @Unique private void inventorytweaks$observe(LocalPlayer player, Slot slot, ItemStack received) {
        if (Routing.reservableSlot(slot, player.getInventory()))
            inventorytweaks$batch.updated(slot.getContainerSlot(), slot.getItem(), received);
    }

    @Override public void inventorytweaks$droppedFrom(int menuSlot) {
        if (inventorytweaks$routing || inventorytweaks$menu == null || menuSlot < 0
                || menuSlot >= inventorytweaks$menu.slots.size()) return;
        Slot slot = inventorytweaks$menu.getSlot(menuSlot);
        var player = Minecraft.getInstance().player;
        if (player != null && Routing.reservableSlot(slot, player.getInventory()))
            inventorytweaks$batch.droppedFrom(slot.getContainerSlot());
    }

    @Inject(method = "handleBlockChangedAck", at = @At("RETURN"))
    private void inventorytweaks$equipAck(ClientboundBlockChangedAckPacket packet, CallbackInfo ci) {
        inventorytweaks$equip.acknowledged(packet.sequence());
    }
    @Unique private final PickupBatch inventorytweaks$batch = new PickupBatch();
    @Unique private AbstractContainerMenu inventorytweaks$menu;
    @Unique private boolean inventorytweaks$routing;
    @Unique private AbstractContainerMenu inventorytweaks$lastSnapshotMenu;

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
        if (!inventorytweaks$tracking(player)) return;
        AbstractContainerMenu menu = packet.getContainerId() == 0 ? player.inventoryMenu : player.containerMenu;
        if (menu.containerId != packet.getContainerId() || packet.getSlot() < 0 || packet.getSlot() >= menu.slots.size()) return;
        Slot slot = menu.getSlot(packet.getSlot());
        inventorytweaks$observe(player, slot, packet.getItem());
    }

    @Inject(method = "handleSetPlayerInventory", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundSetPlayerInventoryPacket;slot()I", ordinal = 0))
    private void inventorytweaks$inventoryChange(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (inventorytweaks$tracking(player) && packet.slot() >= 0 && packet.slot() <= Inventory.SLOT_OFFHAND)
            inventorytweaks$batch.updated(packet.slot(), player.getInventory().getItem(packet.slot()), packet.contents());
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void inventorytweaks$routePickups(CallbackInfo ci) {
        inventorytweaks$dispatch(false);
    }

    @Inject(method = "handleContainerSetSlot", at = @At("RETURN"))
    private void inventorytweaks$refillSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        dev.inventorytweaks.CraftingChain.resultUpdate(packet.getContainerId(), packet.getSlot(), packet.getItem());
        if (packet.getContainerId() == 0)
            HotbarRefill.inventoryUpdate(Minecraft.getInstance(), packet.getSlot() == InventoryMenu.SHIELD_SLOT
                    ? Inventory.SLOT_OFFHAND : packet.getSlot() - InventoryMenu.USE_ROW_SLOT_START, packet.getItem());
    }

    @Inject(method = "handleSetPlayerInventory", at = @At("RETURN"))
    private void inventorytweaks$refillInventory(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
        HotbarRefill.inventoryUpdate(Minecraft.getInstance(), packet.slot(), packet.contents());
    }

    @Inject(method = "handleContainerContent", at = @At("RETURN"))
    private void inventorytweaks$refillSnapshot(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (!packet.items().isEmpty()) dev.inventorytweaks.CraftingChain.resultUpdate(packet.containerId(), 0, packet.items().getFirst());
        var mc = Minecraft.getInstance();
        if (packet.containerId() != 0 || mc.player == null || packet.items().size() != mc.player.inventoryMenu.slots.size()) return;
        int selected = mc.player.getInventory().getSelectedSlot();
        HotbarRefill.inventoryUpdate(mc, selected, packet.items().get(InventoryMenu.USE_ROW_SLOT_START + selected));
        HotbarRefill.inventoryUpdate(mc, Inventory.SLOT_OFFHAND, packet.items().get(InventoryMenu.SHIELD_SLOT));
    }

    @Inject(method = {"handleTakeItemEntity", "handleContainerSetSlot", "handleSetPlayerInventory", "handleContainerContent"}, at = @At("RETURN"))
    private void inventorytweaks$afterPickupPacket(CallbackInfo ci) {
        if (inventorytweaks$batch.takeImmediateCandidate()) inventorytweaks$dispatch(true);
    }

    @Unique private void inventorytweaks$dispatch(boolean immediate) {
        if (inventorytweaks$menu == null || inventorytweaks$routing) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || !player.isAlive() || player.isSpectator() || player.isCreative()
                || player.containerMenu != inventorytweaks$menu) {
            inventorytweaks$cancelPickups();
            return;
        }
        if (!immediate) inventorytweaks$batch.tickReceipt();
        if (immediate || inventorytweaks$batch.ready()) {
            inventorytweaks$routing = true;
            try {
                var homes = ClientReservations.store(mc);
                PickupBatch.Click click = (id, button, action) -> mc.gameMode.handleContainerInput(
                        player.containerMenu.containerId, id, button, action, player);
                Runnable useHeld = () -> ArmorEquipSync.use(mc, player);
                if (immediate) inventorytweaks$batch.routeImmediate(player, player.containerMenu, homes, click, useHeld);
                else inventorytweaks$batch.route(player, player.containerMenu, homes, click, useHeld);
            } finally {
                inventorytweaks$routing = false;
            }
        }
        if (inventorytweaks$batch.finished()) inventorytweaks$menu = null;
    }

    @Inject(method = {"clearLevel", "close"}, at = @At("HEAD"))
    private void inventorytweaks$leave(CallbackInfo ci) {
        HotbarRefill.cancelBoth();
        inventorytweaks$lastSnapshotMenu = null;
        inventorytweaks$equip.clear();
        inventorytweaks$cancelPickups();
    }

}
