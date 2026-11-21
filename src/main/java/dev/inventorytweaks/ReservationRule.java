package dev.inventorytweaks;

import com.google.gson.*;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.*;
import java.util.*;

public final class ReservationRule {
    public enum Mode { EXACT, SWORDS, MATERIAL, LIST }
    public static final List<Item> MATERIALS = List.of(Items.WOODEN_SWORD, Items.STONE_SWORD, Items.COPPER_SWORD,
            Items.IRON_SWORD, Items.GOLDEN_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD);
    public static final int ORDINARY = 4, OVERFLOW = 5;

    public record Entry(ItemStack sample, boolean typeOnly) {
        public Entry {
            if (sample.isEmpty()) throw new IllegalArgumentException("Empty reservation entry");
            var signature = new ItemStack(sample.getItem());
            if (!typeOnly) {
                signature.copyFrom(DataComponents.CUSTOM_NAME, sample);
                signature.copyFrom(DataComponents.ENCHANTMENTS, sample);
                signature.copyFrom(DataComponents.STORED_ENCHANTMENTS, sample);
            }
            sample = signature;
        }
        public boolean same(Entry other) {
            return typeOnly == other.typeOnly && Reservations.matches(sample, other.sample);
        }
        boolean accepts(ItemStack stack) {
            return typeOnly ? ItemStack.isSameItem(sample, stack) : Reservations.matches(sample, stack);
        }
    }

    private final Mode mode;
    private final List<Entry> entries;
    private ReservationRule(Mode mode, List<Entry> entries) {
        this.mode = mode;
        this.entries = List.copyOf(entries);
        if (entries.isEmpty()) throw new IllegalArgumentException("Select at least one item");
    }
    public static ReservationRule exact(ItemStack item) { return new ReservationRule(Mode.EXACT, List.of(new Entry(item, false))); }
    public static ReservationRule swords() { return new ReservationRule(Mode.SWORDS, List.of(new Entry(new ItemStack(Items.IRON_SWORD), true))); }
    public static ReservationRule material(Item item) {
        if (!MATERIALS.contains(item)) throw new IllegalArgumentException("Unknown sword material");
        return new ReservationRule(Mode.MATERIAL, List.of(new Entry(new ItemStack(item), true)));
    }
    public static ReservationRule list(List<Entry> entries) { return new ReservationRule(Mode.LIST, entries); }
    public Mode mode() { return mode; }
    public List<Entry> entries() { return entries; }
    public ItemStack icon() { return entries.getFirst().sample(); }

    int rank(ItemStack stack) {
        if (stack.isEmpty()) return OVERFLOW;
        return switch (mode) {
            case EXACT -> entries.getFirst().accepts(stack) ? 0 : OVERFLOW;
            case MATERIAL -> entries.getFirst().accepts(stack) ? 2 : OVERFLOW;
            case SWORDS -> stack.is(ItemTags.SWORDS) ? 3 : OVERFLOW;
            case LIST -> {
                int best = OVERFLOW;
                for (Entry e : entries) if (e.accepts(stack)) best = Math.min(best, e.typeOnly() ? 2 : 1);
                yield best;
            }
        };
    }

    JsonElement encode(DynamicOps<JsonElement> ops) {
        if (mode == Mode.EXACT) return ItemStack.CODEC.encodeStart(ops, icon()).getOrThrow();
        var rule = new JsonObject();
        rule.addProperty("rule", mode.name());
        if (mode != Mode.SWORDS) {
            var values = new JsonArray();
            for (Entry entry : entries) {
                var value = new JsonObject();
                value.add("item", ItemStack.CODEC.encodeStart(ops, entry.sample()).getOrThrow());
                value.addProperty("typeOnly", entry.typeOnly());
                values.add(value);
            }
            rule.add("entries", values);
        }
        return rule;
    }

    static ReservationRule decode(DynamicOps<JsonElement> ops, JsonElement value) {
        JsonObject obj = value.getAsJsonObject();
        if (!obj.has("rule")) return exact(ItemStack.CODEC.parse(ops, value).getOrThrow());
        Mode mode = Mode.valueOf(obj.get("rule").getAsString());
        if (mode == Mode.SWORDS) return swords();
        var entries = new ArrayList<Entry>();
        for (var el : obj.getAsJsonArray("entries")) {
            var e = el.getAsJsonObject();
            entries.add(new Entry(ItemStack.CODEC.parse(ops, e.get("item")).getOrThrow(), e.get("typeOnly").getAsBoolean()));
        }
        return mode == Mode.MATERIAL ? material(entries.getFirst().sample().getItem()) : list(entries);
    }
}
