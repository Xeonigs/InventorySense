package dev.inventorytweaks;

import dev.inventorytweaks.mixin.RecipeCollectionAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.*;
import java.util.*;
import static dev.inventorytweaks.CraftPlanner.*;

final class BookRecipes {
    static void load(Minecraft mc, List<RecipeCollection> groups, int width, Map<String, Recipe> byId) {
        var context = SlotDisplayContext.fromLevel(mc.level);
        groups.stream().flatMap(group -> group.getRecipes().stream())
                .sorted(Comparator.comparingInt(entry -> entry.id().index())).forEach(entry -> {
                    var recipe = read(entry, context, width, width);
                    if (recipe != null) byId.put(recipe.id(), recipe);
                });
    }

    static List<String> unavailable(RecipeCollection group) {
        return group.getSelectedRecipes(RecipeCollection.CraftableStatus.NOT_CRAFTABLE).stream()
                .map(entry -> Integer.toString(entry.id().index())).toList();
    }

    static boolean mark(RecipeCollection group, String id) {
        return ((RecipeCollectionAccessor)group).inventorytweaks$craftable().add(new RecipeDisplayId(Integer.parseInt(id)));
    }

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
        return inputs.isEmpty() ? null : new Recipe(Integer.toString(entry.id().index()), output, List.copyOf(inputs));
    }

    private static boolean simple(SlotDisplay cell) {
        return cell instanceof SlotDisplay.ItemSlotDisplay || cell instanceof SlotDisplay.TagSlotDisplay
                || cell instanceof SlotDisplay.ItemStackSlotDisplay
                || cell instanceof SlotDisplay.Composite group && group.contents().stream().allMatch(BookRecipes::simple);
    }

    private enum Section { DIRECT, MULTI_STEP, UNAVAILABLE }

    // Apply the order after vanilla category and text filtering, before pagination.
    public static List<RecipeCollection> orderedGroups(List<RecipeCollection> groups, boolean filtering, Set<String> layeredRecipes) {
        if (layeredRecipes.isEmpty()) return groups;
        var sections = new EnumMap<Section, List<RecipeCollection>>(Section.class);
        for (var section : Section.values()) sections.put(section, new ArrayList<>());
        var status = filtering ? RecipeCollection.CraftableStatus.CRAFTABLE : RecipeCollection.CraftableStatus.ANY;
        for (var group : groups) {
            var variants = new EnumMap<Section, List<RecipeDisplayEntry>>(Section.class);
            for (var entry : group.getSelectedRecipes(status)) {
                var section = Section.UNAVAILABLE;
                if (layeredRecipes.contains(Integer.toString(entry.id().index()))) section = Section.MULTI_STEP;
                else if (group.isCraftable(entry.id())) section = Section.DIRECT;
                variants.computeIfAbsent(section, key -> new ArrayList<>()).add(entry);
            }
            variants.forEach((section, entries) -> sections.get(section).add(
                    variants.size() == 1 ? group : displayGroup(entries, section)));
        }
        return sections.values().stream().flatMap(List::stream).toList();
    }

    // A vanilla tile can cycle through both direct and multi-step variants.
    // Give each section its own tile without changing the player's recipe catalog.
    private static RecipeCollection displayGroup(List<RecipeDisplayEntry> entries, Section section) {
        var group = new RecipeCollection(entries);
        var flags = (RecipeCollectionAccessor)group;
        for (var entry : entries) {
            flags.inventorytweaks$selected().add(entry.id());
            if (section != Section.UNAVAILABLE) flags.inventorytweaks$craftable().add(entry.id());
        }
        return group;
    }

}
