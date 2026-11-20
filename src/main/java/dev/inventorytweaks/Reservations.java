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
    public static final int SIZE = 40;
    private final int size;
    private final Path path;
    private final Map<Integer, ItemStack> icons = new HashMap<>();
    private HolderLookup.Provider registries;
    private JsonObject saved;
    private boolean readable;

    public Reservations(Path path) { this(path, SIZE); }
    Reservations(Path path, int size) { this.path = path; this.size = size; }

    public void load(HolderLookup.Provider current) {
        if (registries == current) return;
        registries = current;
        icons.clear();
        readable = false;
        try {
            saved = Files.notExists(path) ? new JsonObject() : JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            var ops = current.createSerializationContext(JsonOps.INSTANCE);
            for (int i = 0; i < size; i++) {
                var entry = saved.get(Integer.toString(i));
                if (entry != null) {
                    var result = ItemStack.CODEC.parse(ops, entry);
                    if (result.isSuccess()) icons.put(i, result.getOrThrow());
                    else LoggerFactory.getLogger("Inventory Tweaks").warn("Could not decode reservation {} in this world", i);
                }
            }
            readable = true;
        } catch (RuntimeException | IOException e) {
            LoggerFactory.getLogger("Inventory Tweaks").error("Could not read reservations from {}", path, e);
        }
    }

    public ItemStack icon(int index) { return icons.getOrDefault(index, ItemStack.EMPTY); }

    public static boolean matches(ItemStack pattern, ItemStack stack) {
        return !pattern.isEmpty() && ItemStack.isSameItem(pattern, stack)
            && Objects.equals(pattern.get(DataComponents.CUSTOM_NAME), stack.get(DataComponents.CUSTOM_NAME))
            && pattern.getEnchantments().equals(stack.getEnchantments())
            && Objects.equals(pattern.get(DataComponents.STORED_ENCHANTMENTS), stack.get(DataComponents.STORED_ENCHANTMENTS));
    }

    public boolean toggle(int index, ItemStack stack) {
        if (!readable || index < 0 || index >= size) return false;
        String key = Integer.toString(index);
        boolean clearing = saved.has(key);
        if (!clearing && stack.isEmpty()) return false;
        var next = saved.deepCopy();
        var sample = ItemStack.EMPTY;
        try {
            if (clearing) {
                next.remove(key);
            } else {
                sample = new ItemStack(stack.getItem());
                sample.copyFrom(DataComponents.CUSTOM_NAME, stack);
                sample.copyFrom(DataComponents.ENCHANTMENTS, stack);
                sample.copyFrom(DataComponents.STORED_ENCHANTMENTS, stack);
                next.add(key, ItemStack.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), sample).getOrThrow());
            }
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
        if (clearing) icons.remove(index);
        else icons.put(index, sample);
        return true;
    }
}
