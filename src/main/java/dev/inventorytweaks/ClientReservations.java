package dev.inventorytweaks;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class ClientReservations implements ClientModInitializer {
    public static final KeyMapping TOGGLE = new KeyMapping("key.inventorytweaks.toggle",
        InputConstants.Type.KEYBOARD, InputConstants.KEY_R,
        KeyMapping.Category.register(Identifier.fromNamespaceAndPath("inventorytweaks", "inventory")));
    public static final KeyMapping SORT = new KeyMapping("key.inventorytweaks.sort",
            InputConstants.Type.KEYBOARD, InputConstants.KEY_K, TOGGLE.getCategory());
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

    public interface HoverAction {
        boolean inventorytweaks$press(double x, double y, boolean repeat);
        boolean inventorytweaks$release();
        boolean inventorytweaks$openSort(double x, double y);
    }
}
