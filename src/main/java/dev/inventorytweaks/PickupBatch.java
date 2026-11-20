package dev.inventorytweaks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayDeque;
import java.util.Arrays;

/** Matches local pickup notifications to server-reported increases in player inventory slots. */
public final class PickupBatch {
    public interface Session { void inventorytweaks$cancelPickups(); }
    public interface Click {
        void send(int menuSlot, int button, ContainerInput action);
        default void pickup(int menuSlot, int button) { send(menuSlot, button, ContainerInput.PICKUP); }
    }
    private static final int MAX_AGE = 20;
    private record Receipt(ItemStack remaining, int expires) {}
    private record Gain(ItemStack contents, int count, int expires) {}
    private final ArrayDeque<Receipt> receipts = new ArrayDeque<>();
    private final Gain[] gains = new Gain[Reservations.SIZE];
    private int tick;
    private boolean changed;
    private int routeAfter;
    private int firstChange;

    public void collected(ItemStack item, int amount) {
        if (!item.isEmpty() && amount > 0) receipts.addLast(new Receipt(item.copyWithCount(amount), tick + MAX_AGE));
    }

    public void updated(int index, ItemStack before, ItemStack after) {
        if (index < 0 || index >= gains.length || ItemStack.matches(before, after)) return;
        Gain prior = gains[index];
        gains[index] = null;
        if (!changed) firstChange = tick;
        changed = true;
        // Let neighboring slot updates arrive together, even when they span client ticks.
        // A continuous stream of updates must still give already confirmed pickups a turn.
        routeAfter = Math.min(tick + 2, firstChange + 5);
        if (after.isEmpty() || (!before.isEmpty() && !ItemStack.isSameItemSameComponents(before, after))) return;
        int increase = after.getCount() - before.getCount();
        if (increase <= 0) return;
        int confirmed = 0;
        for (var it = receipts.iterator(); it.hasNext() && confirmed < increase;) {
            ItemStack remaining = it.next().remaining();
            if (!ItemStack.isSameItemSameComponents(remaining, after)) continue;
            int count = Math.min(remaining.getCount(), increase - confirmed);
            confirmed += count;
            remaining.shrink(count);
            if (remaining.isEmpty()) it.remove();
        }
        boolean keepPrior = prior != null && ItemStack.matches(prior.contents(), before);
        if (confirmed > 0 || keepPrior)
            gains[index] = new Gain(after.copy(), confirmed + (keepPrior ? prior.count() : 0),
                    keepPrior ? prior.expires() : tick + MAX_AGE);
    }

    public void tickReceipt() {
        tick++;
        while (!receipts.isEmpty() && receipts.getFirst().expires() <= tick) receipts.removeFirst();
        for (int i = 0; i < gains.length; i++)
            if (gains[i] != null && gains[i].expires() <= tick) gains[i] = null;
    }

    public boolean hasGains() {
        for (Gain gain : gains) if (gain != null) return true;
        return false;
    }

    public boolean ready() { return changed && tick >= routeAfter && hasGains(); }

    public boolean finished() { return receipts.isEmpty() && !hasGains(); }

    public void clear() {
        Arrays.fill(gains, null);
        receipts.clear();
        tick = 0;
        changed = false;
    }

    public void route(Player player, AbstractContainerMenu menu, Reservations homes, Click click) {
        if (!changed) return;
        changed = false;
        Gain[] batch = gains.clone();
        Arrays.fill(gains, null);
        if (!menu.getCarried().isEmpty()) { clear(); return; }

        Slot[] slots = new Slot[batch.length];
        for (Slot slot : menu.slots) {
            if (Routing.playerSlot(slot, player.getInventory()) && slot.isActive())
                slots[slot.getContainerSlot()] = slot;
        }
        int[] fresh = new int[batch.length];
        int[] expires = new int[batch.length];
        for (int i = 0; i < fresh.length; i++) {
            if (batch[i] != null && slots[i] != null && ItemStack.matches(batch[i].contents(), slots[i].getItem())) {
                fresh[i] = batch[i].count();
                expires[i] = batch[i].expires();
            }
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
                    expires[target] = fresh[target] == 0 ? expires[from] : Math.min(expires[target], expires[from]);
                    fresh[target] += count;
                    moved = true;
                } else if (fresh[from] == item.getCount()) {
                    int other = freshStackInHome(player, slots, homes, fresh, from);
                    if (other >= 0) {
                        ItemStack displaced = slots[other].getItem().copy();
                        if (!hotbarSwap(source, slots[other], click)) {
                            click.pickup(source.index, 0);
                            click.pickup(slots[other].index, 0);
                            click.pickup(source.index, 0);
                        }
                        if (!ItemStack.matches(displaced, source.getItem()) || !menu.getCarried().isEmpty()) return;
                        expires[from] = expires[other];
                        fresh[from] = fresh[other];
                        fresh[other] = 0;
                        moved = true;
                    }
                }
            }
        } while (moved);
        // Keep a blocked pickup eligible if another slot update frees its home shortly afterwards.
        for (int i = 0; i < fresh.length; i++) {
            if (fresh[i] > 0 && rank(homes.icon(i), slots[i].getItem()) != 0)
                gains[i] = new Gain(slots[i].getItem().copy(), fresh[i], expires[i]);
        }
    }

    private static boolean hotbarSwap(Slot source, Slot target, Click click) {
        if (target.getContainerSlot() < 9) click.send(source.index, target.getContainerSlot(), ContainerInput.SWAP);
        else if (source.getContainerSlot() < 9) click.send(target.index, source.getContainerSlot(), ContainerInput.SWAP);
        else return false;
        return true;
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
        if (amount == size && !target.hasItem() && hotbarSwap(source, target, click)) return;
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
