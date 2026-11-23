package dev.inventorytweaks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public final class InventorySort {
    private InventorySort() {}

    public enum Mode {
        ID("Item ID"), NAME("Name"), RARITY("Rarity"), CUSTOM("Custom");
        public final String label;
        Mode(String label) { this.label = label; }

        Comparator<ItemStack> order(List<String> priority) {
            Comparator<ItemStack> id = Comparator.comparing(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            Comparator<ItemStack> name = Comparator.comparing(stack -> stack.getHoverName().getString(), String.CASE_INSENSITIVE_ORDER);
            return switch (this) {
                case ID -> id.thenComparing(name);
                case NAME -> name.thenComparing(id);
                case RARITY -> Comparator.comparing(ItemStack::getRarity).reversed().thenComparing(id).thenComparing(name);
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

    private record Move(int from, int to) {}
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
        var emptyHomes = new ArrayList<Integer>();
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            expected.add(slot.getItem().copy());
            if (homes == null || homes.rule(slot.getContainerSlot()) == null) ordinary.add(i);
            else if (!slot.hasItem()) emptyHomes.add(i);
        }
        var waiting = new ArrayList<Home>();
        for (int dest : emptyHomes) {
            Slot slot = slots.get(dest);
            int index = slot.getContainerSlot();
            List<Integer> choices = ordinary.stream().filter(i -> !expected.get(i).isEmpty()
                    && homes.rank(index, expected.get(i)) < ReservationRule.ORDINARY && slot.mayPlace(expected.get(i)))
                    .sorted(Comparator.comparingInt(i -> homes.rank(index, expected.get(i)))).toList();
            if (!choices.isEmpty()) waiting.add(new Home(dest, choices, homes.rank(index, expected.get(choices.getFirst()))));
        }
        waiting.sort(Comparator.comparingInt(Home::bestRank).thenComparingInt(h -> h.candidates().size()));
        Home[] owners = new Home[slots.size()];
        for (Home home : waiting) assign(home, owners, new boolean[slots.size()]);

        var layout = new ArrayList<>(expected);
        var moves = new ArrayDeque<Move>();
        for (int i : ordinary) {
            if (owners[i] == null) continue;
            int dest = owners[i].index();
            moves.add(new Move(i, dest));
            Collections.swap(layout, i, dest);
        }
        var sorted = ordinary.stream().map(layout::get).filter(s -> !s.isEmpty()).sorted(mode.order(priority)).toList();
        for (int i = 0; i < sorted.size(); i++) {
            int dest = ordinary.get(i);
            if (ItemStack.isSameItemSameComponents(layout.get(dest), sorted.get(i))) continue;
            int j = i + 1;
            while (!ItemStack.isSameItemSameComponents(layout.get(ordinary.get(j)), sorted.get(i))) j++;
            int from = ordinary.get(j);
            moves.add(new Move(from, dest));
            Collections.swap(layout, from, dest);
        }
        return new Job(menu, slots, expected, moves);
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
            if (!from.mayPickup(player) || !to.mayPlace(incoming) || to.getMaxStackSize(incoming) < incoming.getCount()
                    || (!displaced.isEmpty() && (!to.mayPickup(player) || !from.mayPlace(displaced)
                    || from.getMaxStackSize(displaced) < displaced.getCount()))) return State.CHANGED;
            click.pickup(from.index, 0);
            if (!ItemStack.matches(menu.getCarried(), incoming) || from.hasItem()) return State.CHANGED;
            // A secondary click swaps different occupied stacks without inserting into a bundle.
            click.pickup(to.index, displaced.isEmpty() ? 0 : 1);
            if (!menu.getCarried().isEmpty() && !from.hasItem()) click.pickup(from.index, 0);
            if (!menu.getCarried().isEmpty() || !ItemStack.matches(to.getItem(), incoming)
                    || !ItemStack.matches(from.getItem(), displaced)) return State.CHANGED;
            Collections.swap(expected, move.from(), move.to());
            return moves.isEmpty() ? State.DONE : State.RUNNING;
        }
    }
}
