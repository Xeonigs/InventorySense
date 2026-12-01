package dev.inventorysense;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import java.util.List;

public final class ClientReservations implements ClientModInitializer {
    public static final KeyMapping TOGGLE = new KeyMapping("key.inventorysense.toggle",
        InputConstants.Type.KEYBOARD, InputConstants.KEY_R,
        KeyMapping.Category.register(Identifier.fromNamespaceAndPath("inventorysense", "inventory")));
    public static final KeyMapping SORT = new KeyMapping("key.inventorysense.sort",
            InputConstants.Type.KEYBOARD, InputConstants.KEY_K, TOGGLE.getCategory());
    // Keep legacy storage paths so upgrading preserves reservations and preferences.
    static final WithdrawalSettings SETTINGS = new WithdrawalSettings(
            FabricLoader.getInstance().getConfigDir().resolve("inventory-tweaks/settings.properties"));

    public static boolean protectWithdrawals() { return SETTINGS.enabled(); }

    private static final Reservations STORE = new Reservations(
        FabricLoader.getInstance().getConfigDir().resolve("inventory-tweaks.json"));

    @Override
    public void onInitializeClient() {
        KeyMappingHelper.registerKeyMapping(TOGGLE);
        KeyMappingHelper.registerKeyMapping(SORT);
    }

    public static Reservations store(Minecraft client) {
        STORE.load(client.player.registryAccess());
        return STORE;
    }

    static InventorySort.Job planSort(AbstractContainerMenu menu, boolean storage, InventorySort.Mode mode, List<String> order) {
        var mc = Minecraft.getInstance();
        var homes = storage ? EnderChestReservations.forMenu(menu) : store(mc);
        return InventorySort.plan(menu, mc.player, storage, homes, mode, order);
    }

    public static InventorySort.Job savedSort(AbstractContainerMenu menu, boolean storage) {
        var prefs = new SortPreferences(SETTINGS, storage);
        var mode = prefs.mode();
        List<String> order = mode == InventorySort.Mode.CUSTOM ? SortPreferences.parse(prefs.items(prefs.selected())) : List.of();
        return planSort(menu, storage, mode, order);
    }

    public interface HoverAction {
        boolean inventorysense$press(double x, double y, boolean repeat);
        boolean inventorysense$release();
        boolean inventorysense$pressSort(double x, double y, boolean repeat);
        boolean inventorysense$releaseSort();
    }
}
