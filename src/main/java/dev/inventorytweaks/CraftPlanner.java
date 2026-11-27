package dev.inventorytweaks;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Plans one output batch using only recipes and ingredient alternatives in the player's book. */
final class CraftPlanner {
    record Input(int cell, List<Item> choices) {}
    record Recipe(String id, ItemStack output, List<Input> inputs) {}
    record Use(int cell, Item item) {}
    record Step(Recipe recipe, List<Use> uses) {}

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
