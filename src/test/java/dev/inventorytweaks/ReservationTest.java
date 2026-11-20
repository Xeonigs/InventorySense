package dev.inventorytweaks;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReservationTest {
    static HolderLookup.Provider registries;
    @TempDir Path directory;
    Reservations homes;
    Inventory inventory;
    Player player;
    ItemStack fortune, silk;

    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = VanillaRegistries.createWorldLookup();
        net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries).forEach(pending -> pending.apply());
    }

    @BeforeEach void setup() {
        player = mock(Player.class);
        Level level = mock(Level.class);
        when(player.level()).thenReturn(level);
        when(level.enabledFeatures()).thenReturn(FeatureFlags.DEFAULT_FLAGS);
        when(player.getEquipmentSlotForItem(any())).thenReturn(EquipmentSlot.MAINHAND);
        inventory = new Inventory(player, new EntityEquipment());
        when(player.getInventory()).thenReturn(inventory);
        homes = reopen();
        fortune = new ItemStack(Items.DIAMOND_PICKAXE);
        fortune.enchant(registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), 3);
        silk = new ItemStack(Items.DIAMOND_PICKAXE);
        silk.enchant(registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
    }

    Reservations reopen() {
        var store = new Reservations(directory.resolve("slots.json"));
        store.load(registries);
        return store;
    }

    Slot at(AbstractContainerMenu menu, int inventoryIndex) {
        return menu.slots.stream().filter(s -> Routing.playerSlot(s, inventory) && s.getContainerSlot() == inventoryIndex)
            .findFirst().orElseThrow();
    }

    void shift(AbstractContainerMenu menu, Slot source) {
        boolean handled = Routing.transfer(menu, source, player, homes, id -> menu.clicked(id, 0, ContainerInput.PICKUP, player));
        if (!handled) menu.clicked(source.index, 0, ContainerInput.QUICK_MOVE, player);
        assertTrue(menu.getCarried().isEmpty(), "Cursor after shift-click");
    }

    @Test void signatureAndPersistence() {
        fortune.set(DataComponents.CUSTOM_NAME, Component.literal("Miner"));
        fortune.setDamageValue(450);
        assertTrue(homes.toggle(1, fortune));
        homes = reopen();
        ItemStack repaired = fortune.copy();
        repaired.setDamageValue(0);
        assertTrue(Reservations.matches(homes.icon(1), repaired));
        assertFalse(Reservations.matches(homes.icon(1), silk));
        repaired.remove(DataComponents.CUSTOM_NAME);
        assertFalse(Reservations.matches(homes.icon(1), repaired));
        var lower = new ItemStack(Items.DIAMOND_PICKAXE);
        lower.set(DataComponents.CUSTOM_NAME, Component.literal("Miner"));
        lower.enchant(registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), 2);
        assertFalse(Reservations.matches(homes.icon(1), lower));
        assertTrue(homes.toggle(1, ItemStack.EMPTY));
        assertTrue(reopen().icon(1).isEmpty());
    }

    @ParameterizedTest @ValueSource(strings = {"chest", "double chest", "barrel", "ender chest", "shulker", "hopper", "dropper", "dispenser"})
    void storageReturnsBothOrders(String type) {
        AbstractContainerMenu menu = switch (type) {
            case "double chest" -> ChestMenu.sixRows(4, inventory);
            case "hopper" -> new HopperMenu(4, inventory);
            case "shulker" -> new ShulkerBoxMenu(4, inventory);
            case "dropper", "dispenser" -> new DispenserMenu(4, inventory);
            default -> ChestMenu.threeRows(4, inventory);
        };
        assertEquals(36, menu.slots.stream().filter(s -> Routing.playerSlot(s, inventory)).count());
        assertTrue(homes.toggle(1, fortune));
        assertTrue(homes.toggle(4, silk));
        for (boolean reverse : new boolean[] {false, true}) {
            menu.getSlot(0).set(reverse ? silk.copy() : fortune.copy());
            menu.getSlot(1).set(reverse ? fortune.copy() : silk.copy());
            shift(menu, menu.getSlot(0));
            shift(menu, menu.getSlot(1));
            assertTrue(Reservations.matches(fortune, inventory.getItem(1)));
            assertTrue(Reservations.matches(silk, inventory.getItem(4)));
            shift(menu, at(menu, 1));
            shift(menu, at(menu, 4));
            assertTrue(inventory.getItem(1).isEmpty());
            assertTrue(inventory.getItem(4).isEmpty());
            assertTrue(menu.getSlot(0).hasItem());
            assertTrue(menu.getSlot(1).hasItem());
        }
    }

    @Test void inventoryDirectionsAndExclusions() {
        var menu = new InventoryMenu(inventory, false, player);
        assertEquals(36, menu.slots.stream().filter(s -> Routing.playerSlot(s, inventory)).count());
        assertTrue(homes.toggle(4, silk));
        at(menu, 14).set(silk.copy());
        shift(menu, at(menu, 14));
        assertTrue(Reservations.matches(silk, inventory.getItem(4)));
        shift(menu, at(menu, 4));
        assertTrue(inventory.getItem(4).isEmpty());
        assertTrue(Reservations.matches(silk, homes.icon(4)));
        var shovel = new ItemStack(Items.IRON_SHOVEL);
        assertTrue(homes.toggle(22, shovel));
        at(menu, 2).set(shovel);
        shift(menu, at(menu, 2));
        assertTrue(inventory.getItem(22).is(Items.IRON_SHOVEL));
    }

    @Test void occupiedHomeOverflowAndFullInventory() {
        var chest = ChestMenu.threeRows(1, inventory);
        homes.toggle(8, silk);
        at(chest, 8).set(new ItemStack(Items.DIRT));
        chest.getSlot(0).set(silk.copy());
        shift(chest, chest.getSlot(0));
        assertTrue(at(chest, 8).getItem().is(Items.DIRT));
        assertTrue(Reservations.matches(silk, at(chest, 7).getItem()));
        at(chest, 8).set(ItemStack.EMPTY);
        chest.getSlot(0).set(new ItemStack(Items.IRON_SHOVEL));
        shift(chest, chest.getSlot(0));
        assertTrue(at(chest, 8).getItem().isEmpty());
        for (int i = 0; i < 36; i++) if (i != 8) at(chest, i).set(new ItemStack(Items.STONE, 64));
        chest.getSlot(0).set(new ItemStack(Items.IRON_SHOVEL));
        shift(chest, chest.getSlot(0));
        assertTrue(at(chest, 8).getItem().is(Items.IRON_SHOVEL));
        chest.getSlot(0).set(fortune.copy());
        shift(chest, chest.getSlot(0));
        assertTrue(Reservations.matches(fortune, chest.getSlot(0).getItem()));
    }

    @Test void stacksRespectLimitsAndReturnTheRemainder() {
        var menu = new HopperMenu(7, inventory);
        homes.toggle(2, new ItemStack(Items.COBBLESTONE));
        for (int i = 0; i < 36; i++) at(menu, i).set(new ItemStack(Items.DIRT, 64));
        at(menu, 2).set(new ItemStack(Items.COBBLESTONE, 60));
        at(menu, 11).set(new ItemStack(Items.COBBLESTONE, 61));
        menu.getSlot(0).set(new ItemStack(Items.COBBLESTONE, 10));
        shift(menu, menu.getSlot(0));
        assertEquals(64, at(menu, 2).getItem().getCount());
        assertEquals(64, at(menu, 11).getItem().getCount());
        assertEquals(3, menu.getSlot(0).getItem().getCount());
    }
}
