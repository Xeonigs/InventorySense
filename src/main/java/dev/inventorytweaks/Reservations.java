package dev.inventorytweaks;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class Reservations {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int SIZE = net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND + 1;
    private final int size;
    private final Path path;
    private final Map<Integer, ReservationRule> rules = new HashMap<>();
    private HolderLookup.Provider registries;
    private JsonObject saved;
    private boolean readable;

    public Reservations(Path path) { this(path, SIZE); }
    Reservations(Path path, int size) { this.path = path; this.size = size; }

    public void load(HolderLookup.Provider current) {
        if (registries == current) return;
        registries = current;
        rules.clear();
        readable = false;
        try {
            saved = Files.notExists(path) ? new JsonObject() : JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            var ops = current.createSerializationContext(JsonOps.INSTANCE);
            for (int i = 0; i < size; i++) {
                var entry = saved.get(Integer.toString(i));
                if (entry != null) {
                    try { rules.put(i, ReservationRule.decode(ops, entry)); }
                    catch (RuntimeException e) { LoggerFactory.getLogger("Inventory Tweaks").warn("Could not decode reservation {}", i, e); }
                }
            }
            readable = true;
        } catch (RuntimeException | IOException e) {
            LoggerFactory.getLogger("Inventory Tweaks").error("Could not read reservations from {}", path, e);
        }
    }

    public ReservationRule rule(int index) { return rules.get(index); }
    public ItemStack icon(int index) { return rule(index) == null ? ItemStack.EMPTY : rule(index).icon(); }
    public int rank(int index, ItemStack stack) {
        var rule = rule(index);
        return rule == null ? ReservationRule.ORDINARY : rule.rank(stack);
    }

    public static boolean matches(ItemStack pattern, ItemStack stack) {
        return !pattern.isEmpty() && ItemStack.isSameItem(pattern, stack)
            && Objects.equals(pattern.get(DataComponents.CUSTOM_NAME), stack.get(DataComponents.CUSTOM_NAME))
            && pattern.getEnchantments().equals(stack.getEnchantments())
            && Objects.equals(pattern.get(DataComponents.STORED_ENCHANTMENTS), stack.get(DataComponents.STORED_ENCHANTMENTS));
    }

    public boolean toggle(int index, ItemStack stack) {
        if (!readable) return false;
        if (saved.has(Integer.toString(index))) return set(index, null);
        return !stack.isEmpty() && set(index, ReservationRule.exact(stack));
    }

    public boolean set(int index, ReservationRule rule) {
        if (!readable || index < 0 || index >= size) return false;
        String key = Integer.toString(index);
        var next = saved.deepCopy();
        try {
            if (rule == null) next.remove(key);
            else next.add(key, rule.encode(registries.createSerializationContext(JsonOps.INSTANCE)));
            Files.createDirectories(path.getParent());
            Path temp = Files.createTempFile(path.getParent(), "inventory-tweaks-", ".tmp");
            try {
                Files.writeString(temp, JSON.toJson(next));
                try {
                    Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("Inventory Tweaks").error("Could not save reservation for slot {}", index, e);
            return false;
        }
        saved = next;
        if (rule == null) rules.remove(index);
        else rules.put(index, rule);
        return true;
    }
}
