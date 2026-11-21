package dev.inventorytweaks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import java.util.*;
import java.util.function.Predicate;

/** Stable family IDs are stored in reservations. Tagged groups follow the current world's item tags. */
record ItemFamily(String id, String label, Item icon, Predicate<ItemStack> accepts, boolean broad) {
    private static final List<String> MATERIAL_PREFIXES = List.of(
            "wooden", "stone", "copper", "iron", "golden", "diamond", "netherite", "leather", "chainmail",
            "turtle", "dark_oak", "pale_oak", "oak", "spruce", "birch", "jungle", "acacia", "mangrove",
            "cherry", "bamboo", "crimson", "warped");
    static final List<ItemFamily> ALL = build();

    static ItemFamily byId(String id) {
        return ALL.stream().filter(f -> f.id.equals(id)).findFirst().orElseThrow();
    }

    private static ItemFamily tagged(String path, String label, Item icon) {
        var tag = TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace(path));
        return new ItemFamily("minecraft:" + path, label, icon, stack -> stack.is(tag), false);
    }

    private static ItemFamily single(String label, Item item) {
        return new ItemFamily("item/" + BuiltInRegistries.ITEM.getKey(item), label, item, s -> s.is(item), false);
    }

    private static List<ItemFamily> build() {
        var swords = tagged("swords", "Swords", Items.IRON_SWORD);
        var picks = tagged("pickaxes", "Pickaxes", Items.IRON_PICKAXE);
        var axes = tagged("axes", "Axes", Items.IRON_AXE);
        var shovels = tagged("shovels", "Shovels", Items.IRON_SHOVEL);
        var hoes = tagged("hoes", "Hoes", Items.IRON_HOE);
        var spears = tagged("spears", "Spears", Items.IRON_SPEAR);
        var tools = List.of(picks, axes, shovels, hoes);
        var weapons = List.of(swords, axes, spears, single("Maces", Items.MACE), single("Tridents", Items.TRIDENT),
                single("Bows", Items.BOW), single("Crossbows", Items.CROSSBOW));
        var families = new ArrayList<>(List.of(swords, picks, axes, shovels, hoes, spears));
        families.addAll(weapons.subList(3, weapons.size()));
        families.add(new ItemFamily("tools", "Any mining or farming tool", Items.DIAMOND_PICKAXE,
                s -> tools.stream().anyMatch(f -> f.accepts.test(s)), true));
        families.add(new ItemFamily("weapons", "Any weapon", Items.DIAMOND_SWORD,
                s -> weapons.stream().anyMatch(f -> f.accepts.test(s)), true));
        families.add(tagged("head_armor", "Helmets", Items.IRON_HELMET));
        families.add(tagged("chest_armor", "Chest armor", Items.IRON_CHESTPLATE));
        families.add(tagged("leg_armor", "Leggings", Items.IRON_LEGGINGS));
        families.add(tagged("foot_armor", "Boots", Items.IRON_BOOTS));

        // Discover other sets such as horse armor and wooden doors from real registered items.
        var covered = Set.of("sword", "pickaxe", "axe", "shovel", "hoe", "spear", "helmet", "chestplate", "leggings", "boots");
        var variants = new TreeMap<Identifier, Set<Item>>();
        for (Item item : BuiltInRegistries.ITEM) {
            var key = BuiltInRegistries.ITEM.getKey(item);
            for (String material : MATERIAL_PREFIXES) {
                String prefix = material + "_";
                if (!key.getPath().startsWith(prefix)) continue;
                String kind = key.getPath().substring(prefix.length());
                if (!(key.getNamespace().equals("minecraft") && covered.contains(kind))) {
                    variants.computeIfAbsent(key.withPath(kind), ignored -> new LinkedHashSet<>()).add(item);
                }
                break;
            }
        }
        variants.forEach((kind, items) -> {
            if (items.size() < 2) return;
            String label = kind.getPath().replace('_', ' ');
            label = Character.toUpperCase(label.charAt(0)) + label.substring(1);
            if (!kind.getNamespace().equals("minecraft")) label += " (" + kind.getNamespace() + ")";
            families.add(new ItemFamily("variants/" + kind, label, items.iterator().next(), s -> items.contains(s.getItem()), false));
        });
        return List.copyOf(families);
    }
}
