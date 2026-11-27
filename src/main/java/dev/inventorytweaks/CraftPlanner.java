package dev.inventorytweaks;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.*;
import net.minecraft.util.context.ContextMap;
import java.util.*;

/** Plans one output batch using only recipes and ingredient alternatives in the player's book. */
final class CraftPlanner {
    record Input(int cell, List<Item> choices) {}
    record Recipe(RecipeDisplayId id, ItemStack output, List<Input> inputs) {}
    record Use(int cell, Item item) {}
    record Step(Recipe recipe, List<Use> uses) {}

    static Recipe read(RecipeDisplayEntry entry, ContextMap context, int width, int height) {
        if (entry.craftingRequirements().isEmpty()) return null;
        List<SlotDisplay> cells;
        int stride;
        if (entry.display() instanceof ShapedCraftingRecipeDisplay shaped) {
            if (shaped.width() > width || shaped.height() > height) return null;
            cells = shaped.ingredients();
            stride = shaped.width();
        } else if (entry.display() instanceof ShapelessCraftingRecipeDisplay shapeless) {
            cells = shapeless.ingredients();
            if (cells.size() > width * height) return null;
            stride = width;
        } else return null;
        var result = entry.display().result();
        if (!(result instanceof SlotDisplay.ItemStackSlotDisplay || result instanceof SlotDisplay.ItemSlotDisplay)) return null;
        var output = result.resolveForFirstStack(context);
        if (output.isEmpty() || !output.getComponentsPatch().isEmpty() || output.getCount() > output.getMaxStackSize()) return null;
        List<Input> inputs = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            if (cell instanceof SlotDisplay.Empty) continue;
            if (!simple(cell)) return null;
            var items = cell.resolveForStacks(context).stream().filter(s -> !s.isEmpty() && s.getComponentsPatch().isEmpty()
                    && s.getItem().getCraftingRemainder().isEmpty()).map(ItemStack::getItem).distinct().toList();
            if (items.isEmpty()) return null;
            inputs.add(new Input(i / stride * width + i % stride, items));
        }
        // Reserve scarce, specific ingredients before flexible ones (e.g. any plank).
        inputs.sort(Comparator.comparingInt(input -> input.choices().size()));
        return inputs.isEmpty() ? null : new Recipe(entry.id(), output, List.copyOf(inputs));
    }

    private static boolean simple(SlotDisplay cell) {
        return cell instanceof SlotDisplay.ItemSlotDisplay || cell instanceof SlotDisplay.TagSlotDisplay
                || cell instanceof SlotDisplay.ItemStackSlotDisplay
                || cell instanceof SlotDisplay.Composite group && group.contents().stream().allMatch(CraftPlanner::simple);
    }

    private final Map<Item, List<Recipe>> producers = new HashMap<>();
    private final Set<Item> reachable;
    private int budget;

    CraftPlanner(List<Recipe> recipes, Set<Item> available) {
        reachable = new HashSet<>(available);
        for (var recipe : recipes) producers.computeIfAbsent(recipe.output().getItem(), ignored -> new ArrayList<>()).add(recipe);
        boolean changed;
        do {
            changed = false;
            for (var recipe : recipes) {
                var item = recipe.output().getItem();
                if (!reachable.contains(item) && feasibleTypes(recipe)) changed |= reachable.add(item);
            }
        } while (changed);
    }

    private boolean feasibleTypes(Recipe recipe) {
        return recipe.inputs().stream().allMatch(input -> input.choices().stream().anyMatch(reachable::contains));
    }

    List<Step> plan(Recipe target, Map<Item, Integer> stock) {
        return plan(target, stock, 16000);
    }

    boolean exhaustedBudget() { return budget <= 0; }

    List<Step> plan(Recipe target, Map<Item, Integer> stock, int searchBudget) {
        budget = searchBudget;
        if (target == null || !feasibleTypes(target)) return List.of();
        var state = craft(target, new State(stock, List.of()), new HashSet<>());
        return state == null ? List.of() : List.copyOf(state.steps);
    }

    private static final class State {
        final Map<Item, Integer> stock;
        final List<Step> steps;
        State(Map<Item, Integer> stock, List<Step> steps) {
            this.stock = new HashMap<>(stock);
            this.steps = new ArrayList<>(steps);
        }
        State copy() { return new State(stock, steps); }
    }

    private State craft(Recipe recipe, State state, Set<Item> path) {
        var item = recipe.output().getItem();
        if (--budget < 0 || path.size() >= 12 || state.steps.size() >= 64 || !feasibleTypes(recipe) || !path.add(item)) return null;
        try {
            return fill(recipe, 0, state, new ArrayList<>(), path);
        } finally { path.remove(item); }
    }

    private State fill(Recipe recipe, int index, State state, List<Use> uses, Set<Item> path) {
        if (--budget < 0) return null;
        if (index == recipe.inputs().size()) {
            state.steps.add(new Step(recipe, List.copyOf(uses)));
            state.stock.merge(recipe.output().getItem(), recipe.output().getCount(), Integer::sum);
            return state;
        }
        var input = recipe.inputs().get(index);
        for (var item : input.choices()) {
            if (budget <= 0) return null;
            if (!path.contains(item) && state.stock.getOrDefault(item, 0) > 0) {
                var done = consume(recipe, index, state.copy(), uses, path, item);
                if (done != null) return done;
            }
        }
        for (var item : input.choices()) {
            if (budget <= 0) return null;
            if (!reachable.contains(item) || path.contains(item) || state.stock.getOrDefault(item, 0) > 0) continue;
            for (var producer : producers.getOrDefault(item, List.of())) {
                var made = craft(producer, state.copy(), path);
                if (made == null) continue;
                var done = consume(recipe, index, made, uses, path, item);
                if (done != null) return done;
            }
        }
        return null;
    }

    private State consume(Recipe recipe, int index, State next, List<Use> uses, Set<Item> path, Item item) {
        next.stock.merge(item, -1, Integer::sum);
        uses.add(new Use(recipe.inputs().get(index).cell(), item));
        var done = fill(recipe, index + 1, next, uses, path);
        uses.removeLast();
        return done;
    }
}
