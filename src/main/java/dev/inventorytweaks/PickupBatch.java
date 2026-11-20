package dev.inventorytweaks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Correlates a local pickup notification with the inventory gains broadcast by ServerPlayer.take. */
public final class PickupBatch {
    public interface Session { void inventorytweaks$cancelPickups(); }
    public interface Click { void pickup(int menuSlot, int button); }
    private record Gain(ItemStack contents, int count) {}
    private final Gain[] gains = new Gain[Reservations.SIZE];
    private ItemStack receipt = ItemStack.EMPTY;
    private int age;
    private boolean hasGains;

    public void collected(ItemStack item, int amount) {
        receipt = item.isEmpty() || amount <= 0 ? ItemStack.EMPTY : item.copyWithCount(amount);
        age = 0;
    }

    public void updated(int index, ItemStack before, ItemStack after) {
        if (index < 0 || index >= gains.length || ItemStack.matches(before, after)) return;
        Gain prior = gains[index];
        gains[index] = null;
        if (receipt.isEmpty() || !ItemStack.isSameItemSameComponents(receipt, after)) return;
        if (!before.isEmpty() && !ItemStack.isSameItemSameComponents(before, after)) return;
        int added = Math.min(receipt.getCount(), after.getCount() - before.getCount());
        if (added <= 0) return;
        int existing = prior != null && ItemStack.matches(prior.contents(), before) ? prior.count() : 0;
        gains[index] = new Gain(after.copy(), existing + added);
        receipt.shrink(added);
        hasGains = true;
    }

    public void tickReceipt() {
        // Vanilla immediately follows a pickup with its slot updates. Allow for split network reads.
        if (!receipt.isEmpty() && ++age >= 20) receipt = ItemStack.EMPTY;
    }

    public boolean hasGains() { return hasGains; }

    public boolean finished() { return receipt.isEmpty() && !hasGains; }

    public void clear() {
        if (hasGains) java.util.Arrays.fill(gains, null);
        hasGains = false;
        receipt = ItemStack.EMPTY;
    }

    public void route(Player player, AbstractContainerMenu menu, Reservations homes, Click click) {
        if (!hasGains) return;
        Gain[] batch = gains.clone();
        java.util.Arrays.fill(gains, null);
        hasGains = false;
        if (!menu.getCarried().isEmpty()) return;

        Slot[] slots = new Slot[batch.length];
        for (Slot slot : menu.slots) {
            if (Routing.playerSlot(slot, player.getInventory()) && slot.isActive())
                slots[slot.getContainerSlot()] = slot;
        }
        int[] fresh = new int[batch.length];
        for (int i = 0; i < fresh.length; i++) {
            if (batch[i] != null && slots[i] != null && ItemStack.matches(batch[i].contents(), slots[i].getItem()))
                fresh[i] = batch[i].count();
        }

        // A newly collected stack can free a home needed by another pickup in this same batch.
        boolean moved;
        do {
            moved = false;
            for (int from = 0; from < slots.length; from++) {
                if (fresh[from] == 0) continue;
                Slot source = slots[from];
                ItemStack item = source.getItem();
                int sourceRank = rank(homes.icon(from), item);
                if (sourceRank == 0 || !source.mayPickup(player)) continue;

                int target = bestDestination(slots, homes, item, sourceRank);
                if (target >= 0) {
                    int count = Math.min(fresh[from], capacity(slots[target], item));
                    int before = item.getCount();
                    move(source, slots[target], count, click);
                    if (!menu.getCarried().isEmpty() || source.getItem().getCount() != before - count) return;
                    fresh[from] -= count;
                    fresh[target] += count;
                    moved = true;
                } else if (fresh[from] == item.getCount()) {
                    int other = freshStackInHome(player, slots, homes, fresh, from);
                    if (other >= 0) {
                        click.pickup(source.index, 0);
                        click.pickup(slots[other].index, 0);
                        click.pickup(source.index, 0);
                        fresh[from] = fresh[other];
                        fresh[other] = 0;
                        if (!menu.getCarried().isEmpty()) return;
                        moved = true;
                    }
                }
            }
        } while (moved);
    }

    private static int bestDestination(Slot[] slots, Reservations homes, ItemStack item, int sourceRank) {
        int best = Integer.MAX_VALUE;
        int target = -1;
        for (int i = 0; i < slots.length; i++) {
            Slot slot = slots[i];
            if (slot == null || !slot.mayPlace(item) || capacity(slot, item) == 0) continue;
            int targetRank = rank(homes.icon(i), item);
            if (targetRank >= sourceRank) continue;
            int score = targetRank * 2 + (slot.hasItem() ? 0 : 1);
            if (score < best) {
                target = i;
                best = score;
            }
        }
        return target;
    }

    // With no free space, new drops can occupy each other's homes. Each swap settles one
    // stack, and the displaced fresh stack is reconsidered on the next pass.
    private static int freshStackInHome(Player player, Slot[] slots, Reservations homes, int[] fresh, int from) {
        Slot source = slots[from];
        ItemStack item = source.getItem();
        if (item.has(DataComponents.BUNDLE_CONTENTS)) return -1;
        for (int i = 0; i < slots.length; i++) {
            if (i == from || fresh[i] == 0) continue;
            Slot other = slots[i];
            ItemStack displaced = other.getItem();
            if (fresh[i] != displaced.getCount() || displaced.has(DataComponents.BUNDLE_CONTENTS)) continue;
            if (!Reservations.matches(homes.icon(i), item) || Reservations.matches(homes.icon(i), displaced)) continue;
            if (other.mayPickup(player)
                    && other.mayPlace(item) && source.mayPlace(displaced)) return i;
        }
        return -1;
    }

    private static int rank(ItemStack pattern, ItemStack item) {
        if (pattern.isEmpty()) return 1;
        return Reservations.matches(pattern, item) ? 0 : 2;
    }

    private static int capacity(Slot slot, ItemStack item) {
        if (slot.hasItem() && !ItemStack.isSameItemSameComponents(slot.getItem(), item)) return 0;
        return Math.max(0, slot.getMaxStackSize(item) - slot.getItem().getCount());
    }

    private static void move(Slot source, Slot target, int amount, Click click) {
        int size = source.getItem().getCount();
        int space = capacity(target, source.getItem());
        // A full move, or a merge limited by the destination, takes only two or three clicks.
        if (amount == size || amount == space) {
            click.pickup(source.index, 0);
            click.pickup(target.index, 0);
            if (amount < size) click.pickup(source.index, 0);
            return;
        }
        // Leave the pre-pickup quantity in the original slot when vanilla merged a dropped stack.
        int half = (size + 1) / 2;
        int held = amount <= half ? half : size;
        click.pickup(source.index, amount <= half ? 1 : 0);
        if (held - amount < amount) {
            for (int i = 0; i < held - amount; i++) click.pickup(source.index, 1);
            click.pickup(target.index, 0);
        } else {
            for (int i = 0; i < amount; i++) click.pickup(target.index, 1);
            click.pickup(source.index, 0);
        }
    }
}
