package dev.inventorytweaks;

import dev.inventorytweaks.mixin.RecipeCollectionAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import java.util.*;

final class BookRecipes {
    static void load(Minecraft mc, List<RecipeCollection> groups, int width, Map<String, CraftPlanner.Recipe> byId) {
        var book = mc.player.getRecipeBook();
        for (var group : groups) {
            for (var holder : group.getRecipes()) {
                if (!book.contains(holder)) continue;
                var recipe = read(holder, group.registryAccess(), width);
                if (recipe != null) byId.put(recipe.id(), recipe);
            }
        }
    }

    private static CraftPlanner.Recipe read(RecipeHolder<?> holder, RegistryAccess registries, int width) {
        var recipe = holder.value();
        if (recipe.isSpecial() || !recipe.canCraftInDimensions(width, width)) return null;
        int stride;
        if (recipe instanceof ShapedRecipe shaped) stride = shaped.getWidth();
        else if (recipe instanceof ShapelessRecipe) stride = width;
        else return null;
        var output = recipe.getResultItem(registries);
        if (output.isEmpty() || !output.getComponentsPatch().isEmpty() || output.getCount() > output.getMaxStackSize()) return null;
        List<CraftPlanner.Input> inputs = new ArrayList<>();
        var cells = recipe.getIngredients();
        for (int index = 0; index < cells.size(); index++) {
            var cell = cells.get(index);
            if (cell.isEmpty()) continue;
            var choices = Arrays.stream(cell.getItems())
                    .filter(stack -> !stack.isEmpty() && stack.getComponentsPatch().isEmpty()
                            && !stack.getItem().hasCraftingRemainingItem())
                    .map(ItemStack::getItem).distinct().toList();
            if (choices.isEmpty()) return null;
            inputs.add(new CraftPlanner.Input(index / stride * width + index % stride, choices));
        }
        inputs.sort(Comparator.comparingInt(input -> input.choices().size()));
        return inputs.isEmpty() ? null : new CraftPlanner.Recipe(holder.id().toString(), output, List.copyOf(inputs));
    }

    static List<String> unavailable(RecipeCollection group) {
        return group.getDisplayRecipes(false).stream().map(holder -> holder.id().toString()).toList();
    }

    static boolean mark(RecipeCollection group, String id) {
        for (var holder : group.getRecipes()) {
            if (holder.id().toString().equals(id)) return ((RecipeCollectionAccessor)group).inventorytweaks$craftable().add(holder);
        }
        return false;
    }

    private enum Section { DIRECT, MULTI_STEP, UNAVAILABLE }

    static List<RecipeCollection> orderedGroups(List<RecipeCollection> groups, boolean filtering, Set<String> layered) {
        if (layered.isEmpty()) return groups;
        var sections = new EnumMap<Section,List<RecipeCollection>>(Section.class);
        for (var section : Section.values()) sections.put(section, new ArrayList<>());
        for (var group : groups) {
            var variants = new EnumMap<Section,List<RecipeHolder<?>>>(Section.class);
            for (var holder : group.getRecipes(filtering)) {
                var section = layered.contains(holder.id().toString()) ? Section.MULTI_STEP
                        : group.isCraftable(holder) ? Section.DIRECT : Section.UNAVAILABLE;
                variants.computeIfAbsent(section, ignored -> new ArrayList<>()).add(holder);
            }
            variants.forEach((section, entries) -> {
                if (variants.size() == 1) {
                    sections.get(section).add(group);
                    return;
                }
                var tile = new RecipeCollection(group.registryAccess(), entries);
                var flags = (RecipeCollectionAccessor)tile;
                flags.inventorytweaks$known().addAll(entries);
                flags.inventorytweaks$fitting().addAll(entries);
                if (section != Section.UNAVAILABLE) flags.inventorytweaks$craftable().addAll(entries);
                sections.get(section).add(tile);
            });
        }
        return sections.values().stream().flatMap(List::stream).toList();
    }
}
