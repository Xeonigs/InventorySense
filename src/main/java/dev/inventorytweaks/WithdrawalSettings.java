package dev.inventorytweaks;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
import java.util.Map;
import java.util.Set;
import org.slf4j.LoggerFactory;

final class WithdrawalSettings {
    private static final String KEY = "protectReservedSlotsOnWithdrawal";
    private final Path file;
    private final Properties values = new Properties();

    WithdrawalSettings(Path file) {
        this.file = file;
        if (Files.notExists(file)) return;
        try (var reader = Files.newBufferedReader(file)) {
            values.load(reader);
        } catch (IOException | IllegalArgumentException ex) {
            LoggerFactory.getLogger("Inventory Tweaks").warn("Could not read settings from {}", file, ex);
        }
    }

    boolean enabled() { return Boolean.parseBoolean(values.getProperty(KEY)); }

    enum RecipeMode {
        ALWAYS, SEARCH_ONLY, OFF;

        boolean allows(String query) {
            return this == ALWAYS || (this == SEARCH_ONLY && !query.isBlank());
        }

        RecipeMode next() {
            return switch (this) {
                case ALWAYS -> SEARCH_ONLY;
                case SEARCH_ONLY -> OFF;
                case OFF -> ALWAYS;
            };
        }
    }

    RecipeMode recipeMode() {
        try { return RecipeMode.valueOf(get("multiStepRecipes", "ALWAYS")); }
        catch (IllegalArgumentException invalid) { return RecipeMode.ALWAYS; }
    }

    boolean setRecipeMode(RecipeMode mode) {
        return update(Map.of("multiStepRecipes", mode.name()));
    }

    enum RefillMode {
        INSTANT, RIGHT_CLICK, OFF;

        RefillMode next() {
            return switch (this) {
                case INSTANT -> RIGHT_CLICK;
                case RIGHT_CLICK -> OFF;
                case OFF -> INSTANT;
            };
        }
    }

    RefillMode refillMode() {
        try { return RefillMode.valueOf(get("hotbarRefill", "INSTANT")); }
        catch (IllegalArgumentException invalid) { return RefillMode.INSTANT; }
    }

    boolean setRefillMode(RefillMode mode) {
        return update(Map.of("hotbarRefill", mode.name()));
    }

    boolean setEnabled(boolean enabled) {
        return update(Map.of(KEY, Boolean.toString(enabled)));
    }

    String get(String key, String fallback) { return values.getProperty(key, fallback); }
    Set<String> keys() { return values.stringPropertyNames(); }

    boolean update(Map<String, String> changes) {
        var next = new Properties();
        next.putAll(values);
        next.putAll(changes);
        try {
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "settings-", ".tmp");
            try {
                try (var writer = Files.newBufferedWriter(temp)) { next.store(writer, "Inventory Tweaks"); }
                try {
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally { Files.deleteIfExists(temp); }
            values.putAll(next);
            return true;
        } catch (IOException ex) {
            LoggerFactory.getLogger("Inventory Tweaks").error("Could not save settings to {}", file, ex);
            return false;
        }
    }
}
