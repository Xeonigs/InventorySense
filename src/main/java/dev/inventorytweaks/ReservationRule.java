package dev.inventorytweaks;

import com.google.gson.*;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.*;
import java.util.*;

public final class ReservationRule {
    public enum Mode { EXACT, FAMILY, TYPE, LIST }
    public static final int ORDINARY = 5, OVERFLOW = 6;

    public record Entry(ItemStack sample, boolean typeOnly) {
        public Entry {
            if (sample.isEmpty()) throw new IllegalArgumentException("Empty reservation entry");
            var signature = new ItemStack(sample.getItem());
            if (!typeOnly) {
                signature.set(DataComponents.CUSTOM_NAME, sample.get(DataComponents.CUSTOM_NAME));
                signature.set(DataComponents.ENCHANTMENTS, sample.get(DataComponents.ENCHANTMENTS));
                signature.set(DataComponents.STORED_ENCHANTMENTS, sample.get(DataComponents.STORED_ENCHANTMENTS));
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
    private final ItemFamily family;

    private ReservationRule(Mode mode, List<Entry> entries, ItemFamily family) {
        this.family = family;
        this.mode = mode;
        this.entries = List.copyOf(entries);
        if (entries.isEmpty()) throw new IllegalArgumentException("Select at least one item");
    }
    public static ReservationRule exact(ItemStack item) { return new ReservationRule(Mode.EXACT, List.of(new Entry(item, false)), null); }
    static ReservationRule family(ItemFamily family) {
        return new ReservationRule(Mode.FAMILY, List.of(new Entry(new ItemStack(family.icon()), true)), family);
    }
    static ReservationRule type(Item item) {
        return new ReservationRule(Mode.TYPE, List.of(new Entry(new ItemStack(item), true)), null);
    }
    public static ReservationRule list(List<Entry> entries) { return new ReservationRule(Mode.LIST, entries, null); }
    ItemFamily family() { return family; }
    public Mode mode() { return mode; }
    public List<Entry> entries() { return entries; }
    public ItemStack icon() { return entries.getFirst().sample(); }

    int rank(ItemStack stack) {
        if (stack.isEmpty()) return OVERFLOW;
        return switch (mode) {
            case EXACT -> entries.getFirst().accepts(stack) ? 0 : OVERFLOW;
            case TYPE -> entries.getFirst().accepts(stack) ? 2 : OVERFLOW;
            case FAMILY -> family.accepts().test(stack) ? (family.broad() ? 4 : 3) : OVERFLOW;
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
        if (mode == Mode.FAMILY) {
            rule.addProperty("family", family.id());
        } else {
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
        String kind = obj.get("rule").getAsString();
        if (kind.equals("SWORDS")) return family(ItemFamily.byId("minecraft:swords"));
        if (kind.equals("FAMILY")) return family(ItemFamily.byId(obj.get("family").getAsString()));
        Mode mode = kind.equals("MATERIAL") ? Mode.TYPE : Mode.valueOf(kind);
        if (mode != Mode.TYPE && mode != Mode.LIST) throw new IllegalArgumentException("Invalid reservation mode " + kind);
        var entries = new ArrayList<Entry>();
        for (var el : obj.getAsJsonArray("entries")) {
            var e = el.getAsJsonObject();
            entries.add(new Entry(ItemStack.CODEC.parse(ops, e.get("item")).getOrThrow(), e.get("typeOnly").getAsBoolean()));
        }
        return mode == Mode.TYPE ? type(entries.getFirst().sample().getItem()) : list(entries);
    }
}
