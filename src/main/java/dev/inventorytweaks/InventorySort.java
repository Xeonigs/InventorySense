package dev.inventorytweaks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public final class InventorySort {
    private InventorySort() {}

    public enum Mode {
        ID("Item ID"), NAME("Name"), CUSTOM("Custom");
        public final String label;
        Mode(String label) { this.label = label; }
        Mode next() {
            return switch (this) { case ID -> NAME; case NAME -> CUSTOM; case CUSTOM -> ID; };
        }

        Comparator<ItemStack> order(List<String> priority) {
            Comparator<ItemStack> id = Comparator.comparing(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            Comparator<ItemStack> name = Comparator.comparing(stack -> stack.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
            return switch (this) {
                case ID -> id.thenComparing(name);
                case NAME -> name.thenComparing(id);
                case CUSTOM -> {
                    Map<String, Integer> ranks = new HashMap<>();
                    for (int i = 0; i < priority.size(); i++) ranks.putIfAbsent(priority.get(i), i);
                    yield Comparator.<ItemStack>comparingInt(stack -> ranks.getOrDefault(
                            BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), Integer.MAX_VALUE))
                            .thenComparing(id).thenComparing(name);
                }
            };
        }
    }

    private record Move(int from, int to, int merged) {
        Move(int from, int to) { this(from, to, 0); }
    }
    private record Home(int index, List<Integer> candidates, int bestRank) {}

    // Give the most specific homes first choice. If possible, reassign a flexible home
    // to another matching stack so two overlapping lists can both be filled.
    private static boolean assign(Home home, Home[] owners, boolean[] visited) {
        for (int source : home.candidates()) {
            if (!visited[source] && owners[source] == null) {
                owners[source] = home;
                return true;
            }
        }
        for (int source : home.candidates()) {
            if (visited[source]) continue;
            visited[source] = true;
            if (assign(owners[source], owners, visited)) {
                owners[source] = home;
                return true;
            }
        }
        return false;
    }

    public static Job plan(AbstractContainerMenu menu, Player player, boolean storage, Reservations homes,
                           Mode mode, List<String> priority) {
        if (!Routing.supported(menu) || !menu.getCarried().isEmpty() || (storage && menu instanceof InventoryMenu))
            return null;
        List<Slot> slots = menu.slots.stream().filter(slot -> slot.isActive() && (storage
                ? slot.container != player.getInventory() : Routing.playerSlot(slot, player.getInventory()))).toList();
        var expected = new ArrayList<ItemStack>();
        var ordinary = new ArrayList<Integer>();
        var reserved = new ArrayList<Integer>();
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            expected.add(slot.getItem().copy());
            if (homes == null || homes.rule(slot.getContainerSlot()) == null) ordinary.add(i);
            else reserved.add(i);
        }
        var layout = new ArrayList<>(expected);
        var moves = new ArrayDeque<Move>();
        var origins = fillHomes(slots, homes, ordinary, reserved, layout, moves);
        compactStacks(slots, homes, ordinary, reserved, origins, layout, moves);
        orderOrdinary(ordinary, layout, moves, mode.order(priority));
        return new Job(menu, slots, expected, moves);
    }

    private static List<Integer> fillHomes(List<Slot> slots, Reservations homes, List<Integer> ordinary,
                                           List<Integer> reserved, List<ItemStack> layout, Deque<Move> moves) {
        var available = new ArrayList<>(ordinary);
        available.addAll(reserved);
        var waiting = new ArrayList<Home>();
        Home[] owners = new Home[slots.size()];
        for (int dest : reserved) {
            Slot slot = slots.get(dest);
            int index = slot.getContainerSlot();
            List<Integer> choices = available.stream().filter(i -> !layout.get(i).isEmpty()
                    && homes.rank(index, layout.get(i)) < ReservationRule.ORDINARY && slot.mayPlace(layout.get(i)))
                    .sorted(Comparator.<Integer>comparingInt(i -> homes.rank(index, layout.get(i)))
                            .thenComparing(i -> i != dest)).toList();
            if (choices.isEmpty()) continue;
            var home = new Home(dest, choices, homes.rank(index, layout.get(choices.getFirst())));
            waiting.add(home);
        }
        // Claim exact homes first even when the only match is sitting in a broader home.
        // Among equally specific homes, keep existing matches before filling empty ones.
        waiting.sort(Comparator.comparingInt(Home::bestRank)
                .thenComparing(h -> h.candidates().getFirst() != h.index())
                .thenComparingInt(h -> h.candidates().size()));
        for (Home home : waiting) assign(home, owners, new boolean[slots.size()]);

        var origins = new ArrayList<Integer>();
        for (int i = 0; i < slots.size(); i++) origins.add(i);
        for (int i : available) {
            if (owners[i] == null) continue;
            int dest = owners[i].index();
            int from = origins.indexOf(i);
            if (from == dest) continue;
            if (!ItemStack.isSameItemSameComponents(layout.get(from), layout.get(dest))) {
                moves.add(new Move(from, dest));
                Collections.swap(layout, from, dest);
            }
            Collections.swap(origins, from, dest);
        }
        return origins;
    }

    private static void compactStacks(List<Slot> slots, Reservations homes, List<Integer> ordinary, List<Integer> reserved,
                                      List<Integer> origins, List<ItemStack> layout, Deque<Move> moves) {
        // Fill correct homes first, then pack ordinary slots. Never drain a correct home.
        var donors = new ArrayList<Integer>();
        var destinations = new ArrayList<Integer>();
        for (int i : reserved) {
            if (layout.get(i).isEmpty()) continue;
            if (homes.rank(slots.get(i).getContainerSlot(), layout.get(i)) < ReservationRule.ORDINARY) destinations.add(i);
            else donors.add(i);
        }
        var misplaced = new ArrayList<>(donors);
        donors.addAll(ordinary);
        destinations.addAll(ordinary);
        destinations.addAll(misplaced);
        for (int to : destinations) {
            donors.remove(Integer.valueOf(to));
            ItemStack stack = layout.get(to);
            if (stack.isEmpty() || !stack.isStackable()) continue;
            for (int from : donors) {
                int room = slots.get(to).getMaxStackSize(stack) - stack.getCount();
                if (room <= 0) break;
                ItemStack donor = layout.get(from);
                if (!ItemStack.isSameItemSameComponents(stack, donor)) continue;
                int amount = Math.min(room, donor.getCount());
                moves.add(new Move(from, to, amount));
                layout.set(from, donor.copyWithCount(donor.getCount() - amount));
                stack = stack.copyWithCount(stack.getCount() + amount);
                layout.set(to, stack);
            }
        }
        // If fixing a home displaced its occupant into another wrong home, use newly freed space.
        for (int from : misplaced) {
            if (origins.get(from) == from || layout.get(from).isEmpty()) continue;
            for (int to : ordinary) {
                if (!layout.get(to).isEmpty()) continue;
                moves.add(new Move(from, to));
                Collections.swap(layout, from, to);
                break;
            }
        }
    }

    private static void orderOrdinary(List<Integer> ordinary, List<ItemStack> layout, Deque<Move> moves,
                                      Comparator<ItemStack> byMode) {
        var order = byMode.thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed());
        var sorted = ordinary.stream().map(layout::get).filter(s -> !s.isEmpty()).sorted(order).toList();
        for (int i = 0; i < sorted.size(); i++) {
            int dest = ordinary.get(i);
            if (ItemStack.matches(layout.get(dest), sorted.get(i))) continue;
            int j = i + 1;
            while (!ItemStack.matches(layout.get(ordinary.get(j)), sorted.get(i))) j++;
            int from = ordinary.get(j);
            // Compatible stacks can exchange full/partial counts by filling the earlier slot.
            int merged = ItemStack.isSameItemSameComponents(layout.get(from), layout.get(dest))
                    ? layout.get(from).getCount() - layout.get(dest).getCount() : 0;
            moves.add(new Move(from, dest, merged));
            Collections.swap(layout, from, dest);
        }
    }

    public enum State { RUNNING, DONE, CHANGED }

    public static final class Job {
        private final AbstractContainerMenu menu;
        private final List<Slot> slots;
        private final List<ItemStack> expected;
        private final ArrayDeque<Move> moves;

        private Job(AbstractContainerMenu menu, List<Slot> slots, List<ItemStack> expected, ArrayDeque<Move> moves) {
            this.menu = menu;
            this.slots = slots;
            this.expected = expected;
            this.moves = moves;
        }

        public State execute(Player player, PickupBatch.Click click) {
            State state;
            do {
                state = step(player, click);
            } while (state == State.RUNNING);
            return state;
        }

        // End every step with an empty cursor. Recheck the entire section between steps:
        // a hopper, another player, or a server correction can change the layout.
        public State step(Player player, PickupBatch.Click click) {
            if (!menu.getCarried().isEmpty() || player.containerMenu != menu) return State.CHANGED;
            for (int i = 0; i < slots.size(); i++)
                if (!ItemStack.matches(slots.get(i).getItem(), expected.get(i))) return State.CHANGED;
            if (moves.isEmpty()) return State.DONE;
            Move move = moves.removeFirst();
            Slot from = slots.get(move.from()), to = slots.get(move.to());
            ItemStack incoming = expected.get(move.from()), displaced = expected.get(move.to());
            if (!from.mayPickup(player) || !to.mayPlace(incoming)) return State.CHANGED;
            ItemStack afterFrom = displaced, afterTo = incoming;
            if (move.merged() > 0) {
                if (!ItemStack.isSameItemSameComponents(incoming, displaced)
                        || to.getMaxStackSize(incoming) - displaced.getCount() < move.merged()) return State.CHANGED;
                afterTo = displaced.copyWithCount(displaced.getCount() + move.merged());
                afterFrom = incoming.copyWithCount(incoming.getCount() - move.merged());
            } else if (to.getMaxStackSize(incoming) < incoming.getCount()
                    || (!displaced.isEmpty() && (!to.mayPickup(player) || !from.mayPlace(displaced)
                    || from.getMaxStackSize(displaced) < displaced.getCount()))) return State.CHANGED;
            click.pickup(from.index, 0);
            if (!ItemStack.matches(menu.getCarried(), incoming) || from.hasItem()) return State.CHANGED;
            // The control for inserting into a bundle changed in 1.21.2.
            click.pickup(to.index, displaced.isEmpty() || move.merged() > 0 ? 0 : ItemBehavior.SWAP_OCCUPIED_BUTTON);
            if (!menu.getCarried().isEmpty() && !from.hasItem()) click.pickup(from.index, 0);
            if (!menu.getCarried().isEmpty() || !ItemStack.matches(to.getItem(), afterTo)
                    || !ItemStack.matches(from.getItem(), afterFrom)) return State.CHANGED;
            expected.set(move.from(), afterFrom);
            expected.set(move.to(), afterTo);
            return moves.isEmpty() ? State.DONE : State.RUNNING;
        }
    }
}
