package dev.inventorysense;

import com.google.common.hash.Hashing;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;

public final class EnderChestReservations {
    private static final Component TITLE = Component.translatable("container.enderchest");
    private static ClientLevel clickedLevel;
    private static BlockPos clickedPos;
    private static AbstractContainerMenu activeMenu;
    private static Reservations storage;

    private EnderChestReservations() {}

    public static void interacted(ClientLevel level, BlockPos pos) {
        clickedLevel = level;
        clickedPos = level.getBlockState(pos).is(Blocks.ENDER_CHEST) ? pos.immutable() : null;
    }

    public static void opened(Minecraft mc, ClientboundOpenScreenPacket packet) {
        boolean clickedEnder = clickedPos != null && mc.level == clickedLevel
            && mc.level.getBlockState(clickedPos).is(Blocks.ENDER_CHEST);
        clear();
        if (mc.player == null || mc.player.containerMenu.containerId != packet.getContainerId()
                || !isEnderMenu(clickedEnder, packet.getType(), packet.getTitle())) return;

        String world;
        if (mc.getSingleplayerServer() != null) {
            world = "local/" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        } else if (mc.getCurrentServer() != null) {
            var address = ServerAddress.parseString(mc.getCurrentServer().ip);
            world = "server/" + address.getHost().toLowerCase(Locale.ROOT) + "/" + address.getPort();
        } else return;

        Path config = FabricLoader.getInstance().getConfigDir();
        storage = new Reservations(file(config, world, mc.player.getUUID()), 27);
        storage.load(mc.player.registryAccess());
        activeMenu = mc.player.containerMenu;
    }

    // Chest, barrel and ender chest all use the same three-row menu. A literal name is insufficient.
    static boolean isEnderMenu(boolean clickedEnder, MenuType<?> type, Component title) {
        return clickedEnder && type == MenuType.GENERIC_9x3 && TITLE.equals(title);
    }

    static Path file(Path config, String world, UUID player) {
        String scope = Hashing.sha256().hashString(world, StandardCharsets.UTF_8).toString();
        // Shared with pre-rename installations; changing this path would hide saved layouts.
        return config.resolve("inventory-tweaks").resolve(scope).resolve(player.toString()).resolve("ender.json");
    }

    public static void clear() {
        activeMenu = null;
        storage = null;
        clickedLevel = null;
        clickedPos = null;
    }

    public static Reservations forMenu(AbstractContainerMenu menu) {
        return activeMenu == menu ? storage : null;
    }
}
