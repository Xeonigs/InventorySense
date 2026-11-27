package dev.inventorytweaks;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import java.util.List;

public final class ClientReservations implements ClientModInitializer {
    public static final KeyMapping TOGGLE = new KeyMapping("key.inventorytweaks.toggle",
        InputConstants.Type.KEYSYM, InputConstants.KEY_R,
        KeyMapping.Category.register(ResourceLocation.fromNamespaceAndPath("inventorytweaks", "inventory")));
    public static final KeyMapping SORT = new KeyMapping("key.inventorytweaks.sort",
            InputConstants.Type.KEYSYM, InputConstants.KEY_K, TOGGLE.getCategory());
    static final WithdrawalSettings SETTINGS = new WithdrawalSettings(
            FabricLoader.getInstance().getConfigDir().resolve("inventory-tweaks/settings.properties"));

    public static boolean protectWithdrawals() { return SETTINGS.enabled(); }

    private static final Reservations STORE = new Reservations(
        FabricLoader.getInstance().getConfigDir().resolve("inventory-tweaks.json"));

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(TOGGLE);
        KeyBindingHelper.registerKeyBinding(SORT);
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
        boolean inventorytweaks$press(double x, double y, boolean repeat);
        boolean inventorytweaks$release();
        boolean inventorytweaks$pressSort(double x, double y, boolean repeat);
        boolean inventorytweaks$releaseSort();
    }
}
