package dev.inventorysense;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

public final class HotbarRefill {
    public static final HotbarRefill MAIN = new HotbarRefill(InteractionHand.MAIN_HAND);
    public static final HotbarRefill OFFHAND = new HotbarRefill(InteractionHand.OFF_HAND);
    private final InteractionHand hand;
    private boolean sendingSwap;
    private LocalPlayer owner;
    private ClientLevel level;
    private ItemStack sample = ItemStack.EMPTY;
    private int target, deadline;
    private boolean confirmed, pressed;

    private HotbarRefill(InteractionHand hand) { this.hand = hand; }

    public static HotbarRefill forHand(InteractionHand hand) {
        return hand == InteractionHand.OFF_HAND ? OFFHAND : MAIN;
    }

    public static void cancelBoth() {
        MAIN.cancel();
        OFFHAND.cancel();
    }

    public static boolean isSendingSwap() {
        return MAIN.sendingSwap || OFFHAND.sendingSwap;
    }

    private int handSlot(LocalPlayer player) {
        return hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : player.getInventory().getSelectedSlot();
    }

    private static boolean playing(Minecraft mc) {
        var p = mc.player;
        return p != null && mc.gameMode != null && mc.gui.screen() == null && p.isAlive()
                && !p.isCreative() && !p.isSpectator() && p.containerMenu == p.inventoryMenu
                && p.inventoryMenu.getCarried().isEmpty();
    }

    public ItemStack beforeUse(Minecraft mc) {
        if (!playing(mc)
                || ClientReservations.SETTINGS.refillMode() == WithdrawalSettings.RefillMode.OFF)
            return ItemStack.EMPTY;
        var stack = mc.player.getItemInHand(hand);
        return stack.getCount() == 1 && (stack.getMaxStackSize() > 1 || stack.getItem() instanceof BlockItem
                || stack.has(DataComponents.CONSUMABLE)) ? stack.copy() : ItemStack.EMPTY;
    }

    public void afterUse(Minecraft mc, ItemStack before, InteractionResult result) {
        if (before.isEmpty() || !(result instanceof InteractionResult.Success success)
                || !success.wasItemInteraction() || !playing(mc)) return;
        owner = mc.player;
        level = mc.level;
        target = handSlot(owner);
        sample = before;
        deadline = owner.tickCount + before.getUseDuration(owner) + 100;
        confirmed = pressed = false;
        refillPredicted(mc);
    }

    /** Run after use and once per client tick (food can finish several ticks later). */
    public void tick(Minecraft mc) {
        if (active(mc)) refillPredicted(mc);
    }

    private void refillPredicted(Minecraft mc) {
        if (owner != null && owner.getItemInHand(hand).isEmpty()
                && ClientReservations.SETTINGS.refillMode() == WithdrawalSettings.RefillMode.INSTANT) move(mc);
    }

    public void cancel() {
        owner = null;
        level = null;
        sample = ItemStack.EMPTY;
        confirmed = pressed = false;
    }

    public boolean active(Minecraft mc) {
        if (owner == null) return false;
        if (!playing(mc) || owner != mc.player || level != mc.level || handSlot(owner) != target
                || ClientReservations.SETTINGS.refillMode() == WithdrawalSettings.RefillMode.OFF
                || (!confirmed && owner.tickCount > deadline)
                || (!owner.getItemInHand(hand).isEmpty() && (confirmed
                        || !ItemStack.isSameItemSameComponents(owner.getItemInHand(hand), sample)))) {
            cancel();
            return false;
        }
        return true;
    }

    // Fallback for uses whose depletion is only reported by the server. Predicted
    // refills use an ordinary SWAP; vanilla remains authoritative if use is rejected.
    public static void inventoryUpdate(Minecraft mc, int slot, ItemStack received) {
        (slot == Inventory.SLOT_OFFHAND ? OFFHAND : MAIN).confirmSlot(mc, slot, received);
    }

    private void confirmSlot(Minecraft mc, int slot, ItemStack received) {
        if (owner == null || slot != target || !active(mc)) return;
        // Earlier placements from a fast burst can still be arriving with a positive count.
        // A different item (for example an empty bottle) invalidates the request in active().
        if (!received.isEmpty() || !owner.getItemInHand(hand).isEmpty()) return;
        confirmed = true;
        if (ClientReservations.SETTINGS.refillMode() == WithdrawalSettings.RefillMode.INSTANT || pressed) move(mc);
    }

    public static boolean interceptUse(Minecraft mc, boolean freshPress) {
        return MAIN.tryUse(mc, freshPress) || OFFHAND.tryUse(mc, freshPress);
    }

    private boolean tryUse(Minecraft mc, boolean freshPress) {
        if (!active(mc) || !owner.getItemInHand(hand).isEmpty()
                || ClientReservations.SETTINGS.refillMode() != WithdrawalSettings.RefillMode.RIGHT_CLICK) return false;
        if (source(owner.getInventory(), ClientReservations.store(mc), target, sample) < 0) {
            cancel();
            return false;
        }
        if (freshPress) {
            pressed = true;
            move(mc);
        }
        return true;
    }

    static int source(Inventory inventory, Reservations homes, int target, ItemStack sample) {
        if (sample.isEmpty() || !inventory.getItem(target).isEmpty() || homes.rank(target, sample) > ReservationRule.ORDINARY)
            return -1;
        int backpack = largestSource(inventory, homes, sample, Inventory.SELECTION_SIZE, Inventory.INVENTORY_SIZE);
        if (backpack >= 0) return backpack;
        return largestSource(inventory, homes, sample, 0, Inventory.SELECTION_SIZE);
    }

    private static int largestSource(Inventory inventory, Reservations homes, ItemStack sample, int start, int end) {
        int best = -1;
        for (int i = start; i < end; i++) {
            if (i == inventory.getSelectedSlot() || homes.rule(i) != null) continue;
            var stack = inventory.getItem(i);
            if (ItemStack.isSameItemSameComponents(sample, stack)
                    && (best < 0 || stack.getCount() > inventory.getItem(best).getCount())) best = i;
        }
        return best;
    }

    private void move(Minecraft mc) {
        var player = owner;
        int destination = target;
        int donor = source(player.getInventory(), ClientReservations.store(mc), target, sample);
        cancel();
        if (donor < 0) return;
        int menuSlot = player.inventoryMenu.findSlot(player.getInventory(), donor).orElse(-1);
        if (menuSlot < 0) return;
        sendingSwap = true;
        try {
            mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, menuSlot, destination, ContainerInput.SWAP, player);
        } finally {
            sendingSwap = false;
        }
    }
}
