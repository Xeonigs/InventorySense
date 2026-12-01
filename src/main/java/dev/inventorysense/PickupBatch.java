package dev.inventorysense;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ArmorSlot;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.LinkedList;

/** Matches local pickup notifications to server-reported increases in player inventory slots. */
public final class PickupBatch {
    public interface Session {
        boolean inventorysense$isRoutingPickup();
        void inventorysense$cancelPickups();
        void inventorysense$forgetSlot(int menuSlot);
        ItemStack[] inventorysense$preview();
    }
    public interface Click {
        void send(int menuSlot, int button, ContainerInput action);
        default void pickup(int menuSlot, int button) { send(menuSlot, button, ContainerInput.PICKUP); }
    }
    private static final int MAX_AGE = 20;
    private record Receipt(ItemStack remaining, int expires, boolean offhandEligible) {}
    private record Gain(ItemStack contents, int count, int expires, int forOffhand) {}
    private final ArrayDeque<Receipt> receipts = new ArrayDeque<>();
    private final Gain[] gains = new Gain[Reservations.SIZE];
    // Slot increases can precede the pickup notice. Each unit can be matched only once.
    private record Increase(int slot, ItemStack contents, int count, int expires, boolean landedInEmptySlot) {
        Increase remaining(ItemStack stack, int units) {
            return new Increase(slot, stack, units, expires, landedInEmptySlot);
        }
    }
    private final LinkedList<Increase> increases = new LinkedList<>();

    // Vanilla need not echo a successful click. Keep its expected result briefly so
    // corrections to the two slots can be interpreted together, even in separate packets.
    private static final class PendingSwap {
        final int from, to, expires;
        final ItemStack moved;
        ItemStack reportedSource, reportedTarget;
        int lastReport;

        PendingSwap(int from, int to, ItemStack moved, int expires) {
            this.from = from;
            this.to = to;
            this.moved = moved.copy();
            this.expires = expires;
        }

        boolean touches(int slot) { return slot == from || slot == to; }
    }
    private final ArrayList<PendingSwap> swaps = new ArrayList<>();
    private int tick;
    private boolean changed;
    private boolean justConfirmed;
    private int routeAfter;

    public void collected(ItemStack item, int amount, boolean offhandEligible) {
        if (item.isEmpty() || amount <= 0) return;
        receipts.addLast(new Receipt(item.copyWithCount(amount), tick + MAX_AGE, offhandEligible));
        // Preserve arrival order if several slots gained the same kind of item.
        for (int n = increases.size(); n > 0; n--) match(increases.removeFirst());
    }

    public void updated(int index, ItemStack before, ItemStack after) {
        if (index < 0 || index > Inventory.SLOT_OFFHAND) return;
        for (PendingSwap swap : swaps) {
            if (!swap.touches(index)) continue;
            if (index == swap.from) swap.reportedSource = after.copy();
            else swap.reportedTarget = after.copy();
            swap.lastReport = tick;
            return;
        }
        recordChange(index, before, after);
    }

    private void schedule() {
        // A steady stream of pickups must not keep postponing already confirmed items.
        if (!changed) routeAfter = tick + 1;
        changed = true;
    }

    private void recordChange(int index, ItemStack before, ItemStack after) {
        // Armor updates confirm equipment moves. Vanilla ground pickups cannot land in worn slots.
        if (index >= Inventory.INVENTORY_SIZE && index != Inventory.SLOT_OFFHAND) return;
        if (ItemStack.matches(before, after)) return;
        schedule();
        Gain prior = gains[index];
        gains[index] = null;
        int growth = after.getCount() - before.getCount();
        boolean growing = growth > 0 && (before.isEmpty() || ItemStack.isSameItemSameComponents(before, after));
        if (!growing) {
            increases.removeIf(increase -> increase.slot() == index);
            return;
        }
        rebaseIncreases(index, before, after);
        if (prior != null && ItemStack.matches(prior.contents(), before))
            gains[index] = new Gain(after.copy(), prior.count(), prior.expires(), prior.forOffhand());
        match(new Increase(index, after.copy(), growth, tick + MAX_AGE, before.isEmpty()));
    }

    private void match(Increase increase) {
        int left = increase.count();
        int forOffhand = 0;
        for (var it = receipts.iterator(); it.hasNext() && left > 0;) {
            Receipt receipt = it.next();
            if (!ItemStack.isSameItemSameComponents(receipt.remaining(), increase.contents())) continue;
            int count = Math.min(left, receipt.remaining().getCount());
            left -= count;
            if (receipt.offhandEligible()) forOffhand += count;
            receipt.remaining().shrink(count);
            if (receipt.remaining().isEmpty()) it.remove();
        }
        if (left > 0) increases.addLast(increase.remaining(increase.contents(), left));
        int confirmed = increase.count() - left;
        // A vanilla merge consumes its share of the pickup but stays where the player kept the stack.
        if (confirmed > 0 && increase.landedInEmptySlot() && increase.slot() != Inventory.SLOT_OFFHAND) {
            justConfirmed = true;
            Gain old = gains[increase.slot()];
            gains[increase.slot()] = new Gain(increase.contents(), confirmed + (old == null ? 0 : old.count()),
                    old == null ? increase.expires() : old.expires(), forOffhand + (old == null ? 0 : old.forOffhand()));
            schedule();
        }
    }

    public void droppedFrom(int index) {
        gains[index] = null;
        increases.removeIf(increase -> increase.slot() == index);
        swaps.removeIf(swap -> swap.touches(index));
    }

    // Keep each change in arrival order, with its original eligibility and expiry, until matched.
    private void rebaseIncreases(int index, ItemStack before, ItemStack after) {
        int available = after.getCount();
        for (var it = increases.listIterator(); it.hasNext();) {
            Increase increase = it.next();
            if (increase.slot() != index) continue;
            if (available > 0 && ItemStack.matches(increase.contents(), before)
                    && ItemStack.isSameItemSameComponents(before, after)) {
                int keep = Math.min(available, increase.count());
                it.set(increase.remaining(after.copy(), keep));
                available -= keep;
            } else it.remove();
        }
    }

    private boolean hasReceipt(ItemStack item) {
        return !item.isEmpty() && receipts.stream().anyMatch(r -> ItemStack.isSameItemSameComponents(r.remaining(), item));
    }

    private void settleSwaps() {
        for (var it = swaps.iterator(); it.hasNext();) {
            PendingSwap swap = it.next();
            boolean expired = tick >= swap.expires;
            boolean bothReported = swap.reportedSource != null && swap.reportedTarget != null;
            boolean settledTarget = bothReported && ItemStack.matches(swap.reportedTarget, swap.moved);
            boolean differentPickup = swap.reportedSource != null && hasReceipt(swap.reportedSource)
                    && !ItemStack.isSameItemSameComponents(swap.reportedSource, swap.moved);
            if (!expired && !settledTarget && !differentPickup && (tick - swap.lastReport < 1 ||
                    (!bothReported && (swap.reportedSource == null || !hasReceipt(swap.reportedSource))))) continue;
            it.remove();
            ItemStack source = swap.reportedSource == null ? ItemStack.EMPTY : swap.reportedSource;
            ItemStack target = swap.reportedTarget == null ? swap.moved : swap.reportedTarget;
            int returned = 0;
            if (bothReported && !expired && ItemStack.isSameItemSameComponents(source, swap.moved)) {
                int atTarget = ItemStack.isSameItemSameComponents(target, swap.moved) ? target.getCount() : 0;
                returned = Math.min(source.getCount(), Math.max(0, swap.moved.getCount() - atTarget));
                if (swap.to == Inventory.SLOT_OFFHAND && target.isEmpty()) {
                    // A consumed totem and a freshly collected spare can resemble a rollback.
                    // Match known new units to their receipts before retrying any returned units.
                    int newUnits = receipts.stream().filter(r -> ItemStack.isSameItemSameComponents(r.remaining(), source))
                            .mapToInt(r -> r.remaining().getCount()).sum();
                    returned = Math.min(returned, Math.max(0, source.getCount() - newUnits));
                }
            }
            // A rollback returns already-confirmed units. A second stack at the source
            // while the first remains at the target requires a separate pickup receipt.
            ItemStack known = source.copyWithCount(returned);
            if (swap.reportedTarget != null && !ItemStack.matches(swap.moved, target)) {
                // A different item may have landed in the apparently empty destination.
                recordChange(swap.to, swap.moved, ItemStack.EMPTY);
                ItemStack baseline = ItemStack.isSameItemSameComponents(target, swap.moved) ? swap.moved : ItemStack.EMPTY;
                recordChange(swap.to, baseline, target);
            }
            if (returned > 0) {
                int forOffhand = swap.to == Inventory.SLOT_OFFHAND ? returned : 0;
                gains[swap.from] = new Gain(known, returned, swap.expires, forOffhand);
                schedule();
            }
            if (swap.reportedSource != null) recordChange(swap.from, known, source);
        }
    }

    public void tickReceipt() {
        tick++;
        while (!receipts.isEmpty() && receipts.getFirst().expires() <= tick) receipts.removeFirst();
        increases.removeIf(increase -> increase.expires() <= tick);
        // Pending moves expire at this tick. Confirmed gains get one final routing
        // tick so a blocked cycle is not discarded before its slots reconcile.
        for (int i = 0; i < gains.length; i++)
            if (gains[i] != null && gains[i].expires() < tick) gains[i] = null;
        settleSwaps();
    }

    public boolean hasGains() {
        for (Gain gain : gains) if (gain != null) return true;
        return false;
    }

    public boolean ready() { return changed && tick >= routeAfter && hasGains(); }

    public boolean finished() { return receipts.isEmpty() && increases.isEmpty() && swaps.isEmpty() && !hasGains(); }

    public void clear() {
        Arrays.fill(gains, null);
        receipts.clear();
        increases.clear();
        swaps.clear();
        tick = 0;
        changed = false;
        justConfirmed = false;
    }

    public void route(Player player, AbstractContainerMenu menu, Reservations homes, Click click, Runnable useHeld) {
        if (!changed) return;
        if (!menu.getCarried().isEmpty()) { clear(); return; }
        Plan plan = plan(player, menu, homes);
        // Packet routing may still be awaiting the server's view of these slots.
        // Preserve the new gains until those earlier moves have reconciled.
        for (Step step : plan.moves()) {
            int from = step instanceof Transfer move ? move.source().getContainerSlot()
                    : ((OffhandTransfer) step).source().getContainerSlot();
            int to = step instanceof Transfer move ? move.target().getContainerSlot() : Inventory.SLOT_OFFHAND;
            if (swaps.stream().anyMatch(s -> s.touches(from) || s.touches(to))) return;
        }
        apply(plan, player, menu, homes, click, useHeld);
    }

    /** Called after vanilla has applied the packet, including every slot in a full snapshot. */
    public boolean takeImmediateCandidate() {
        settleSwaps();
        boolean confirmed = justConfirmed;
        justConfirmed = false;
        return confirmed && changed && hasGains();
    }

    public void routeImmediate(Player player, AbstractContainerMenu menu, Reservations homes, Click click, Runnable useHeld) {
        if (!menu.getCarried().isEmpty()) return;
        Plan plan = plan(player, menu, homes);
        // Only independent, whole-stack moves use the packet fast path. Merges,
        // cycles and slots awaiting a correction remain on the one-tick path.
        var touched = new java.util.BitSet();
        for (Step step : plan.moves()) {
            int from, to;
            if (step instanceof Transfer move) {
                from = move.source().getContainerSlot();
                to = move.target().getContainerSlot();
                if (!move.wholeToTrackedHome() || homes.rank(to, move.targetAfter()) >= ReservationRule.ORDINARY) return;
            } else if (step instanceof OffhandTransfer move) {
                from = move.source().getContainerSlot();
                to = Inventory.SLOT_OFFHAND;
                if (!move.sourceAfter().isEmpty() || !player.getInventory().getItem(to).isEmpty()) return;
            } else return;
            if (touched.get(from) || touched.get(to) || swaps.stream().anyMatch(s -> s.touches(from) || s.touches(to))) return;
            touched.set(from);
            touched.set(to);
        }
        if (plan.moves().isEmpty()) return;
        apply(plan, player, menu, homes, click, useHeld);
    }

    private void apply(Plan plan, Player player, AbstractContainerMenu menu, Reservations homes, Click click, Runnable useHeld) {
        Gain[] original = gains.clone();
        changed = false;
        Arrays.fill(gains, null);
        for (Step step : plan.moves()) {
            PendingSwap expected = null;
            if (step instanceof Transfer transfer) {
                int from = transfer.source().getContainerSlot();
                int to = transfer.target().getContainerSlot();
                swaps.removeIf(swap -> swap.touches(from) || swap.touches(to));
                rebaseIncreases(from, transfer.source().getItem(), transfer.sourceAfter());
                rebaseIncreases(to, transfer.target().getItem(), transfer.targetAfter());
                if (transfer.wholeToEmptySlot()) {
                    int expires = original[from] == null ? tick + MAX_AGE : original[from].expires();
                    expected = new PendingSwap(from, to, transfer.targetAfter(), expires);
                }
            } else if (step instanceof OffhandTransfer transfer) {
                int from = transfer.source().getContainerSlot();
                swaps.removeIf(swap -> swap.touches(from) || swap.touches(Inventory.SLOT_OFFHAND));
                rebaseIncreases(from, transfer.source().getItem(), transfer.sourceAfter());
                ItemStack offhand = player.getInventory().getItem(Inventory.SLOT_OFFHAND);
                rebaseIncreases(Inventory.SLOT_OFFHAND, offhand, transfer.targetAfter());
                if (transfer.sourceAfter().isEmpty() && offhand.isEmpty()) {
                    int expires = original[from] == null ? tick + MAX_AGE : original[from].expires();
                    expected = new PendingSwap(from, Inventory.SLOT_OFFHAND, transfer.targetAfter(), expires);
                }
            }
            if (!step.apply(player, menu, homes, click, useHeld)) return;
            if (expected != null) swaps.add(expected);
        }
        System.arraycopy(plan.remaining(), 0, gains, 0, gains.length);
    }

    /** Render-only view. Computing it neither consumes pickup receipts nor performs inventory clicks. */
    public ItemStack[] preview(Player player, AbstractContainerMenu menu, Reservations homes) {
        if (!changed || !hasGains() || !menu.getCarried().isEmpty()) return null;
        Plan plan = plan(player, menu, homes);
        if (plan.moves().isEmpty()) return null;
        ItemStack[] shown = plan.contents();
        for (int i = 0; i < shown.length; i++) {
            if (shown[i] != null && ItemStack.matches(shown[i], player.getInventory().getItem(i))) shown[i] = null;
        }
        return shown;
    }

    private interface Step {
        boolean apply(Player player, AbstractContainerMenu menu, Reservations homes, Click click, Runnable useHeld);
    }

    private record Plan(ItemStack[] contents, Gain[] remaining, ArrayList<Step> moves) {}

    private record OffhandTransfer(Slot source, int count, ItemStack sourceAfter, ItemStack targetAfter) implements Step {
        public boolean apply(Player player, AbstractContainerMenu menu, Reservations homes, Click click, Runnable useHeld) {
            return OffhandReservations.move(player, menu, source, count, homes, click) && menu.getCarried().isEmpty()
                    && ItemStack.matches(sourceAfter, source.getItem())
                    && ItemStack.matches(targetAfter, player.getInventory().getItem(Inventory.SLOT_OFFHAND));
        }
    }

    private record Transfer(Slot source, Slot target, int count, boolean swap, ItemStack sourceAfter, ItemStack targetAfter) implements Step {
        boolean wholeToEmptySlot() {
            return !swap && sourceAfter.isEmpty() && !target.hasItem();
        }

        boolean wholeToTrackedHome() {
            return wholeToEmptySlot() && (target instanceof ArmorSlot
                    || Inventory.isHotbarSlot(source.getContainerSlot()) || Inventory.isHotbarSlot(target.getContainerSlot()));
        }

        public boolean apply(Player player, AbstractContainerMenu menu, Reservations homes, Click click, Runnable useHeld) {
            if (target instanceof ArmorSlot && !(menu instanceof InventoryMenu))
                ArmorReservations.equipFromHand(player, menu, source, click, useHeld);
            else if (!swap) move(source, target, count, click);
            else swapWhole(source, target, click);
            return menu.getCarried().isEmpty() && ItemStack.matches(sourceAfter, source.getItem())
                    && ItemStack.matches(targetAfter, target.getItem());
        }
    }

    private Plan plan(Player player, AbstractContainerMenu menu, Reservations homes) {
        var moves = new ArrayList<Step>();
        Gain[] remaining = new Gain[gains.length];
        ItemStack[] contents = new ItemStack[gains.length];

        int offhand = Inventory.SLOT_OFFHAND;
        contents[offhand] = player.getInventory().getItem(offhand).copy();
        Slot[] slots = new Slot[gains.length];
        for (Slot slot : menu.slots) {
            if (Routing.playerSlot(slot, player.getInventory()) && slot.isActive())
                slots[slot.getContainerSlot()] = slot;
        }
        int[] fresh = new int[gains.length];
        int[] expires = new int[gains.length];
        int[] forOffhand = new int[gains.length];
        for (int i = 0; i < fresh.length; i++) {
            if (slots[i] == null) continue;
            contents[i] = slots[i].getItem().copy();
            if (gains[i] != null && ItemStack.matches(gains[i].contents(), contents[i])) {
                fresh[i] = gains[i].count();
                forOffhand[i] = gains[i].forOffhand();
                expires[i] = gains[i].expires();
            }
        }

        // A newly collected stack can free a home needed by another pickup in this same batch.
        boolean moved;
        do {
            moved = false;
            for (int from = 0; from < slots.length; from++) {
                if (fresh[from] == 0) continue;
                Slot source = slots[from];
                ItemStack item = contents[from];
                Slot armor = ArmorReservations.destination(player, menu, homes, item);
                if (armor != null && contents[armor.getContainerSlot()] == null) {
                    ItemStack equipped = item.copyWithCount(1);
                    contents[armor.getContainerSlot()] = equipped;
                    contents[from] = item.copyWithCount(item.getCount() - 1);
                    moves.add(new Transfer(source, armor, 1, false, contents[from], equipped));
                    fresh[from]--;
                    forOffhand[from] = Math.min(forOffhand[from], fresh[from]);
                    moved = true;
                    continue;
                }
                int toOffhand = Math.min(forOffhand[from], OffhandReservations.capacity(homes, item, contents[offhand]));
                if (toOffhand > 0 && source.mayPickup(player)) {
                    contents[offhand] = item.copyWithCount(contents[offhand].getCount() + toOffhand);
                    contents[from] = item.copyWithCount(item.getCount() - toOffhand);
                    moves.add(new OffhandTransfer(source, toOffhand, contents[from], contents[offhand]));
                    fresh[from] -= toOffhand;
                    forOffhand[from] -= toOffhand;
                    moved = true;
                    continue;
                }
                forOffhand[from] = 0;
                int sourceRank = homes.rank(from, item);
                if (sourceRank == 0 || !source.mayPickup(player)) continue;

                int target = bestDestination(slots, contents, homes, item, sourceRank);
                if (target >= 0) {
                    int count = Math.min(fresh[from], capacity(slots[target], contents[target], item));
                    contents[from] = item.copyWithCount(item.getCount() - count);
                    if (!contents[from].isEmpty()) contents[from].setPopTime(0);
                    contents[target] = item.copyWithCount(contents[target].getCount() + count);
                    moves.add(new Transfer(source, slots[target], count, false, contents[from], contents[target]));
                    fresh[from] -= count;
                    expires[target] = fresh[target] == 0 ? expires[from] : Math.min(expires[target], expires[from]);
                    fresh[target] += count;
                    moved = true;
                } else if (fresh[from] == item.getCount()) {
                    int other = freshStackInHome(player, slots, contents, homes, fresh, from);
                    if (other >= 0) {
                        contents[from] = contents[other];
                        contents[other] = item;
                        moves.add(new Transfer(source, slots[other], 0, true, contents[from], contents[other]));
                        expires[from] = expires[other];
                        fresh[from] = fresh[other];
                        fresh[other] = 0;
                        forOffhand[from] = forOffhand[other];
                        forOffhand[other] = 0;
                        moved = true;
                    }
                }
            }
        } while (moved);
        // Keep a blocked pickup eligible if another slot update frees its home shortly afterwards.
        for (int i = 0; i < fresh.length; i++) {
            if (fresh[i] > 0 && homes.rank(i, contents[i]) != 0)
                remaining[i] = new Gain(contents[i], fresh[i], expires[i], 0);
        }
        return new Plan(contents, remaining, moves);
    }

    private static boolean hotbarSwap(Slot source, Slot target, Click click) {
        if (target.getContainerSlot() < 9) click.send(source.index, target.getContainerSlot(), ContainerInput.SWAP);
        else if (source.getContainerSlot() < 9) click.send(target.index, source.getContainerSlot(), ContainerInput.SWAP);
        else return false;
        return true;
    }

    private static void swapWhole(Slot source, Slot target, Click click) {
        if (hotbarSwap(source, target, click)) return;
        // Use a hotbar slot as temporary storage, restoring it in the same call.
        // Unlike cursor clicks, every intermediate server correction has an empty
        // cursor, so a stale snapshot cannot cancel the rest of the pickup batch.
        click.send(source.index, 0, ContainerInput.SWAP);
        click.send(target.index, 0, ContainerInput.SWAP);
        click.send(source.index, 0, ContainerInput.SWAP);
    }

    private static int bestDestination(Slot[] slots, ItemStack[] contents, Reservations homes, ItemStack item, int sourceRank) {
        int best = Integer.MAX_VALUE;
        int target = -1;
        for (int i = 0; i < slots.length; i++) {
            Slot slot = slots[i];
            if (slot == null || !slot.mayPlace(item) || capacity(slot, contents[i], item) == 0) continue;
            int targetRank = homes.rank(i, item);
            if (targetRank >= sourceRank) continue;
            int score = targetRank * 2 + (contents[i].isEmpty() ? 1 : 0);
            if (score < best) {
                target = i;
                best = score;
            }
        }
        return target;
    }

    // With no free space, new drops can occupy each other's homes. Each swap settles one
    // stack, and the displaced fresh stack is reconsidered on the next pass.
    private static int freshStackInHome(Player player, Slot[] slots, ItemStack[] contents, Reservations homes, int[] fresh, int from) {
        Slot source = slots[from];
        ItemStack item = contents[from];
        if (item.has(DataComponents.BUNDLE_CONTENTS)) return -1;
        for (int i = 0; i < slots.length; i++) {
            if (i == from || fresh[i] == 0) continue;
            Slot other = slots[i];
            ItemStack displaced = contents[i];
            if (fresh[i] != displaced.getCount() || displaced.has(DataComponents.BUNDLE_CONTENTS)) continue;
            int targetRank = homes.rank(i, item);
            if (targetRank >= ReservationRule.ORDINARY || targetRank >= homes.rank(from, item)
                    || homes.rank(i, displaced) < ReservationRule.ORDINARY) continue;
            if (other.mayPickup(player)
                    && other.mayPlace(item) && source.mayPlace(displaced)) return i;
        }
        return -1;
    }

    private static int capacity(Slot slot, ItemStack current, ItemStack item) {
        if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, item)) return 0;
        return Math.max(0, slot.getMaxStackSize(item) - current.getCount());
    }

    static void move(Slot source, Slot target, int amount, Click click) {
        int size = source.getItem().getCount();
        int space = capacity(target, target.getItem(), source.getItem());
        if (amount == size && !target.hasItem()) {
            swapWhole(source, target, click);
            return;
        }
        // Always return to the source: the server may already have another pickup
        // in a destination that is still empty in our local snapshot.
        if (amount == size || amount == space) {
            click.pickup(source.index, 0);
            click.pickup(target.index, 0);
            click.pickup(source.index, 0);
            return;
        }
        // A late receipt may confirm only part of a stack that landed in an empty slot.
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
