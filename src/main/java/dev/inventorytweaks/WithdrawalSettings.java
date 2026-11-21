package dev.inventorytweaks;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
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

    boolean setEnabled(boolean enabled) {
        var next = new Properties();
        next.putAll(values);
        next.setProperty(KEY, Boolean.toString(enabled));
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
