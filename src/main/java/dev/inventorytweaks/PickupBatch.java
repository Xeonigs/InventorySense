package dev.inventorytweaks;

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

/** Matches local pickup notifications to server-reported increases in player inventory slots. */
public final class PickupBatch {
    public interface Session {
        void inventorytweaks$cancelPickups();
        ItemStack[] inventorytweaks$preview();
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
    private int tick;
    private boolean changed;
    private int routeAfter;
    private int firstChange;

    public void collected(ItemStack item, int amount, boolean offhandEligible) {
        if (!item.isEmpty() && amount > 0) receipts.addLast(new Receipt(item.copyWithCount(amount), tick + MAX_AGE, offhandEligible));
    }

    public void updated(int index, ItemStack before, ItemStack after) {
        boolean offhand = index == Inventory.SLOT_OFFHAND;
        if (index < 0 || (!offhand && index >= Inventory.INVENTORY_SIZE) || ItemStack.matches(before, after)) return;
        Gain prior = gains[index];
        gains[index] = null;
        if (!offhand) {
            if (!changed) firstChange = tick;
            changed = true;
            // Coalesce neighboring updates without indefinitely delaying confirmed pickups.
            routeAfter = Math.min(tick + 2, firstChange + 5);
        }
        if (after.isEmpty() || (!before.isEmpty() && !ItemStack.isSameItemSameComponents(before, after))) return;
        int increase = after.getCount() - before.getCount();
        if (increase <= 0) return;
        int confirmed = 0;
        int forOffhand = 0;
        for (var it = receipts.iterator(); it.hasNext() && confirmed < increase;) {
            Receipt receipt = it.next();
            ItemStack remaining = receipt.remaining();
            if (!ItemStack.isSameItemSameComponents(remaining, after)) continue;
            int count = Math.min(remaining.getCount(), increase - confirmed);
            confirmed += count;
            if (receipt.offhandEligible()) forOffhand += count;
            remaining.shrink(count);
            if (remaining.isEmpty()) it.remove();
        }
        // Vanilla can merge a pickup directly into the offhand. Consume its receipt,
        // but never treat the hand itself as a source for automatic transfers.
        if (offhand) return;
        boolean keepPrior = prior != null && ItemStack.matches(prior.contents(), before);
        if (confirmed > 0 || keepPrior)
            gains[index] = new Gain(after.copy(), confirmed + (keepPrior ? prior.count() : 0),
                    keepPrior ? prior.expires() : tick + MAX_AGE, forOffhand + (keepPrior ? prior.forOffhand() : 0));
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

    public void route(Player player, AbstractContainerMenu menu, Reservations homes, Click click, Runnable useHeld) {
        if (!changed) return;
        if (!menu.getCarried().isEmpty()) { clear(); return; }
        Plan plan = plan(player, menu, homes);
        changed = false;
        Arrays.fill(gains, null);
        for (Step step : plan.moves()) {
            if (!step.apply(player, menu, homes, click, useHeld)) return;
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
        public boolean apply(Player player, AbstractContainerMenu menu, Reservations homes, Click click, Runnable useHeld) {
            if (target instanceof ArmorSlot && !(menu instanceof InventoryMenu))
                ArmorReservations.equipFromHand(player, menu, source, click, useHeld);
            else if (!swap) move(source, target, count, click);
            else if (!hotbarSwap(source, target, click)) {
                click.pickup(source.index, 0);
                click.pickup(target.index, 0);
                click.pickup(source.index, 0);
            }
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
