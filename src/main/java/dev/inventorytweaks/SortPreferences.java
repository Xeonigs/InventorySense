package dev.inventorytweaks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

final class SortPreferences {
    private static final String PROFILE = "sort.profile.";
    private final WithdrawalSettings settings;
    private final String scope;

    SortPreferences(WithdrawalSettings settings, boolean storage) {
        this.settings = settings;
        scope = storage ? "sort.storage." : "sort.player.";
    }

    InventorySort.Mode mode() {
        try { return InventorySort.Mode.valueOf(settings.get(scope + "mode", "ID")); }
        catch (IllegalArgumentException ignored) { return InventorySort.Mode.ID; }
    }

    String selected() { return settings.get(scope + "selected", ""); }
    String newName() {
        List<String> names = profiles();
        String name = "My order";
        for (int i = 2; names.contains(name); i++) name = "My order " + i;
        return name;
    }
    String items(String name) { return settings.get(PROFILE + name, ""); }
    List<String> profiles() {
        return settings.keys().stream().filter(key -> key.startsWith(PROFILE))
                .map(key -> key.substring(PROFILE.length())).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    static List<String> parse(String text) {
        var result = new LinkedHashSet<String>();
        for (String token : text.strip().split("[,\\s]+")) {
            if (token.isEmpty()) continue;
            ResourceLocation id = ResourceLocation.tryParse(token);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id) || id.toString().equals("minecraft:air"))
                throw new IllegalArgumentException("Unknown item: " + token);
            result.add(id.toString());
        }
        if (result.isEmpty()) throw new IllegalArgumentException("Choose at least one item.");
        return List.copyOf(result);
    }

    boolean save(InventorySort.Mode mode, String name, List<String> items) {
        if (mode != InventorySort.Mode.CUSTOM) return settings.update(Map.of(scope + "mode", mode.name()));
        return settings.update(Map.of(scope + "mode", mode.name(), scope + "selected", name,
                PROFILE + name, String.join(", ", items)));
    }
}
