package dev.inventorysense;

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

    @Test void fullChestSortFinishesInOneCall() {
        var menu = storageMenu("double chest");
        player.containerMenu = menu;
        for (int i = 0; i < 54; i++) {
            var stack = new ItemStack(Items.STONE, 1 + (i + 1) % 54);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(String.format("%02d", stack.getCount())));
            menu.getSlot(i).set(stack);
        }
        var job = InventorySort.plan(menu, player, true, null, InventorySort.Mode.NAME, java.util.List.of());
        assertEquals(InventorySort.State.DONE, job.execute(player,
                (id, button, action) -> menu.clicked(id, button, action, player)));
        for (int i = 0; i < 54; i++) assertEquals(i + 1, menu.getSlot(i).getItem().getCount());
        assertTrue(menu.getCarried().isEmpty());
    }

    private CraftPlanner.Recipe recipe(int id, Item output, int count, int slots, Item... choices) {
        var inputs = new java.util.ArrayList<CraftPlanner.Input>();
        for (int i = 0; i < slots; i++) inputs.add(new CraftPlanner.Input(i, java.util.List.of(choices)));
        return new CraftPlanner.Recipe(new net.minecraft.world.item.crafting.display.RecipeDisplayId(id),
                new ItemStack(output, count), inputs);
    }

    @Test void shortBookSearchCanDeferAValidSixLayerCopperRecipe() {
        var ingot = recipe(1, Items.COPPER_INGOT, 1, 9, Items.COPPER_NUGGET);
        var block = recipe(2, Items.COPPER_BLOCK.weathering().unaffected(), 1, 9, Items.COPPER_INGOT);
        var cut = recipe(3, Items.CUT_COPPER.weathering().unaffected(), 4, 4, Items.COPPER_BLOCK.weathering().unaffected());
        var slab = recipe(4, Items.CUT_COPPER_SLAB.weathering().unaffected(), 6, 3, Items.CUT_COPPER.weathering().unaffected());
        var chiseled = recipe(5, Items.CHISELED_COPPER.weathering().unaffected(), 1, 2, Items.CUT_COPPER_SLAB.weathering().unaffected());
        var waxed = new CraftPlanner.Recipe(new net.minecraft.world.item.crafting.display.RecipeDisplayId(6),
                new ItemStack(Items.CHISELED_COPPER.waxed().unaffected()), java.util.List.of(
                new CraftPlanner.Input(0, java.util.List.of(Items.HONEYCOMB)),
                new CraftPlanner.Input(1, java.util.List.of(Items.CHISELED_COPPER.weathering().unaffected()))));
        var stock = java.util.Map.of(Items.COPPER_NUGGET, 324, Items.HONEYCOMB, 1);
        var planner = new CraftPlanner(java.util.List.of(ingot, block, cut, slab, chiseled, waxed), stock.keySet());
        assertTrue(planner.plan(waxed, stock, 256).isEmpty());
        assertTrue(planner.exhaustedBudget());
        assertEquals(44, planner.plan(waxed, stock).size());
        assertTrue(planner.plan(waxed, java.util.Map.of(Items.COPPER_NUGGET, 323, Items.HONEYCOMB, 1)).isEmpty());
        assertTrue(planner.plan(null, stock, 256).isEmpty());
        assertFalse(planner.exhaustedBudget());
    }

    @Test void craftWithExistingPlanksAndDifferentWoodSpecies() {
        var oak = recipe(1, Items.OAK_PLANKS, 4, 1, Items.OAK_LOG);
        var birch = recipe(2, Items.BIRCH_PLANKS, 4, 1, Items.BIRCH_LOG);
        var chest = recipe(3, Items.CHEST, 1, 8, Items.OAK_PLANKS, Items.BIRCH_PLANKS);
        var recipes = java.util.List.of(oak, birch, chest);
        var stock = java.util.Map.of(Items.OAK_PLANKS, 5, Items.BIRCH_LOG, 1);
        var steps = new CraftPlanner(recipes, stock.keySet()).plan(chest, stock, 16000);
        assertEquals(java.util.List.of(birch, chest), steps.stream().map(CraftPlanner.Step::recipe).toList());
        assertEquals(5, steps.getLast().uses().stream().filter(u -> u.item() == Items.OAK_PLANKS).count());
        assertEquals(3, steps.getLast().uses().stream().filter(u -> u.item() == Items.BIRCH_PLANKS).count());
    }

    @Test void craftRejectsShortagesAndCircularConversions() {
        var oak = recipe(1, Items.OAK_PLANKS, 4, 1, Items.OAK_LOG);
        var chest = recipe(2, Items.CHEST, 1, 8, Items.OAK_PLANKS);
        var stock = java.util.Map.of(Items.OAK_LOG, 1);
        assertTrue(new CraftPlanner(java.util.List.of(oak, chest), stock.keySet()).plan(chest, stock, 16000).isEmpty());
        var pack = recipe(3, Items.IRON_BLOCK, 1, 9, Items.IRON_INGOT);
        var unpack = recipe(4, Items.IRON_INGOT, 9, 1, Items.IRON_BLOCK);
        stock = java.util.Map.of(Items.IRON_INGOT, 8);
        assertTrue(new CraftPlanner(java.util.List.of(pack, unpack), stock.keySet()).plan(pack, stock, 16000).isEmpty());
        stock = java.util.Map.of(Items.IRON_BLOCK, 1);
        assertTrue(new CraftPlanner(java.util.List.of(pack, unpack), stock.keySet()).plan(pack, stock, 16000).isEmpty());
    }

    @Test void craftSharesIntermediateBatchesAcrossIngredients() {
        var planks = recipe(1, Items.OAK_PLANKS, 4, 1, Items.OAK_LOG);
        var sticks = recipe(2, Items.STICK, 4, 2, Items.OAK_PLANKS);
        var tool = new CraftPlanner.Recipe(new net.minecraft.world.item.crafting.display.RecipeDisplayId(3),
                new ItemStack(Items.WOODEN_SHOVEL), java.util.List.of(
                new CraftPlanner.Input(0, java.util.List.of(Items.OAK_PLANKS)),
                new CraftPlanner.Input(3, java.util.List.of(Items.STICK)),
                new CraftPlanner.Input(6, java.util.List.of(Items.STICK))));
        var stock = java.util.Map.of(Items.OAK_LOG, 1);
        var plan = new CraftPlanner(java.util.List.of(planks, sticks, tool), stock.keySet()).plan(tool, stock, 16000);
        assertEquals(java.util.List.of(planks, sticks, tool), plan.stream().map(CraftPlanner.Step::recipe).toList());
        assertEquals(java.util.List.of(0, 3, 6), plan.getLast().uses().stream().map(CraftPlanner.Use::cell).toList());
    }

    @Test void previewCountsOnlyRawMaterialsWhenIntermediatePlanksMergeIntoExistingStack() {
        var planks = new CraftingChain.Batch(new ItemStack(Items.OAK_PLANKS, 4),
                java.util.List.of(new CraftingChain.Placement(9, 0, Items.OAK_LOG)), java.util.List.of(new CraftingChain.Deposit(10, 4)));
        var chestInputs = java.util.stream.IntStream.range(0, 8)
                .mapToObj(cell -> new CraftingChain.Placement(10, cell, Items.OAK_PLANKS)).toList();
        var chest = new CraftingChain.Batch(new ItemStack(Items.CHEST), chestInputs, java.util.List.of());
        var materials = CraftingChain.materials(java.util.List.of(planks, chest));
        assertEquals(2, materials.size());
        assertTrue(ItemStack.matches(new ItemStack(Items.OAK_LOG), materials.getFirst()));
        assertTrue(ItemStack.matches(new ItemStack(Items.OAK_PLANKS, 4), materials.getLast()));
    }

    private CraftingChain.Run chestRun(boolean bulk) {
        var planks = recipe(1, Items.OAK_PLANKS, 4, 1, Items.OAK_LOG);
        var chest = recipe(2, Items.CHEST, 1, 8, Items.OAK_PLANKS);
        var slots = java.util.stream.IntStream.range(0, 36).mapToObj(inventory::getItem).toArray(ItemStack[]::new);
        var stock = new java.util.HashMap<Item,Integer>();
        for (int i = 0; i < slots.length; i++) {
            if (!slots[i].isEmpty() && homes.rule(i) == null) stock.merge(slots[i].getItem(), slots[i].getCount(), Integer::sum);
        }
        var planner = new CraftPlanner(java.util.List.of(planks, chest), stock.keySet());
        return CraftingChain.planRun(planner.plan(chest, stock, 16000), chest, planner, slots, homes, bulk);
    }

    @Test void bulkCraftExceedsOneOutputStackAndProtectsReservedIngredients() {
        inventory.setItem(9, new ItemStack(Items.OAK_LOG, 64));
        inventory.setItem(10, new ItemStack(Items.OAK_LOG, 64));
        inventory.setItem(11, new ItemStack(Items.OAK_LOG, 7));
        inventory.setItem(12, new ItemStack(Items.OAK_LOG, 20));
        homes.toggle(12, inventory.getItem(12));
        homes.toggle(1, new ItemStack(Items.CHEST));
        var run = chestRun(true);
        assertEquals(67, run.crafts());
        assertTrue(ItemStack.matches(new ItemStack(Items.CHEST, 64), run.inventory()[1]));
        assertEquals(20, run.inventory()[12].getCount());
        assertEquals(7, inventory.getItem(11).getCount());
    }

    @Test void confirmedMultiStepOutputCanMoveInTheSameCall() {
        inventory.setItem(9, new ItemStack(Items.OAK_LOG, 10));
        homes.toggle(18, new ItemStack(Items.CHEST));
        var table = new CraftingMenu(1, inventory);
        player.containerMenu = table;
        PickupBatch.Click click = (id, button, action) -> table.clicked(id, button, action, player);
        var run = chestRun(true);
        assertTrue(new CraftingChain(table, run, inventory, homes, click).execute());
        click.pickup(table.findSlot(inventory, 18).orElseThrow(), 0);
        click.pickup(table.findSlot(inventory, 25).orElseThrow(), 0);
        assertTrue(ItemStack.matches(new ItemStack(Items.CHEST, 5), inventory.getItem(25)));
        assertTrue(table.getInputGridSlots().stream().noneMatch(Slot::hasItem));
        assertTrue(table.getCarried().isEmpty());
    }

    @Test void repeatedCraftAddsToCursorAndLeavesReservedSlotsFree() {
        inventory.setItem(9, new ItemStack(Items.OAK_LOG, 6));
        homes.toggle(0, new ItemStack(Items.CHEST));
        var table = new CraftingMenu(1, inventory);
        player.containerMenu = table;
        PickupBatch.Click click = (id, button, action) -> {
            assertNotEquals(table.findSlot(inventory, 0).orElseThrow(), id);
            table.clicked(id, button, action, player);
        };
        for (int count = 1; count <= 3; count++) {
            var job = new CraftingChain(table, chestRun(false), inventory, homes, click);
            assertEquals(CraftingChain.Result.DONE, job.craftWithCursor(false));
            assertTrue(ItemStack.matches(new ItemStack(Items.CHEST, count), table.getCarried()));
        }
        assertEquals(0, chestRun(false).crafts());
        assertTrue(table.getInputGridSlots().stream().noneMatch(Slot::hasItem));
    }

    @Test void fullCursorAndMissingWorkspaceBothStopBeforeSpendingIngredients() {
        inventory.setItem(9, new ItemStack(Items.OAK_LOG, 4));
        var table = new CraftingMenu(1, inventory);
        player.containerMenu = table;
        PickupBatch.Click never = (id, button, action) -> fail("Unexpected inventory click");
        table.setCarried(new ItemStack(Items.CHEST, 64));
        var job = new CraftingChain(table, chestRun(false), inventory, homes, never);
        assertEquals(CraftingChain.Result.SET_DOWN, job.craftWithCursor(false));
        for (int i = 0; i < 36; i++)
            if (inventory.getItem(i).isEmpty()) inventory.setItem(i, new ItemStack(Items.STONE, 64));
        inventory.setItem(10, new ItemStack(Items.OAK_PLANKS, 1));
        table.setCarried(new ItemStack(Items.CHEST, 2));
        var run = chestRun(false);
        assertEquals(1, run.crafts());
        assertEquals(CraftingChain.Result.SET_DOWN, new CraftingChain(table, run, inventory, homes, never).craftWithCursor(false));
        assertEquals(4, inventory.getItem(9).getCount());
        assertEquals(2, table.getCarried().getCount());
    }

    @Test void bulkCraftStopsAtFullDestinationAndDoesNotSpendTheNextLog() {
        for (int i = 0; i < 36; i++) inventory.setItem(i, new ItemStack(Items.STONE, 64));
        inventory.setItem(9, new ItemStack(Items.OAK_LOG, 12));
        inventory.setItem(10, ItemStack.EMPTY);
        homes.toggle(10, new ItemStack(Items.CHEST));
        inventory.setItem(10, new ItemStack(Items.CHEST, 63));
        inventory.setItem(11, new ItemStack(Items.OAK_PLANKS, 1));
        var run = chestRun(true);
        assertEquals(1, run.crafts());
        assertEquals(10, run.inventory()[9].getCount());
        assertEquals(64, run.inventory()[10].getCount());
        assertEquals(1, run.inventory()[11].getCount());
        var single = chestRun(false);
        assertEquals(1, single.crafts());
        assertEquals(63, single.inventory()[10].getCount());
    }

    @Test void bulkCraftCanSplitOneRecipeOutputAcrossPartialStacks() {
        for (int i = 0; i < 36; i++) inventory.setItem(i, new ItemStack(Items.STONE, 64));
        inventory.setItem(9, new ItemStack(Items.OAK_LOG, 12));
        inventory.setItem(10, new ItemStack(Items.OAK_PLANKS, 1));
        inventory.setItem(11, new ItemStack(Items.STICK, 62));
        inventory.setItem(12, new ItemStack(Items.STICK, 62));
        var planks = recipe(1, Items.OAK_PLANKS, 4, 1, Items.OAK_LOG);
        var sticks = recipe(2, Items.STICK, 4, 2, Items.OAK_PLANKS);
        var stock = java.util.Map.of(Items.OAK_PLANKS, 1, Items.OAK_LOG, 12);
        var planner = new CraftPlanner(java.util.List.of(planks, sticks), stock.keySet());
        var slots = java.util.stream.IntStream.range(0, 36).mapToObj(inventory::getItem).toArray(ItemStack[]::new);
        var run = CraftingChain.planRun(planner.plan(sticks, stock, 16000), sticks, planner, slots, homes, true);
        assertEquals(1, run.crafts());
        assertEquals(64, run.inventory()[11].getCount());
        assertEquals(64, run.inventory()[12].getCount());
        assertEquals(3, run.inventory()[10].getCount());
    }

    @Test void refillChoosesLargestIdenticalUnreservedBackpackStack() {
        var sample = new ItemStack(Items.COBBLESTONE);
        var renamed = sample.copyWithCount(64);
        renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Keep"));
        inventory.setItem(1, sample.copyWithCount(64));
        inventory.setItem(9, renamed);
        inventory.setItem(10, sample.copyWithCount(64));
        homes.toggle(10, sample);
        inventory.setItem(19, sample.copyWithCount(16));
        inventory.setItem(33, sample.copyWithCount(43));
        inventory.setItem(35, sample.copyWithCount(43));
        inventory.setItem(Inventory.SLOT_OFFHAND, sample.copyWithCount(64));
        homes.toggle(0, sample);
        int donor = HotbarRefill.source(inventory, homes, 0, sample);
        assertEquals(33, donor);
        var menu = new InventoryMenu(inventory, false, player);
        menu.clicked(donor, 0, ContainerInput.SWAP, player);
        assertEquals(43, inventory.getItem(0).getCount());
        assertTrue(inventory.getItem(donor).isEmpty());
        assertTrue(menu.getCarried().isEmpty());
        assertEquals(64, inventory.getItem(10).getCount());
    }

    @Test void refillRespectsOccupiedAndIncompatibleHotbarSlots() {
        var sample = new ItemStack(Items.HONEY_BOTTLE);
        inventory.setItem(9, sample.copyWithCount(8));
        inventory.setItem(7, new ItemStack(Items.GLASS_BOTTLE));
        assertEquals(-1, HotbarRefill.source(inventory, homes, 7, sample));
        inventory.setItem(7, ItemStack.EMPTY);
        homes.toggle(7, silk);
        assertEquals(-1, HotbarRefill.source(inventory, homes, 7, sample));
        homes.toggle(7, silk);
        homes.toggle(9, sample);
        assertEquals(-1, HotbarRefill.source(inventory, homes, 7, sample));
    }

    @Test void refillChoosesLargestEligibleHotbarStackAfterBackpack() {
        var sample = new ItemStack(Items.COBBLESTONE);
        inventory.setSelectedSlot(4);
        inventory.setItem(0, sample.copyWithCount(20));
        inventory.setItem(2, sample.copyWithCount(64));
        homes.toggle(2, sample);
        var named = sample.copyWithCount(64);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Keep"));
        inventory.setItem(3, named);
        inventory.setItem(5, sample.copyWithCount(48));
        inventory.setItem(8, sample.copyWithCount(48));
        inventory.setItem(9, sample.copyWithCount(2));
        assertEquals(9, HotbarRefill.source(inventory, homes, 4, sample));
        inventory.setItem(9, ItemStack.EMPTY);
        assertEquals(5, HotbarRefill.source(inventory, homes, 4, sample));
        inventory.setItem(5, ItemStack.EMPTY);
        assertEquals(8, HotbarRefill.source(inventory, homes, 4, sample));
    }

    @Test void offhandRefillKeepsTheSelectedMainHandStack() {
        var torch = new ItemStack(Items.TORCH);
        inventory.setSelectedSlot(7);
        inventory.setItem(7, torch.copyWithCount(64));
        assertEquals(-1, HotbarRefill.source(inventory, homes, Inventory.SLOT_OFFHAND, torch));
        inventory.setItem(0, torch.copyWithCount(3));
        assertEquals(0, HotbarRefill.source(inventory, homes, Inventory.SLOT_OFFHAND, torch));
    }

    @Test void recipeVisibilityCyclesAndPersistsAlongsideOtherSettings() {
        var file = directory.resolve("settings.properties");
        var settings = new WithdrawalSettings(file);
        assertTrue(settings.setEnabled(true));
        assertEquals(WithdrawalSettings.RecipeMode.ALWAYS, settings.recipeMode());
        for (var expected : java.util.List.of(WithdrawalSettings.RecipeMode.SEARCH_ONLY,
                WithdrawalSettings.RecipeMode.OFF, WithdrawalSettings.RecipeMode.ALWAYS)) {
            assertTrue(settings.setRecipeMode(settings.recipeMode().next()));
            settings = new WithdrawalSettings(file);
            assertEquals(expected, settings.recipeMode());
            assertEquals(expected == WithdrawalSettings.RecipeMode.ALWAYS, expected.allows("  "));
            assertEquals(expected != WithdrawalSettings.RecipeMode.OFF, expected.allows("hopper"));
            assertTrue(settings.enabled());
        }
        assertTrue(settings.update(java.util.Map.of("multiStepRecipes", "unknown")));
        assertEquals(WithdrawalSettings.RecipeMode.ALWAYS, new WithdrawalSettings(file).recipeMode());
    }

    @Test void refillSettingsCycleAndSurviveRestart() {
        var file = directory.resolve("settings.properties");
        var settings = new WithdrawalSettings(file);
        assertTrue(settings.setEnabled(true));
        var mode = settings.refillMode();
        assertEquals(WithdrawalSettings.RefillMode.INSTANT, mode);
        for (var expected : java.util.List.of(WithdrawalSettings.RefillMode.RIGHT_CLICK,
                WithdrawalSettings.RefillMode.OFF, WithdrawalSettings.RefillMode.INSTANT)) {
            assertTrue(settings.setRefillMode(mode.next()));
            settings = new WithdrawalSettings(file);
            mode = settings.refillMode();
            assertEquals(expected, mode);
            assertTrue(settings.enabled());
        }
    }

    @Test void refillOffhandUsesOneSwapAndHonorsItsReservation() {
        var torch = new ItemStack(Items.TORCH);
        int offhand = Inventory.SLOT_OFFHAND;
        inventory.setItem(0, silk.copy());
        inventory.setItem(9, torch.copyWithCount(64));
        inventory.setItem(35, torch.copyWithCount(31));
        homes.toggle(9, torch);
        homes.toggle(offhand, silk);
        assertEquals(-1, HotbarRefill.source(inventory, homes, offhand, torch));
        homes.toggle(offhand, silk);
        homes.toggle(offhand, torch);
        int donor = HotbarRefill.source(inventory, homes, offhand, torch);
        assertEquals(35, donor);
        var menu = new InventoryMenu(inventory, false, player);
        menu.clicked(donor, offhand, ContainerInput.SWAP, player);
        assertEquals(31, inventory.getItem(offhand).getCount());
        assertTrue(ItemStack.matches(silk, inventory.getItem(0)));
        assertTrue(inventory.getItem(35).isEmpty());
        assertEquals(64, inventory.getItem(9).getCount());
        assertTrue(menu.getCarried().isEmpty());
        assertEquals(-1, HotbarRefill.source(inventory, homes, offhand, torch));
    }

    @Test void blockTotalsCountEachCarriedStackOnceByType() {
        var torch = new ItemStack(Items.TORCH, 64);
        var named = torch.copyWithCount(2);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Mining"));
        var stone = new ItemStack(Items.STONE, 12);
        inventory.setItem(0, named);
        inventory.setItem(8, torch.copyWithCount(16));
        inventory.setItem(9, torch.copy());
        inventory.setItem(35, stone);
        inventory.setItem(Inventory.SLOT_OFFHAND, torch.copyWithCount(7));
        inventory.setItem(10, silk);
        var counts = new HotbarCounts();
        counts.update(inventory);
        assertEquals(89, counts.countFor(named));
        assertEquals(89, counts.countFor(torch));
        assertEquals(HotbarCounts.HIDDEN, counts.countFor(silk));
        inventory.setItem(9, ItemStack.EMPTY);
        inventory.setItem(35, ItemStack.EMPTY);
        counts.update(inventory);
        assertEquals(HotbarCounts.HIDDEN, counts.countFor(torch));
        assertEquals(HotbarCounts.HIDDEN, counts.countFor(stone));
    }

    @Test void foodLabelsDependOnBackpackSupplyAndFoodType() {
        var bread = new ItemStack(Items.BREAD, 12);
        var apple = new ItemStack(Items.APPLE, 5);
        var counts = new HotbarCounts();
        inventory.setItem(0, bread);
        inventory.setItem(1, apple);
        inventory.setItem(Inventory.SLOT_OFFHAND, bread.copyWithCount(4));
        counts.update(inventory);
        assertEquals(HotbarCounts.HIDDEN, counts.countFor(bread));
        inventory.setItem(9, bread.copyWithCount(20));
        inventory.setItem(10, new ItemStack(Items.STICK));
        counts.update(inventory);
        assertEquals(36, counts.countFor(bread));
        assertEquals(HotbarCounts.HIDDEN, counts.countFor(apple));
        assertEquals(HotbarCounts.HIDDEN, counts.countFor(inventory.getItem(10)));
        inventory.setItem(9, ItemStack.EMPTY);
        counts.update(inventory);
        assertEquals(HotbarCounts.HIDDEN, counts.countFor(bread));
    }

    @Test void bowShowsZeroAmmoEvenWhenFireworksAreCarried() {
        var counts = new HotbarCounts();
        inventory.setItem(0, new ItemStack(Items.BOW));
        inventory.setItem(9, new ItemStack(Items.FIREWORK_ROCKET, 16));
        counts.update(inventory);
        assertEquals(0, counts.countFor(inventory.getItem(0)));
        assertEquals(HotbarCounts.HIDDEN, counts.countFor(new ItemStack(Items.CROSSBOW)));
    }

    @Test void rocketsAndOtherUseUpSuppliesShowTheirOwnCarriedTotals() {
        var counts = new HotbarCounts();
        for (Item item : java.util.List.of(Items.FIREWORK_ROCKET, Items.POTION, Items.SPLASH_POTION,
                Items.SNOWBALL, Items.ENDER_PEARL, Items.WIND_CHARGE, Items.EXPERIENCE_BOTTLE,
                Items.BONE_MEAL, Items.TOTEM_OF_UNDYING, Items.EGG)) {
            var supply = new ItemStack(item);
            inventory.setItem(0, supply);
            inventory.setItem(9, supply.copy());
            counts.update(inventory);
            assertEquals(2, counts.countFor(supply), item.toString());
            inventory.setItem(9, ItemStack.EMPTY);
            counts.update(inventory);
            assertEquals(HotbarCounts.HIDDEN, counts.countFor(supply), item.toString());
        }
        for (Item item : java.util.List.of(Items.TRIDENT, Items.FISHING_ROD, Items.SHEARS)) {
            var tool = new ItemStack(item);
            inventory.setItem(9, tool.copy());
            counts.update(inventory);
            assertEquals(HotbarCounts.HIDDEN, counts.countFor(tool), item.toString());
        }
    }

    @Test void overlappingCustomHomesCanAllBeFilled() {
        var menu = new InventoryMenu(inventory, false, player);
        var apple = new ReservationRule.Entry(new ItemStack(Items.APPLE), true);
        var bread = new ReservationRule.Entry(new ItemStack(Items.BREAD), true);
        var carrot = new ReservationRule.Entry(new ItemStack(Items.CARROT), true);
        homes.set(0, ReservationRule.list(java.util.List.of(apple, bread)));
        homes.set(1, ReservationRule.list(java.util.List.of(bread, carrot)));
        homes.set(2, ReservationRule.list(java.util.List.of(apple, bread)));
        inventory.setItem(9, apple.sample().copy());
        inventory.setItem(10, bread.sample().copy());
        inventory.setItem(11, carrot.sample().copy());
        sort(menu, false, homes, InventorySort.Mode.ID);
        for (int i = 0; i < 3; i++) assertTrue(homes.rank(i, inventory.getItem(i)) < ReservationRule.ORDINARY);
        assertTrue(inventory.getItem(1).is(Items.CARROT));
        var again = InventorySort.plan(menu, player, false, homes, InventorySort.Mode.ID, java.util.List.of());
        assertEquals(InventorySort.State.DONE, again.step(player, (id, button, action) -> fail("Already sorted")));
    }

    @Test void nonmatchingReservedSpaceIsNeverUsedEvenDuringAFullSort() {
        var menu = storageMenu("hopper");
        homes.toggle(2, silk);
        for (int i : new int[]{0, 1, 3, 4}) menu.getSlot(i).set(new ItemStack(i % 2 == 0 ? Items.STONE : Items.APPLE, 8));
        player.containerMenu = menu;
        var job = InventorySort.plan(menu, player, true, homes, InventorySort.Mode.ID, java.util.List.of());
        InventorySort.State state;
        do {
            state = job.step(player, (id, button, action) -> {
                assertNotEquals(2, id);
                assertTrue(id >= 0 && id < 5);
                menu.clicked(id, button, action, player);
            });
        } while (state == InventorySort.State.RUNNING);
        assertEquals(InventorySort.State.DONE, state);
        assertFalse(menu.getSlot(2).hasItem());
    }

    private void sort(AbstractContainerMenu menu, boolean storage, Reservations store, InventorySort.Mode mode, String... order) {
        player.containerMenu = menu;
        var job = InventorySort.plan(menu, player, storage, store, mode, java.util.List.of(order));
        assertNotNull(job);
        int steps = 0;
        InventorySort.State state;
        do {
            state = job.step(player, (id, button, action) -> menu.clicked(id, button, action, player));
            assertTrue(menu.getCarried().isEmpty());
            assertTrue(++steps <= menu.slots.size() + 1);
        } while (state == InventorySort.State.RUNNING);
        assertEquals(InventorySort.State.DONE, state);
    }

    @ParameterizedTest @ValueSource(strings = {"chest", "double chest", "barrel", "ender chest", "shulker", "hopper", "dropper", "dispenser"})
    void sortStorageAndPlayerIndependently(String type) {
        var menu = storageMenu(type);
        var store = type.equals("ender chest") ? homes : null;
        homes.toggle(1, silk);
        inventory.setItem(1, new ItemStack(Items.STONE));
        inventory.setItem(0, new ItemStack(Items.GOLD_INGOT));
        inventory.setItem(30, new ItemStack(Items.APPLE));
        menu.getSlot(0).set(new ItemStack(Items.STONE, 11));
        menu.getSlot(2).set(silk.copy());
        menu.getSlot(3).set(new ItemStack(Items.APPLE, 4));
        sort(menu, true, store, InventorySort.Mode.ID);
        assertTrue(menu.getSlot(0).getItem().is(Items.APPLE));
        assertTrue(menu.getSlot(1).getItem().is(Items.DIAMOND_PICKAXE));
        assertEquals(11, menu.getSlot(2).getItem().getCount());
        assertTrue(inventory.getItem(30).is(Items.APPLE));
        sort(menu, false, homes, InventorySort.Mode.CUSTOM, "minecraft:gold_ingot");
        assertTrue(inventory.getItem(1).is(Items.STONE));
        assertTrue(inventory.getItem(9).is(Items.GOLD_INGOT));
        assertTrue(inventory.getItem(10).is(Items.APPLE));
        assertEquals(4, menu.getSlot(0).getItem().getCount());
    }

    @Test void sortHonorsEmptyOccupiedAndOverlappingPlayerHomes() {
        var menu = new InventoryMenu(inventory, false, player);
        homes.set(0, ReservationRule.type(Items.DIAMOND_PICKAXE));
        homes.toggle(1, fortune);
        homes.toggle(2, new ItemStack(Items.APPLE));
        homes.toggle(3, new ItemStack(Items.BREAD));
        homes.toggle(Inventory.SLOT_OFFHAND, new ItemStack(Items.SHIELD));
        homes.toggle(39, new ItemStack(Items.DIAMOND_HELMET));
        inventory.setItem(3, new ItemStack(Items.DIRT, 13));
        inventory.setItem(9, fortune.copy());
        inventory.setItem(10, silk.copy());
        inventory.setItem(11, new ItemStack(Items.SHIELD));
        inventory.setItem(12, new ItemStack(Items.DIAMOND_HELMET));
        sort(menu, false, homes, InventorySort.Mode.ID);
        assertTrue(ItemStack.matches(silk, inventory.getItem(0)));
        assertTrue(ItemStack.matches(fortune, inventory.getItem(1)));
        assertTrue(inventory.getItem(2).isEmpty());
        assertEquals(13, inventory.getItem(3).getCount());
        assertTrue(inventory.getItem(Inventory.SLOT_OFFHAND).isEmpty());
        assertTrue(inventory.getItem(39).isEmpty());
    }

    @Test void fullStorageCanSwapBundlesAndKeepStackCounts() {
        var menu = storageMenu("hopper");
        menu.getSlot(0).set(new ItemStack(Items.STONE, 39));
        menu.getSlot(1).set(new ItemStack(Items.STONE, 8));
        var bundle = new ItemStack(Items.BUNDLE);
        var contents = new net.minecraft.world.item.component.BundleContents(java.util.List.of(new ItemStackTemplate(Items.DIAMOND, 3)));
        bundle.set(DataComponents.BUNDLE_CONTENTS, contents);
        menu.getSlot(2).set(bundle);
        menu.getSlot(3).set(new ItemStack(Items.APPLE, 2));
        menu.getSlot(4).set(new ItemStack(Items.ARROW, 7));
        sort(menu, true, null, InventorySort.Mode.CUSTOM, "minecraft:bundle", "minecraft:stone");
        assertTrue(menu.getSlot(0).getItem().is(Items.BUNDLE));
        assertEquals(47, menu.getSlot(1).getItem().getCount());
        assertEquals(2, menu.getSlot(2).getItem().getCount());
        assertEquals(7, menu.getSlot(3).getItem().getCount());
        assertFalse(menu.getSlot(4).hasItem());
        assertEquals(contents, menu.getSlot(0).getItem().get(DataComponents.BUNDLE_CONTENTS));
    }

    @Test void sortingRepairsThreeOccupiedHomesInAFullHopper() {
        var menu = storageMenu("hopper");
        homes.toggle(0, fortune);
        homes.toggle(1, silk);
        homes.toggle(2, new ItemStack(Items.APPLE));
        menu.getSlot(0).set(silk.copy());
        menu.getSlot(1).set(new ItemStack(Items.APPLE, 9));
        menu.getSlot(2).set(fortune.copy());
        menu.getSlot(3).set(new ItemStack(Items.STONE, 40));
        menu.getSlot(4).set(new ItemStack(Items.STONE, 45));
        sort(menu, true, homes, InventorySort.Mode.ID);
        assertTrue(ItemStack.matches(fortune, menu.getSlot(0).getItem()));
        assertTrue(ItemStack.matches(silk, menu.getSlot(1).getItem()));
        assertTrue(menu.getSlot(2).getItem().is(Items.APPLE));
        assertEquals(9, menu.getSlot(2).getItem().getCount());
        assertEquals(64, menu.getSlot(3).getItem().getCount());
        assertEquals(21, menu.getSlot(4).getItem().getCount());
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void exactHomeWinsTheOnlyToolEvenIfTheBroadHomeAlreadyContainsIt(boolean exactFirst) {
        var menu = new InventoryMenu(inventory, false, player);
        int exact = exactFirst ? 0 : 8;
        int broad = exactFirst ? 8 : 0;
        homes.set(broad, ReservationRule.type(Items.DIAMOND_PICKAXE));
        homes.toggle(exact, fortune);
        inventory.setItem(broad, fortune.copy());
        sort(menu, false, homes, InventorySort.Mode.ID);
        assertTrue(ItemStack.matches(fortune, inventory.getItem(exact)));
        assertTrue(inventory.getItem(broad).isEmpty());
    }

    @Test void equallySpecificEnderChestHomesKeepAnAlreadyPlacedTool() {
        var menu = storageMenu("chest");
        homes.toggle(0, fortune);
        homes.toggle(12, fortune);
        menu.getSlot(12).set(fortune.copy());
        sort(menu, true, homes, InventorySort.Mode.ID);
        assertTrue(menu.getSlot(0).getItem().isEmpty());
        assertTrue(ItemStack.matches(fortune, menu.getSlot(12).getItem()));
    }

    @Test void alreadyFilledFlexibleHomeCanReleaseTheOnlyExactMatch() {
        var menu = new InventoryMenu(inventory, false, player);
        homes.set(0, ReservationRule.type(Items.DIAMOND_PICKAXE));
        homes.toggle(1, fortune);
        inventory.setItem(0, fortune.copy());
        inventory.setItem(1, new ItemStack(Items.DIRT, 3));
        inventory.setItem(9, silk.copy());
        sort(menu, false, homes, InventorySort.Mode.ID);
        assertTrue(ItemStack.matches(silk, inventory.getItem(0)));
        assertTrue(ItemStack.matches(fortune, inventory.getItem(1)));
        assertTrue(ItemStack.matches(new ItemStack(Items.DIRT, 3), inventory.getItem(9)));
    }

    @Test void sortingTopUpsBothReservedStacksAndRespectsSixteenItemLimit() {
        var menu = storageMenu("chest");
        var pearl = new ItemStack(Items.ENDER_PEARL);
        homes.toggle(0, pearl);
        homes.toggle(1, pearl);
        menu.getSlot(0).set(pearl.copyWithCount(4));
        menu.getSlot(1).set(new ItemStack(Items.BREAD));
        menu.getSlot(2).set(pearl.copyWithCount(12));
        menu.getSlot(3).set(pearl.copyWithCount(16));
        var named = pearl.copyWithCount(7);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Spare"));
        menu.getSlot(4).set(named.copy());
        sort(menu, true, homes, InventorySort.Mode.ID);
        assertTrue(ItemStack.matches(pearl.copyWithCount(16), menu.getSlot(0).getItem()));
        assertTrue(ItemStack.matches(pearl.copyWithCount(16), menu.getSlot(1).getItem()));
        assertTrue(menu.getSlot(2).getItem().is(Items.BREAD));
        assertTrue(ItemStack.matches(named, menu.getSlot(3).getItem()));
        assertTrue(menu.getSlot(4).getItem().isEmpty());
    }

    @Test void displacedStackUsesSpaceFreedByMerging() {
        var menu = storageMenu("hopper");
        homes.toggle(0, fortune);
        homes.toggle(1, silk);
        menu.getSlot(0).set(new ItemStack(Items.APPLE, 2));
        menu.getSlot(1).set(fortune.copy());
        for (int i=2; i<5; i++) menu.getSlot(i).set(new ItemStack(Items.STONE, 30));
        sort(menu, true, homes, InventorySort.Mode.ID);
        assertTrue(ItemStack.matches(fortune, menu.getSlot(0).getItem()));
        assertFalse(menu.getSlot(1).hasItem());
        assertEquals(2, menu.getSlot(2).getItem().getCount());
        assertTrue(menu.getSlot(2).getItem().is(Items.APPLE));
        assertEquals(90, menu.getSlot(3).getItem().getCount()+menu.getSlot(4).getItem().getCount());
    }

    @Test void repeatedSortsPreserveQuantitiesAndNeedNoFurtherClicks() {
        var menu = storageMenu("hopper");
        player.containerMenu = menu;
        var palette = java.util.List.of(Items.STONE, Items.APPLE, Items.ENDER_PEARL);
        homes.toggle(0, new ItemStack(Items.STONE));
        homes.toggle(1, new ItemStack(Items.APPLE));
        var random = new java.util.Random(25);
        for (int round = 0; round < 150; round++) {
            int[] totals = new int[palette.size()];
            for (int i = 0; i < 5; i++) {
                int kind = random.nextInt(4);
                var stack = kind == 3 ? ItemStack.EMPTY : new ItemStack(palette.get(kind));
                if (!stack.isEmpty()) {
                    stack.setCount(random.nextInt(stack.getMaxStackSize()) + 1);
                    totals[kind] += stack.getCount();
                }
                menu.getSlot(i).set(stack);
            }
            var job = InventorySort.plan(menu, player, true, homes, InventorySort.Mode.NAME, java.util.List.of());
            assertEquals(InventorySort.State.DONE, job.execute(player, (id, button, action) -> menu.clicked(id, button, action, player)));
            for (int i = 0; i < 5; i++) {
                ItemStack stack = menu.getSlot(i).getItem();
                if (!stack.isEmpty()) totals[palette.indexOf(stack.getItem())] -= stack.getCount();
            }
            assertArrayEquals(new int[palette.size()], totals);
            var again = InventorySort.plan(menu, player, true, homes, InventorySort.Mode.NAME, java.util.List.of());
            assertEquals(InventorySort.State.DONE, again.execute(player, (id, button, action) -> fail("Already sorted")));
        }
    }

    @Test void sortingUsesDisplayName() {
        var menu = storageMenu("chest");
        var a = new ItemStack(Items.STONE);
        a.set(DataComponents.CUSTOM_NAME, Component.literal("A"));
        var z = new ItemStack(Items.APPLE);
        z.set(DataComponents.CUSTOM_NAME, Component.literal("Z"));
        menu.getSlot(0).set(z);
        menu.getSlot(1).set(a);
        sort(menu, true, null, InventorySort.Mode.NAME);
        assertTrue(menu.getSlot(0).getItem().is(Items.STONE));
    }

    @Test void removedRarityFallsBackAndModesCycleThroughAllThreeChoices() {
        var settings = new WithdrawalSettings(directory.resolve("settings.properties"));
        assertTrue(settings.update(java.util.Map.of("sort.player.mode", "RARITY")));
        var prefs = new SortPreferences(settings, false);
        assertEquals(InventorySort.Mode.ID, prefs.mode());
        assertEquals(InventorySort.Mode.NAME, prefs.mode().next());
        assertEquals(InventorySort.Mode.CUSTOM, prefs.mode().next().next());
        assertEquals(InventorySort.Mode.ID, prefs.mode().next().next().next());
    }

    @Test void sortingStopsWhenTheContentsChangeOrCursorIsBusy() {
        var menu = storageMenu("chest");
        player.containerMenu = menu;
        menu.getSlot(3).set(silk.copy());
        var job = InventorySort.plan(menu, player, true, null, InventorySort.Mode.ID, java.util.List.of());
        menu.getSlot(0).set(new ItemStack(Items.DIRT));
        assertEquals(InventorySort.State.CHANGED, job.step(player, (id, button, action) -> fail("stale sort click")));
        menu.setCarried(silk.copy());
        assertNull(InventorySort.plan(menu, player, true, null, InventorySort.Mode.ID, java.util.List.of()));
    }

    @Test void namedOrdersPersistAcrossRestartAndValidateItemIds() {
        var file = directory.resolve("settings.properties");
        var prefs = new SortPreferences(new WithdrawalSettings(file), true);
        assertTrue(prefs.save(InventorySort.Mode.CUSTOM, "Mining", SortPreferences.parse("diamond, iron_ingot, diamond")));
        assertTrue(prefs.save(InventorySort.Mode.CUSTOM, "Building", SortPreferences.parse("stone oak_log")));
        prefs = new SortPreferences(new WithdrawalSettings(file), true);
        assertEquals(java.util.List.of("Building", "Mining"), prefs.profiles());
        assertEquals("Building", prefs.selected());
        assertEquals("minecraft:diamond, minecraft:iron_ingot", prefs.items("Mining"));
        assertEquals(InventorySort.Mode.ID, new SortPreferences(new WithdrawalSettings(file), false).mode());
        assertThrows(IllegalArgumentException.class, () -> SortPreferences.parse("missing_item"));
    }

    @Test void twoLateReceiptsCanClaimDifferentPartsOfOneIncrease() {
        var menu = stoneMenu();
        var batch = new PickupBatch();
        var stone = new ItemStack(Items.STONE, 32);
        serverSlot(batch, 3, stone);
        batch.collected(stone, 4, false);
        settle(batch, menu);
        batch.collected(stone, 6, false);
        settle(batch, menu);
        assertEquals(22, inventory.getItem(3).getCount());
        assertEquals(10, inventory.getItem(25).getCount());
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
        shift(menu, source, null);
    }

    void shift(AbstractContainerMenu menu, Slot source, Reservations ender) {
        var result = transfer(menu, source, ender, false);
        if (result == Routing.Result.VANILLA) menu.clicked(source.index, 0, ContainerInput.QUICK_MOVE, player);
        assertTrue(menu.getCarried().isEmpty(), "Cursor after shift-click");
    }

    Routing.Result transfer(AbstractContainerMenu menu, Slot source, Reservations ender, boolean protect) {
        return Routing.transfer(menu, source, player, homes, ender, protect, (id, button, action) -> menu.clicked(id, button, action, player));
    }

    @ParameterizedTest @ValueSource(strings = {"HEAD", "CHEST", "LEGS", "FEET", "OFFHAND"})
    void removingEquipmentChecksBackpackAndHotbarAndLeavesEquipmentHome(String name) {
        var equipment = EquipmentSlot.valueOf(name);
        int index = equipment.getIndex(Inventory.INVENTORY_SIZE);
        when(player.canUseSlot(equipment)).thenReturn(true);
        var menu = new InventoryMenu(inventory, false, player);
        var item = new ItemStack(switch (equipment) {
            case HEAD -> Items.DIAMOND_HELMET;
            case CHEST -> Items.DIAMOND_CHESTPLATE;
            case LEGS -> Items.DIAMOND_LEGGINGS;
            case FEET -> Items.DIAMOND_BOOTS;
            default -> Items.SHIELD;
        });
        item.set(DataComponents.CUSTOM_NAME, Component.literal("Travel kit"));
        int exactHome = equipment == EquipmentSlot.HEAD || equipment == EquipmentSlot.OFFHAND ? 5 : 23;
        int typeHome = exactHome == 5 ? 23 : 5;
        homes.set(typeHome, ReservationRule.type(item.getItem()));
        homes.toggle(exactHome, item);
        homes.toggle(index, item);
        inventory.setItem(index, item.copy());
        Slot source = menu.slots.stream().filter(slot -> slot.container == inventory && slot.getContainerSlot() == index)
                .findFirst().orElseThrow();
        shift(menu, source);
        assertTrue(ItemStack.matches(item, inventory.getItem(exactHome)));
        assertTrue(source.getItem().isEmpty());
        assertNotNull(homes.rule(index));
        inventory.setItem(exactHome, new ItemStack(Items.DIRT));
        inventory.setItem(index, item.copy());
        shift(menu, source);
        assertTrue(ItemStack.matches(item, inventory.getItem(typeHome)));
        assertTrue(inventory.getItem(exactHome).is(Items.DIRT));
    }

    @ParameterizedTest @ValueSource(booleans = {true,false})
    void partialOffhandRemovalNeverLosesTheRemainder(boolean holding) {
        var menu = new InventoryMenu(inventory, false, player);
        var source = menu.getSlot(InventoryMenu.SHIELD_SLOT);
        var torches = new ItemStack(Items.TORCH, 16);
        homes.toggle(Inventory.SLOT_OFFHAND, torches);
        homes.toggle(6, torches);
        for (int i = 0; i < 36; i++) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        inventory.setItem(6, new ItemStack(Items.TORCH, 60));
        inventory.setItem(Inventory.SLOT_OFFHAND, torches.copy());
        var held = holding ? new ItemStack(Items.EMERALD, 11) : ItemStack.EMPTY;
        menu.setCarried(held.copy());
        assertEquals(Routing.Result.HANDLED, transfer(menu, source, null, true));
        assertEquals(64, inventory.getItem(6).getCount());
        assertEquals(12, source.getItem().getCount());
        assertTrue(ItemStack.matches(held, menu.getCarried()));
        assertEquals(Routing.Result.HANDLED, transfer(menu, source, null, true));
        assertEquals(12, source.getItem().getCount());
    }

    @Test void heldCursorOffhandRemovalTargetsEmptyBackpackSlot() {
        var menu = new InventoryMenu(inventory, false, player);
        var shield = new ItemStack(Items.SHIELD);
        homes.toggle(28, shield);
        inventory.setItem(Inventory.SLOT_OFFHAND, shield.copy());
        menu.setCarried(silk.copy());
        transfer(menu, menu.getSlot(InventoryMenu.SHIELD_SLOT), null, true);
        assertTrue(inventory.getItem(28).is(Items.SHIELD));
        assertTrue(inventory.getItem(Inventory.SLOT_OFFHAND).isEmpty());
        assertTrue(ItemStack.matches(silk, menu.getCarried()));
    }

    @Test void equipmentRemovalWithoutInventoryReservationsStillUsesVanilla() {
        var menu = new InventoryMenu(inventory, false, player);
        var helmet = new ItemStack(Items.DIAMOND_HELMET);
        inventory.setItem(Inventory.SLOT_OFFHAND, helmet.copy());
        homes.toggle(Inventory.SLOT_OFFHAND, helmet);
        assertEquals(Routing.Result.VANILLA, Routing.transfer(menu, menu.getSlot(InventoryMenu.SHIELD_SLOT),
                player, homes, null, true, (id, button, input) -> fail("Vanilla should handle this transfer")));
    }

    @Test void bindingCurseStillPreventsUnequipping() {
        var menu = new InventoryMenu(inventory, false, player);
        var boots = new ItemStack(Items.DIAMOND_BOOTS);
        boots.enchant(registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE), 1);
        homes.toggle(22, boots);
        inventory.setItem(36, boots.copy());
        shift(menu, menu.getSlot(InventoryMenu.ARMOR_SLOT_END - 1));
        assertTrue(ItemStack.matches(boots, inventory.getItem(36)));
        assertTrue(inventory.getItem(22).isEmpty());
    }

    @Test void craftingSlotIsNotAnEquipmentSource() {
        var menu = new InventoryMenu(inventory, false, player);
        var craft = menu.getSlot(InventoryMenu.CRAFT_SLOT_START);
        craft.set(silk.copy());
        homes.toggle(23, silk);
        assertEquals(Routing.Result.VANILLA, Routing.transfer(menu, craft, player, homes, null, false,
                (id, button, input) -> fail("Unexpected click from crafting grid")));
    }

    @Test void withdrawalSettingDefaultsOffAndSurvivesRestartInBothStates() {
        var file = directory.resolve("preferences/settings.properties");
        var settings = new WithdrawalSettings(file);
        assertFalse(settings.enabled());
        assertTrue(settings.setEnabled(true));
        settings = new WithdrawalSettings(file);
        assertTrue(settings.enabled());
        assertTrue(settings.setEnabled(false));
        assertFalse(new WithdrawalSettings(file).enabled());
    }

    @Test void protectedWithdrawalsLeaveExcessInStorageAndKeepManualStacks() {
        var menu = ChestMenu.threeRows(1, inventory);
        homes.toggle(4, fortune);
        homes.toggle(5, silk);
        for (int i = 0; i < 36; i++) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        inventory.setItem(4, ItemStack.EMPTY);
        inventory.setItem(5, new ItemStack(Items.COBBLESTONE, 10));
        inventory.setItem(8, new ItemStack(Items.COBBLESTONE, 60));
        var source = menu.getSlot(0);
        source.set(new ItemStack(Items.COBBLESTONE, 16));
        assertEquals(Routing.Result.RESERVED_SPACE, transfer(menu, source, null, true));
        assertEquals(12, source.getItem().getCount());
        assertEquals(64, inventory.getItem(8).getCount());
        assertEquals(10, inventory.getItem(5).getCount());
        assertTrue(inventory.getItem(4).isEmpty());
        assertTrue(menu.getCarried().isEmpty());
        assertEquals(Routing.Result.RESERVED_SPACE, Routing.transfer(menu, source, player, homes, null, true,
                (id, button, action) -> fail("A fully blocked withdrawal must send zero clicks")));
        source.set(fortune.copy());
        assertEquals(Routing.Result.HANDLED, transfer(menu, source, null, true));
        assertTrue(Reservations.matches(fortune, inventory.getItem(4)));
        source.set(new ItemStack(Items.COBBLESTONE, 12));
        assertEquals(Routing.Result.HANDLED, transfer(menu, source, null, false));
        assertEquals(22, inventory.getItem(5).getCount());
        assertFalse(source.hasItem());
    }

    @Test void protectionIsLimitedToWithdrawals() {
        var ender = new Reservations(directory.resolve("ender.json"));
        ender.load(registries);
        var menu = ChestMenu.threeRows(1, inventory);
        ender.toggle(9, silk);
        for (int i = 0; i < 27; i++) menu.getSlot(i).set(new ItemStack(Items.DIRT, 64));
        menu.getSlot(9).set(ItemStack.EMPTY);
        inventory.setItem(30, new ItemStack(Items.STICK));
        assertEquals(Routing.Result.HANDLED, transfer(menu, at(menu,30), ender, true));
        assertTrue(menu.getSlot(9).getItem().is(Items.STICK));
        var own = new InventoryMenu(inventory, false, player);
        homes.toggle(4, silk);
        for (int i = 0; i < 9; i++) if (i != 4) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        inventory.setItem(30, new ItemStack(Items.STICK));
        assertEquals(Routing.Result.HANDLED, transfer(own, at(own,30), null, true));
        assertTrue(inventory.getItem(4).is(Items.STICK));
    }

    private Routing.Result withdrawHeld(AbstractContainerMenu menu, Slot source) {
        var result = transfer(menu, source, null, true);
        if (result == Routing.Result.VANILLA) menu.clicked(source.index, 0, ContainerInput.QUICK_MOVE, player);
        return result;
    }

    @ParameterizedTest @ValueSource(strings = {"chest", "double chest", "barrel", "ender chest", "shulker", "hopper", "dropper", "dispenser"})
    void multipleHeldWithdrawalsUseOrdinaryCapacity(String type) {
        var menu = storageMenu(type);
        homes.toggle(8, silk); // First empty slot vanilla would try.
        homes.toggle(7, fortune);
        inventory.setItem(6, new ItemStack(Items.COBBLESTONE, 60));
        var held = new ItemStack(Items.EMERALD, 13);
        held.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this stack"));
        menu.setCarried(held.copy());
        for (int i = 0; i < 3; i++) {
            menu.getSlot(i).set(new ItemStack(Items.COBBLESTONE, 45));
            withdrawHeld(menu, menu.getSlot(i));
            assertFalse(menu.getSlot(i).hasItem());
            assertTrue(ItemStack.matches(held, menu.getCarried()));
        }
        assertEquals(195, inventory.countItem(Items.COBBLESTONE));
        assertTrue(inventory.getItem(7).isEmpty());
        assertTrue(inventory.getItem(8).isEmpty());
    }

    @Test void heldWithdrawalUsesBackpackAndRestoresOccupiedOffhand() {
        var menu = new ShulkerBoxMenu(1, inventory);
        for (int i = 0; i < 9; i++) homes.toggle(i, silk);
        var shield = new ItemStack(Items.SHIELD);
        shield.setDamageValue(18);
        inventory.setItem(Inventory.SLOT_OFFHAND, shield.copy());
        var held = new ItemStack(Items.SHULKER_BOX);
        menu.setCarried(held.copy());
        menu.getSlot(0).set(new ItemStack(Items.IRON_INGOT, 32));
        withdrawHeld(menu, menu.getSlot(0));
        assertEquals(32, inventory.getItem(35).getCount());
        assertFalse(menu.getSlot(0).hasItem());
        assertTrue(ItemStack.matches(shield, inventory.getItem(Inventory.SLOT_OFFHAND)));
        assertTrue(ItemStack.matches(held, menu.getCarried()));
    }

    @ParameterizedTest @ValueSource(booleans = {true,false})
    void heldBulkMergeStopsAtProtectedSpace(boolean sameItem) {
        var menu = ChestMenu.threeRows(1, inventory);
        for (int i = 0; i < 36; i++) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        homes.toggle(8, silk);
        inventory.setItem(8, new ItemStack(Items.COBBLESTONE, 41));
        inventory.setItem(7, new ItemStack(Items.COBBLESTONE, 60));
        menu.getSlot(0).set(new ItemStack(Items.COBBLESTONE, 16));
        var held = new ItemStack(sameItem ? Items.COBBLESTONE : Items.EMERALD, 11);
        menu.setCarried(held.copy());
        assertEquals(Routing.Result.RESERVED_SPACE, withdrawHeld(menu, menu.getSlot(0)));
        assertEquals(12, menu.getSlot(0).getItem().getCount());
        assertEquals(64, inventory.getItem(7).getCount());
        assertEquals(41, inventory.getItem(8).getCount());
        assertEquals(Routing.Result.RESERVED_SPACE, withdrawHeld(menu, menu.getSlot(0)));
        assertTrue(ItemStack.matches(held, menu.getCarried()));
        assertFalse(menu.getSlot(1).hasItem());
    }

    @ParameterizedTest @ValueSource(ints = {7, 13, 25})
    void heldStackCanRejoinItsOriginalPartialStackDuringADenseMerge(int heldCount) {
        var menu = ChestMenu.threeRows(1, inventory);
        for (Slot slot : menu.slots) slot.set(new ItemStack(Items.COBBLESTONE, 64));
        inventory.setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.COBBLESTONE, 64));
        homes.toggle(8, silk);
        inventory.setItem(8, new ItemStack(Items.COBBLESTONE, 39));
        inventory.setItem(7, new ItemStack(Items.COBBLESTONE, 61));
        var held = new ItemStack(Items.COBBLESTONE, heldCount);
        menu.setCarried(held.copy());
        menu.getSlot(0).set(new ItemStack(Items.COBBLESTONE, 9));
        menu.getSlot(1).set(new ItemStack(Items.COBBLESTONE, 13));
        assertEquals(Routing.Result.RESERVED_SPACE, withdrawHeld(menu, menu.getSlot(0)));
        assertEquals(6, menu.getSlot(0).getItem().getCount());
        assertEquals(13, menu.getSlot(1).getItem().getCount());
        assertEquals(39, inventory.getItem(8).getCount());
        assertEquals(64, inventory.getItem(7).getCount());
        assertTrue(ItemStack.matches(held, menu.getCarried()));
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void matchingHomeBeatsAnEarlierEmptySlotWithCursorHeld(boolean protect) {
        var menu = ChestMenu.threeRows(1, inventory);
        homes.toggle(12, fortune);
        menu.getSlot(0).set(fortune.copy());
        var held = new ItemStack(Items.DIAMOND, 5);
        menu.setCarried(held.copy());
        assertEquals(Routing.Result.HANDLED, transfer(menu, menu.getSlot(0), null, protect));
        assertTrue(ItemStack.matches(fortune, inventory.getItem(12)));
        assertTrue(inventory.getItem(8).isEmpty());
        assertFalse(menu.getSlot(0).hasItem());
        assertTrue(ItemStack.matches(held, menu.getCarried()));
    }

    @ParameterizedTest @ValueSource(ints = {0, 6, 20})
    void heldEnderDepositUsesStorageIndexAndKeepsHands(int destination) {
        var menu = ChestMenu.threeRows(1, inventory);
        var ender = new Reservations(directory.resolve("ender.json"));
        ender.load(registries);
        ender.toggle(destination, fortune);
        var carried = new ItemStack(Items.DIRT, 13);
        inventory.setItem(Inventory.SLOT_OFFHAND, silk.copy());
        inventory.setItem(18, fortune.copy());
        inventory.setItem(0, new ItemStack(Items.STICK));
        menu.setCarried(carried.copy());
        assertEquals(Routing.Result.HANDLED, transfer(menu, at(menu,18), ender, false));
        assertTrue(ItemStack.matches(fortune, menu.getSlot(destination).getItem()));
        assertTrue(ItemStack.matches(silk, inventory.getItem(Inventory.SLOT_OFFHAND)));
        assertTrue(inventory.getItem(0).is(Items.STICK));
        assertTrue(inventory.getItem(18).isEmpty());
        assertTrue(ItemStack.matches(carried, menu.getCarried()));
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void heldShiftClickBetweenPlayerRows(boolean fromHotbar) {
        var menu = new InventoryMenu(inventory, false, player);
        int from = fromHotbar ? 1 : 24;
        int to = fromHotbar ? 24 : 1;
        homes.toggle(to, fortune);
        inventory.setItem(from, fortune.copy());
        var held = new ItemStack(Items.STONE, 21);
        menu.setCarried(held.copy());
        assertEquals(Routing.Result.HANDLED, transfer(menu, at(menu,from), null, false));
        assertTrue(inventory.getItem(from).isEmpty());
        assertTrue(ItemStack.matches(fortune, inventory.getItem(to)));
        assertTrue(ItemStack.matches(held, menu.getCarried()));
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void gatherUsesOrdinaryBeforeReservedEvenWhenClickedSlotContainsPreviousCursor(boolean occupied) {
        var menu = ChestMenu.threeRows(1, inventory);
        var ender = new Reservations(directory.resolve("ender.json"));
        ender.load(registries);
        var stone = new ItemStack(Items.STONE);
        ender.toggle(0, stone);
        homes.toggle(9, stone);
        menu.getSlot(0).set(stone.copyWithCount(10));
        inventory.setItem(9, stone.copyWithCount(13));
        inventory.setItem(10, stone.copyWithCount(64));
        menu.setCarried(stone.copyWithCount(7));
        Slot clicked = menu.getSlot(1);
        if (occupied) clicked.set(new ItemStack(Items.DIRT, 5));
        var click = (PickupBatch.Click)(id,key,action) -> menu.clicked(id,key,action,player);
        assertEquals(Routing.Result.HANDLED, CursorGather.gather(menu,clicked,0,player,homes,ender,click));
        assertEquals(64, menu.getCarried().getCount());
        assertEquals(7, inventory.getItem(10).getCount());
        assertEquals(13, inventory.getItem(9).getCount());
        assertEquals(10, menu.getSlot(0).getItem().getCount());
        assertEquals(occupied ? 5 : 0, clicked.getItem().getCount());
        menu.setCarried(stone.copyWithCount(42));
        CursorGather.gather(menu,clicked,0,player,homes,ender,click);
        assertTrue(inventory.getItem(10).isEmpty());
        assertEquals(64, menu.getCarried().getCount());
        assertEquals(8, inventory.getItem(9).getCount());
        assertTrue(menu.getSlot(0).getItem().isEmpty());
    }

    @Test void gatherSkipsNamedVariantsAndRestoresAnOccupiedBufferInAFullMenu() {
        var menu = ChestMenu.threeRows(1, inventory);
        var pearl = new ItemStack(Items.ENDER_PEARL);
        var variant = pearl.copyWithCount(14);
        variant.set(DataComponents.CUSTOM_NAME, Component.literal("Return trip"));
        for (Slot slot : menu.slots) slot.set(new ItemStack(Items.DIRT, 17));
        homes.toggle(9, pearl);
        inventory.setItem(9, pearl.copyWithCount(8));
        menu.getSlot(1).set(variant.copy());
        menu.getSlot(2).set(pearl.copyWithCount(15));
        menu.setCarried(pearl.copyWithCount(6));
        assertEquals(Routing.Result.HANDLED, CursorGather.gather(menu,menu.getSlot(0),0,player,homes,null,
                (id,key,action)->menu.clicked(id,key,action,player)));
        assertTrue(ItemStack.matches(pearl.copyWithCount(16), menu.getCarried()));
        assertTrue(ItemStack.matches(pearl.copyWithCount(5), menu.getSlot(2).getItem()));
        assertTrue(ItemStack.matches(variant, menu.getSlot(1).getItem()));
        assertTrue(ItemStack.matches(new ItemStack(Items.DIRT,17), menu.getSlot(0).getItem()));
        assertEquals(8, inventory.getItem(9).getCount());
    }

    @ParameterizedTest @ValueSource(strings = {"chest", "double chest", "barrel", "ender chest", "shulker", "hopper", "dropper", "dispenser"})
    void matchingWithdrawalReachesOffhandWithoutDisplacingAnOccupant(String type) {
        int hand = Inventory.SLOT_OFFHAND;
        var menu = storageMenu(type);
        var shield = new ItemStack(Items.SHIELD);
        shield.set(DataComponents.CUSTOM_NAME, Component.literal("Guard"));
        homes.toggle(hand, shield);
        homes.toggle(5, shield);
        homes = reopen();
        shield.setDamageValue(20);
        menu.getSlot(0).set(shield.copy());
        menu.setCarried(new ItemStack(Items.DIAMOND, 3));
        assertEquals(Routing.Result.HANDLED, transfer(menu, menu.getSlot(0), null, true));
        assertTrue(ItemStack.matches(shield, inventory.getItem(hand)));
        assertEquals(3, menu.getCarried().getCount());
        inventory.setItem(hand, new ItemStack(Items.TORCH, 8));
        menu.setCarried(ItemStack.EMPTY);
        menu.getSlot(1).set(shield.copy());
        shift(menu, menu.getSlot(1));
        assertTrue(ItemStack.matches(shield, inventory.getItem(5)));
        assertEquals(8, inventory.getItem(hand).getCount());
        inventory.setItem(hand, ItemStack.EMPTY);
        menu.getSlot(0).set(new ItemStack(Items.SHIELD));
        shift(menu, menu.getSlot(0));
        assertTrue(inventory.getItem(hand).isEmpty());
    }

    @ParameterizedTest @ValueSource(booleans = {true,false})
    void offhandTopUpUsesNewStacksAndLeavesVanillaMergesInPlace(boolean storageOpen) {
        int hand = Inventory.SLOT_OFFHAND;
        AbstractContainerMenu menu = storageOpen ? ChestMenu.threeRows(1, inventory) : new InventoryMenu(inventory, false, player);
        homes.set(hand, ReservationRule.type(Items.TORCH));
        var torch = new ItemStack(Items.TORCH);
        inventory.setItem(hand, torch.copyWithCount(50));
        inventory.setItem(6, torch.copyWithCount(27));
        for (int i = 9; i < 36; i++) inventory.setItem(i, new ItemStack(Items.IRON_INGOT, i));
        var batch = new PickupBatch();
        collect(batch, 6, torch, 4);
        assertNull(batch.preview(player, menu, homes));
        route(batch, menu);
        assertEquals(50, inventory.getItem(hand).getCount());
        assertEquals(31, inventory.getItem(6).getCount());
        collect(batch, 7, torch, 15);
        route(batch, menu);
        assertEquals(64, inventory.getItem(hand).getCount());
        assertEquals(31, inventory.getItem(6).getCount());
        assertEquals(1, inventory.getItem(7).getCount());
        for (int i = 9; i < 36; i++) assertEquals(i, inventory.getItem(i).getCount());
    }

    @ParameterizedTest @ValueSource(booleans = {true,false})
    void offhandMergeHonorsWithdrawalProtectionAndCursor(boolean holding) {
        int hand = Inventory.SLOT_OFFHAND;
        var menu = ChestMenu.threeRows(1, inventory);
        var rockets = new ItemStack(Items.FIREWORK_ROCKET);
        homes.toggle(hand, rockets);
        homes.toggle(8, silk);
        for (int i = 0; i < 36; i++) if (i != 8) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        inventory.setItem(hand, rockets.copyWithCount(60));
        var held = holding ? new ItemStack(Items.EMERALD, 3) : ItemStack.EMPTY;
        menu.setCarried(held.copy());
        menu.getSlot(0).set(rockets.copyWithCount(12));
        assertEquals(Routing.Result.RESERVED_SPACE, transfer(menu, menu.getSlot(0), null, true));
        assertEquals(64, inventory.getItem(hand).getCount());
        assertEquals(8, menu.getSlot(0).getItem().getCount());
        assertTrue(ItemStack.matches(held, menu.getCarried()));
        for (int i = 0; i < 36; i++) if (i != 8) assertEquals(64, inventory.getItem(i).getCount());
        assertTrue(inventory.getItem(8).isEmpty());
    }

    @Test void offhandIsEditableAndManualMovesDoNotRefillIt() {
        int hand = Inventory.SLOT_OFFHAND;
        var menu = new InventoryMenu(inventory, false, player);
        Slot slot = menu.getSlot(InventoryMenu.SHIELD_SLOT);
        assertTrue(Routing.reservableSlot(slot, inventory));
        assertEquals(hand, slot.getContainerSlot());
        var totem = new ItemStack(Items.TOTEM_OF_UNDYING);
        homes.toggle(hand, totem);
        inventory.setItem(4, totem.copy());
        var batch = new PickupBatch();
        batch.updated(4, ItemStack.EMPTY, totem); // Manual move without a pickup receipt.
        route(batch, menu);
        assertTrue(inventory.getItem(hand).isEmpty());
        assertTrue(inventory.getItem(4).is(Items.TOTEM_OF_UNDYING));
        shift(menu, at(menu, 4));
        assertTrue(inventory.getItem(hand).is(Items.TOTEM_OF_UNDYING));
        shift(menu, slot);
        assertTrue(inventory.getItem(hand).isEmpty());
        assertNotNull(reopen().rule(hand));
        assertTrue(homes.toggle(hand, ItemStack.EMPTY));
        assertNull(reopen().rule(hand));
    }

    @Test void consumingATotemDoesNotReconsiderAnEarlierBlockedPickup() {
        var menu = new InventoryMenu(inventory, false, player);
        var totem = new ItemStack(Items.TOTEM_OF_UNDYING);
        int hand = Inventory.SLOT_OFFHAND;
        homes.toggle(hand, totem);
        var batch = new PickupBatch();
        inventory.setItem(hand, totem.copy());
        collect(batch, 1, totem, 1);
        inventory.setItem(hand, ItemStack.EMPTY);
        batch.updated(hand, totem, ItemStack.EMPTY);
        route(batch, menu);
        assertTrue(inventory.getItem(hand).isEmpty());
        assertTrue(inventory.getItem(1).is(Items.TOTEM_OF_UNDYING));
        collect(batch, 2, totem, 1);
        route(batch, menu);
        assertTrue(inventory.getItem(hand).is(Items.TOTEM_OF_UNDYING));
        assertTrue(inventory.getItem(2).isEmpty());
        assertTrue(inventory.getItem(1).is(Items.TOTEM_OF_UNDYING));
    }

    @Test void vanillaOffhandMergeConsumesItsPickupReceipt() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var torch = new ItemStack(Items.TORCH);
        int hand = Inventory.SLOT_OFFHAND;
        homes.toggle(hand, torch);
        batch.collected(torch, 6, true);
        batch.updated(hand, torch.copyWithCount(50), torch.copyWithCount(56));
        inventory.setItem(hand, torch.copyWithCount(56));
        batch.updated(2, ItemStack.EMPTY, torch.copyWithCount(6));
        inventory.setItem(2, torch.copyWithCount(6));
        route(batch, menu);
        assertEquals(6, inventory.getItem(2).getCount());
        assertEquals(56, inventory.getItem(hand).getCount());
    }

    @Test void enderDepositsAndPlayerWithdrawals() {
        var menu = ChestMenu.threeRows(1, inventory);
        int home = 26;
        var storage = new Reservations(directory.resolve("ender.json"));
        storage.load(registries);
        assertTrue(storage.toggle(home, silk));

        assertTrue(homes.toggle(4, silk));
        at(menu, 4).set(silk.copy());
        shift(menu, at(menu, 4), storage);
        assertTrue(Reservations.matches(silk, menu.getSlot(home).getItem()));
        shift(menu, menu.getSlot(home), storage);
        assertTrue(Reservations.matches(silk, at(menu, 4).getItem()));
        menu.getSlot(home).set(new ItemStack(Items.DIRT));
        shift(menu, at(menu, 4), storage);
        assertTrue(menu.getSlot(home).getItem().is(Items.DIRT));
        assertTrue(Reservations.matches(silk, menu.getSlot(0).getItem()));
    }

    @Test void enderDepositsPreferOrdinarySpaceAndMergeWithinStackLimits() {
        var menu = ChestMenu.threeRows(1, inventory);
        var ender = new Reservations(directory.resolve("ender.json"));
        ender.load(registries);
        assertTrue(ender.toggle(0, silk));
        at(menu, 1).set(new ItemStack(Items.COBBLESTONE, 10));
        shift(menu, at(menu, 1), ender);
        assertFalse(menu.getSlot(0).hasItem());
        assertEquals(10, menu.getSlot(1).getItem().getCount());

        menu.getSlot(1).set(new ItemStack(Items.COBBLESTONE, 62));
        for (int i = 2; i < 27; i++) menu.getSlot(i).set(new ItemStack(Items.DIRT, 64));
        at(menu, 1).set(new ItemStack(Items.COBBLESTONE, 7));
        shift(menu, at(menu, 1), ender);
        assertEquals(64, menu.getSlot(1).getItem().getCount());
        assertEquals(5, menu.getSlot(0).getItem().getCount());
        assertTrue(at(menu, 1).getItem().isEmpty());
    }

    @Test void enderMenuRequiresTheRealBlockAndVanillaTitle() {
        var title = Component.translatable("container.enderchest");
        assertTrue(EnderChestReservations.isEnderMenu(true, MenuType.GENERIC_9x3, title));
        assertFalse(EnderChestReservations.isEnderMenu(false, MenuType.GENERIC_9x3, title));
        assertFalse(EnderChestReservations.isEnderMenu(true, MenuType.GENERIC_9x3, Component.literal("Ender Chest")));
        assertFalse(EnderChestReservations.isEnderMenu(true, MenuType.GENERIC_9x6, title));
        assertFalse(EnderChestReservations.isEnderMenu(true, MenuType.SHULKER_BOX, title));
    }

    @Test void allEnderSlotsSurviveReopenAndArePrivateToPlayerAndWorld() {
        var playerId = java.util.UUID.randomUUID();
        var file = EnderChestReservations.file(directory, "server/one/25565", playerId);
        var original = new Reservations(file);
        original.load(registries);
        for (int slot = 0; slot < 27; slot++) assertTrue(original.toggle(slot, silk));
        var reopened = new Reservations(EnderChestReservations.file(directory, "server/one/25565", playerId));
        reopened.load(registries);
        for (int slot = 0; slot < 27; slot++) assertTrue(Reservations.matches(silk, reopened.icon(slot)));
        assertTrue(reopened.toggle(26, ItemStack.EMPTY));
        assertTrue(reopened.icon(26).isEmpty());
        for (var other : java.util.List.of(
                EnderChestReservations.file(directory, "server/two/25565", playerId),
                EnderChestReservations.file(directory, "server/one/25565", java.util.UUID.randomUUID()))) {
            var isolated = new Reservations(other);
            isolated.load(registries);
            assertTrue(isolated.icon(0).isEmpty());
        }
        assertTrue(homes.icon(0).isEmpty());
    }

    void route(PickupBatch batch, AbstractContainerMenu menu) {
        batch.route(player, menu, homes, (id, button, action) -> menu.clicked(id, button, action, player),
                () -> fail("Unexpected use of the selected item"));
        assertTrue(menu.getCarried().isEmpty());
    }

    void collect(PickupBatch batch, int index, ItemStack item, int amount) {
        ItemStack before = inventory.getItem(index);
        ItemStack after = item.copyWithCount(before.getCount() + amount);
        batch.collected(item, amount, OffhandReservations.capacity(homes, item, inventory.getItem(Inventory.SLOT_OFFHAND)) > 0);
        batch.updated(index, before, after);
        inventory.setItem(index, after);
    }

    private int afterPacket(PickupBatch batch, AbstractContainerMenu menu) {
        var clicks = new java.util.ArrayList<ContainerInput>();
        if (batch.takeImmediateCandidate()) {
            batch.routeImmediate(player, menu, homes, (id, button, action) -> {
                clicks.add(action);
                menu.clicked(id, button, action, player);
            }, () -> fail("Unexpected equipment interaction"));
        }
        for (var action : clicks) assertEquals(ContainerInput.SWAP, action);
        return clicks.size();
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void selectedToolIsUsableOnTheConfirmingPacket(boolean receiptLast) {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        homes.toggle(4, silk);
        inventory.setSelectedSlot(4);
        if (receiptLast) serverSlot(batch, 0, silk);
        else batch.collected(silk, 1, false);
        assertEquals(0, afterPacket(batch, menu));
        if (receiptLast) batch.collected(silk, 1, false);
        else serverSlot(batch, 0, silk);
        assertEquals(1, afterPacket(batch, menu));
        assertTrue(ItemStack.matches(silk, inventory.getSelectedItem()));
        assertTrue(inventory.getItem(0).isEmpty());
        assertTrue(menu.getCarried().isEmpty());
        serverSlot(batch, 4, silk);
        serverSlot(batch, 0, ItemStack.EMPTY);
        assertEquals(0, afterPacket(batch, menu));
        settle(batch, menu);
        assertTrue(ItemStack.matches(silk, inventory.getSelectedItem()));
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void emptyOffhandReceivesWholeStackOnConfirmation(boolean storageOpen) {
        AbstractContainerMenu menu = storageOpen ? ChestMenu.threeRows(1, inventory) : new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var rockets = new ItemStack(Items.FIREWORK_ROCKET, 16);
        homes.toggle(Inventory.SLOT_OFFHAND, rockets);
        homes.toggle(4, rockets);
        serverSlot(batch, 12, rockets);
        assertEquals(0, afterPacket(batch, menu));
        batch.collected(rockets, 16, true);
        assertEquals(1, afterPacket(batch, menu));
        assertTrue(ItemStack.matches(rockets, inventory.getItem(Inventory.SLOT_OFFHAND)));
        assertTrue(inventory.getItem(12).isEmpty());
        assertTrue(menu.getCarried().isEmpty());
        // A server rollback can retry this confirmed stack with its original offhand eligibility.
        serverSlot(batch, Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
        serverSlot(batch, 12, rockets);
        settle(batch, menu);
        assertTrue(ItemStack.matches(rockets, inventory.getItem(Inventory.SLOT_OFFHAND)));
        assertTrue(inventory.getItem(12).isEmpty());
        assertTrue(inventory.getItem(4).isEmpty());
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void earlyArmorRestoresTheSourceAndKeepsTheSelectedHand(boolean fromBackpack) {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var boots = new ItemStack(Items.DIAMOND_BOOTS);
        int worn = EquipmentSlot.FEET.getIndex(Inventory.INVENTORY_SIZE);
        when(player.canUseSlot(EquipmentSlot.FEET)).thenReturn(true);
        when(player.isEquippableInSlot(any(), eq(EquipmentSlot.FEET))).thenReturn(true);
        homes.toggle(worn, boots);
        homes.toggle(Inventory.SLOT_OFFHAND, boots);
        inventory.setItem(0, fortune.copy());
        int from = fromBackpack ? 9 : 1;
        collect(batch, from, boots, 1);
        assertTrue(batch.takeImmediateCandidate());
        batch.routeImmediate(player, menu, homes, (id, button, action) -> menu.clicked(id, button, action, player),
                () -> fail("Visible armor slot can be equipped directly"));
        assertTrue(ItemStack.matches(boots, inventory.getItem(worn)));
        assertTrue(inventory.getItem(from).isEmpty());
        assertTrue(inventory.getItem(Inventory.SLOT_OFFHAND).isEmpty());
        assertTrue(ItemStack.matches(fortune, inventory.getSelectedItem()));
        assertTrue(menu.getCarried().isEmpty());
        serverSlot(batch, from, boots);
        serverSlot(batch, worn, ItemStack.EMPTY);
        settle(batch, menu);
        assertTrue(ItemStack.matches(boots, inventory.getItem(worn)));
        assertTrue(inventory.getItem(from).isEmpty());
    }

    @Test void spareCollectedBeforeTotemConsumptionIsNotAnOffhandRollback() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var totem = new ItemStack(Items.TOTEM_OF_UNDYING);
        homes.toggle(Inventory.SLOT_OFFHAND, totem);
        collect(batch, 1, totem, 1);
        assertEquals(1, afterPacket(batch, menu));
        batch.collected(totem, 1, false);
        serverSlot(batch, 1, totem);
        serverSlot(batch, Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
        settle(batch, menu);
        assertTrue(inventory.getItem(Inventory.SLOT_OFFHAND).isEmpty());
        assertTrue(ItemStack.matches(totem, inventory.getItem(1)));
    }

    @Test void occupiedOffhandDefersTopUpUntilBatch() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var torch = new ItemStack(Items.TORCH);
        homes.toggle(Inventory.SLOT_OFFHAND, torch);
        inventory.setItem(Inventory.SLOT_OFFHAND, torch.copyWithCount(2));
        collect(batch, 0, torch, 5);
        assertEquals(0, afterPacket(batch, menu));
        assertEquals(2, inventory.getItem(Inventory.SLOT_OFFHAND).getCount());
        settle(batch, menu);
        assertEquals(7, inventory.getItem(Inventory.SLOT_OFFHAND).getCount());
    }

    @Test void earlySwapReconcilesAnotherPickupInTheVacatedSlot() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        homes.toggle(4, silk);
        homes.toggle(5, fortune);
        collect(batch, 0, silk, 1);
        assertEquals(1, afterPacket(batch, menu));
        batch.collected(fortune, 1, false);
        serverSlot(batch, 4, silk);
        serverSlot(batch, 0, fortune);
        assertEquals(1, afterPacket(batch, menu));
        settle(batch, menu);
        assertTrue(ItemStack.matches(silk, inventory.getItem(4)));
        assertTrue(ItemStack.matches(fortune, inventory.getItem(5)));
        assertTrue(inventory.getItem(0).isEmpty());
    }

    @Test void incompletePileRoutesEachConfirmedToolWithoutWaitingForTheOthers() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        homes.toggle(4, silk);
        homes.toggle(5, fortune);
        batch.collected(fortune, 1, false);
        collect(batch, 0, silk, 1);
        assertEquals(1, afterPacket(batch, menu));
        assertTrue(ItemStack.matches(silk, inventory.getItem(4)));
        serverSlot(batch, 1, fortune);
        assertEquals(1, afterPacket(batch, menu));
        settle(batch, menu);
        assertTrue(ItemStack.matches(silk, inventory.getItem(4)));
        assertTrue(ItemStack.matches(fortune, inventory.getItem(5)));
    }

    @Test void completeSnapshotRoutesMultipleIndependentHomesWithoutATick() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        homes.toggle(4, silk);
        homes.toggle(5, fortune);
        collect(batch, 0, silk, 1);
        collect(batch, 1, fortune, 1);
        assertEquals(2, afterPacket(batch, menu));
        assertTrue(ItemStack.matches(silk, inventory.getItem(4)));
        assertTrue(ItemStack.matches(fortune, inventory.getItem(5)));
        assertTrue(inventory.getItem(0).isEmpty());
        assertTrue(inventory.getItem(1).isEmpty());
    }

    @Test void differentPickupInReusedSlotDoesNotWaitForAnUnechoedSwap() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        homes.toggle(4, silk);
        homes.toggle(5, fortune);
        collect(batch, 0, silk, 1);
        assertEquals(1, afterPacket(batch, menu));
        batch.collected(fortune, 1, false);
        serverSlot(batch, 0, fortune);
        assertEquals(1, afterPacket(batch, menu));
        assertTrue(ItemStack.matches(silk, inventory.getItem(4)));
        assertTrue(ItemStack.matches(fortune, inventory.getItem(5)));
        assertTrue(inventory.getItem(0).isEmpty());
    }

    @Test void newPacketsDoNotPostponePendingMerges() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var torch = new ItemStack(Items.TORCH);
        homes.toggle(Inventory.SLOT_OFFHAND, torch);
        inventory.setItem(Inventory.SLOT_OFFHAND, torch.copyWithCount(2));
        collect(batch, 0, torch, 5);
        assertEquals(0, afterPacket(batch, menu));
        batch.tickReceipt();
        serverSlot(batch, 12, new ItemStack(Items.DIRT));
        assertTrue(batch.ready());
        route(batch, menu);
        assertEquals(7, inventory.getItem(Inventory.SLOT_OFFHAND).getCount());
    }

    @Test void earlyPickupLeavesParkedItemsAndTheCursorAlone() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        homes.toggle(4, silk);
        inventory.setItem(4, fortune.copy());
        collect(batch, 0, silk, 1);
        assertEquals(0, afterPacket(batch, menu));
        assertTrue(ItemStack.matches(fortune, inventory.getItem(4)));
        inventory.setItem(4, ItemStack.EMPTY);
        batch.clear();
        inventory.setItem(0, ItemStack.EMPTY);
        collect(batch, 0, silk, 1);
        menu.setCarried(new ItemStack(Items.STONE));
        assertEquals(0, afterPacket(batch, menu));
        assertTrue(menu.getCarried().is(Items.STONE));
        assertTrue(inventory.getItem(4).isEmpty());
    }

    @Test void neitherImmediateNorDelayedRoutingMovesAnOrdinaryMerge() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var stone = new ItemStack(Items.STONE);
        homes.toggle(4, stone);
        inventory.setItem(0, stone.copyWithCount(12));
        collect(batch, 0, stone, 5);
        assertEquals(0, afterPacket(batch, menu));
        settle(batch, menu);
        assertTrue(inventory.getItem(4).isEmpty());
        assertEquals(17, inventory.getItem(0).getCount());
    }

    private InventoryMenu stoneMenu() {
        homes.toggle(3, silk);
        for (int i = 0; i < 36; i++)
            if (i != 3 && i != 25 && i != 35) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        return new InventoryMenu(inventory, false, player);
    }

    private void serverSlot(PickupBatch batch, int slot, ItemStack contents) {
        batch.updated(slot, inventory.getItem(slot), contents);
        inventory.setItem(slot, contents.copy());
    }

    private void settle(PickupBatch batch, AbstractContainerMenu menu) {
        for (int tick = 0; tick < 6; tick++) {
            batch.tickReceipt();
            if (batch.ready()) route(batch, menu);
        }
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void swapCollisionUsesExactlyTheNewReceipt(boolean receiptLast) {
        var menu = stoneMenu();
        var batch = new PickupBatch();
        var stone = new ItemStack(Items.STONE, 64);
        collect(batch, 3, stone, 64);
        settle(batch, menu);
        assertTrue(inventory.getItem(3).isEmpty());
        assertEquals(64, inventory.getItem(25).getCount());
        if (!receiptLast) batch.collected(stone, 64, false);
        serverSlot(batch, 25, stone);
        batch.droppedFrom(8); // unrelated manual drop while the server processes our swap
        serverSlot(batch, 3, stone);
        if (receiptLast) {
            settle(batch, menu);
            assertTrue(inventory.getItem(35).isEmpty());
            batch.collected(stone, 64, false);
        }
        settle(batch, menu);
        assertTrue(inventory.getItem(3).isEmpty());
        assertEquals(64, inventory.getItem(25).getCount());
        assertEquals(64, inventory.getItem(35).getCount());
        serverSlot(batch, 3, ItemStack.EMPTY);
        serverSlot(batch, 35, stone);
        settle(batch, menu);
        assertTrue(inventory.getItem(3).isEmpty());
    }

    @Test void serverRejectsMoveWithoutAnotherPickup() {
        var menu = stoneMenu();
        var batch = new PickupBatch();
        var stone = new ItemStack(Items.STONE, 64);
        collect(batch, 3, stone, 64);
        settle(batch, menu);
        serverSlot(batch, 3, stone);
        batch.tickReceipt();
        serverSlot(batch, 25, ItemStack.EMPTY);
        settle(batch, menu);
        assertTrue(inventory.getItem(3).isEmpty());
        assertEquals(64, inventory.getItem(25).getCount());
        assertTrue(inventory.getItem(35).isEmpty());
    }

    @Test void refilledSourceNeedsPickupEvidenceAndOnlyNewQuantityMoves() {
        var menu = stoneMenu();
        var batch = new PickupBatch();
        var stone = new ItemStack(Items.STONE, 64);
        collect(batch, 3, stone, 64);
        settle(batch, menu);
        serverSlot(batch, 3, stone);
        serverSlot(batch, 25, stone);
        settle(batch, menu);
        assertEquals(64, inventory.getItem(3).getCount());
        batch.collected(stone, 5, false);
        settle(batch, menu);
        assertEquals(59, inventory.getItem(3).getCount());
        assertEquals(5, inventory.getItem(35).getCount());
    }

    @Test void displacedDifferentPickupKeepsItsOwnIdentity() {
        var menu = stoneMenu();
        var batch = new PickupBatch();
        var stone = new ItemStack(Items.STONE, 64);
        var iron = new ItemStack(Items.IRON_INGOT, 7);
        collect(batch, 3, stone, 64);
        settle(batch, menu);
        batch.collected(iron, 7, false);
        serverSlot(batch, 25, iron); // report before the server executes the swap
        serverSlot(batch, 25, stone);
        serverSlot(batch, 3, iron);
        settle(batch, menu);
        assertTrue(inventory.getItem(3).isEmpty());
        assertTrue(ItemStack.matches(iron, inventory.getItem(35)));
        assertTrue(ItemStack.matches(stone, inventory.getItem(25)));
    }

    @Test void latePickupNoticeLeavesWronglyReservedStackInPlace() {
        var menu = stoneMenu();
        var batch = new PickupBatch();
        inventory.setItem(3, new ItemStack(Items.STONE, 12));
        serverSlot(batch, 3, new ItemStack(Items.STONE, 17));
        settle(batch, menu);
        batch.collected(new ItemStack(Items.STONE), 5, false);
        settle(batch, menu);
        assertEquals(17, inventory.getItem(3).getCount());
        assertTrue(inventory.getItem(25).isEmpty());
        assertTrue(batch.finished());
    }

    @Test void manualMoveEndsOwnershipOfThePredictedSwap() {
        var menu = stoneMenu();
        var batch = new PickupBatch();
        var stone = new ItemStack(Items.STONE, 64);
        collect(batch, 3, stone, 64);
        settle(batch, menu);
        batch.clear();
        serverSlot(batch, 3, stone);
        serverSlot(batch, 25, ItemStack.EMPTY);
        settle(batch, menu);
        assertEquals(64, inventory.getItem(3).getCount());
        assertTrue(inventory.getItem(25).isEmpty());
    }

    @Test void groundPickupsMatchEnchantmentsAndNeverEnterStorage() {
        var menu = ChestMenu.threeRows(5, inventory);
        homes.toggle(1, fortune);
        homes.toggle(19, silk);
        var batch = new PickupBatch();
        collect(batch, 0, silk, 1);
        collect(batch, 2, fortune, 1);
        route(batch, menu);
        assertTrue(Reservations.matches(silk, inventory.getItem(19)));
        assertTrue(Reservations.matches(fortune, inventory.getItem(1)));
        for (int i = 0; i < 27; i++) assertFalse(menu.getSlot(i).hasItem());
    }

    @Test void vanillaMergesStayTogetherEvenWhenMatchingHomesHaveSpace() {
        var menu = new InventoryMenu(inventory, false, player);
        var item = new ItemStack(Items.COBBLESTONE);
        homes.toggle(20, item);
        homes.toggle(21, item);
        for (int old : new int[]{1, 7, 16, 30}) {
            for (int added : new int[]{1, 4, 13, 27}) {
                for (int occupied : new int[]{0, 50, 63}) {
                    inventory.clearContent();
                    inventory.setItem(5, item.copyWithCount(old));
                    inventory.setItem(20, item.copyWithCount(occupied));
                    var batch = new PickupBatch();
                    collect(batch, 5, item, added);
                    route(batch, menu);
                    assertEquals(old + added, inventory.getItem(5).getCount());
                    assertEquals(occupied, inventory.getItem(20).getCount());
                    assertTrue(inventory.getItem(21).isEmpty());
                }
            }
        }
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void onlyOverflowFromWronglyReservedStackRoutes(boolean receiptFirst) {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var stone = new ItemStack(Items.STONE);
        homes.toggle(0, silk);
        homes.toggle(20, stone);
        inventory.setItem(0, stone.copyWithCount(62));
        if (receiptFirst) batch.collected(stone, 5, false);
        serverSlot(batch, 0, stone.copyWithCount(64));
        serverSlot(batch, 1, stone.copyWithCount(3));
        if (!receiptFirst) batch.collected(stone, 5, false);
        route(batch, menu);
        assertEquals(64, inventory.getItem(0).getCount());
        assertEquals(3, inventory.getItem(20).getCount());
        assertTrue(inventory.getItem(1).isEmpty());
        assertEquals(0, homes.rank(0, silk));
    }

    @Test void lateReceiptsKeepSeparateEmptySlotAndMergeUpdatesInArrivalOrder() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var stone = new ItemStack(Items.STONE);
        homes.toggle(20, stone);
        serverSlot(batch, 0, stone.copyWithCount(2));
        serverSlot(batch, 1, stone.copyWithCount(4));
        serverSlot(batch, 0, stone.copyWithCount(5));
        batch.collected(stone, 2, false);
        route(batch, menu);
        assertEquals(3, inventory.getItem(0).getCount());
        assertEquals(4, inventory.getItem(1).getCount());
        batch.collected(stone, 7, false);
        route(batch, menu);
        assertEquals(3, inventory.getItem(0).getCount());
        assertTrue(inventory.getItem(1).isEmpty());
        assertEquals(6, inventory.getItem(20).getCount());
        assertFalse(batch.hasGains());
    }

    @Test void occupiedAndOverflowSlotsKeepTheirItems() {
        var menu = new InventoryMenu(inventory, false, player);
        homes.toggle(0, silk);
        homes.toggle(4, fortune);
        var batch = new PickupBatch();
        inventory.setItem(4, new ItemStack(Items.DIRT));
        collect(batch, 0, fortune, 1);
        route(batch, menu);
        assertTrue(inventory.getItem(0).isEmpty());
        assertTrue(inventory.getItem(4).is(Items.DIRT));
        assertTrue(Reservations.matches(fortune, inventory.getItem(1)));
        for (int i = 1; i < 36; i++) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        collect(batch, 0, fortune, 1);
        route(batch, menu);
        assertTrue(Reservations.matches(fortune, inventory.getItem(0)));
    }

    @Test void reciprocalFreshPickupsResolveEvenInAFullInventory() {
        var menu = new InventoryMenu(inventory, false, player);
        for (int i = 2; i < 36; i++) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        homes.toggle(0, silk);
        homes.toggle(1, fortune);
        var batch = new PickupBatch();
        collect(batch, 0, fortune, 1);
        collect(batch, 1, silk, 1);
        route(batch, menu);
        assertTrue(Reservations.matches(silk, inventory.getItem(0)));
        assertTrue(Reservations.matches(fortune, inventory.getItem(1)));
    }

    @Test void threeSimultaneousDropsFillACycleOfReservedSlots() {
        var menu = new InventoryMenu(inventory, false, player);
        for (int i = 3; i < 36; i++) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        var shovel = new ItemStack(Items.IRON_SHOVEL);
        homes.toggle(0, silk);
        homes.toggle(1, fortune);
        homes.toggle(2, shovel);
        var batch = new PickupBatch();
        collect(batch, 0, fortune, 1);
        collect(batch, 1, shovel, 1);
        collect(batch, 2, silk, 1);
        route(batch, menu);
        assertTrue(Reservations.matches(silk, inventory.getItem(0)));
        assertTrue(Reservations.matches(fortune, inventory.getItem(1)));
        assertTrue(Reservations.matches(shovel, inventory.getItem(2)));
    }

    @Test void aBusyCursorIsPreserved() {
        var menu = new InventoryMenu(inventory, false, player);
        homes.toggle(4, silk);
        var batch = new PickupBatch();
        collect(batch, 0, silk, 1);
        menu.setCarried(new ItemStack(Items.APPLE, 3));
        batch.route(player, menu, homes, (id, button, action) -> fail("A busy cursor must not be clicked"),
                () -> fail("A busy cursor must not trigger equipping"));
        assertEquals(3, menu.getCarried().getCount());
        assertTrue(Reservations.matches(silk, inventory.getItem(0)));
        assertTrue(inventory.getItem(4).isEmpty());
    }

    @Test void unconfirmedManualAndStaleInventoryChangesAreIgnored() {
        var menu = new InventoryMenu(inventory, false, player);
        homes.toggle(4, silk);
        var batch = new PickupBatch();
        batch.updated(0, ItemStack.EMPTY, silk);
        assertFalse(batch.hasGains());
        collect(batch, 0, silk, 1);
        inventory.setItem(0, fortune.copy());
        route(batch, menu);
        assertTrue(inventory.getItem(4).isEmpty());
        batch.collected(silk, 1, false);
        for (int i = 0; i < 20; i++) batch.tickReceipt();
        batch.updated(1, ItemStack.EMPTY, silk);
        // Confirmed gains have a final routing tick; mismatched actual contents
        // must still reject the earlier gain, and the unmatched receipt has expired.
        route(batch, menu);
        assertTrue(inventory.getItem(4).isEmpty());
        assertFalse(batch.hasGains());
        batch.clear(); // Start an independent mismatched-item case.
        batch.collected(silk, 1, false);
        batch.updated(2, ItemStack.EMPTY, fortune);
        assertFalse(batch.hasGains());
    }

    @ParameterizedTest @ValueSource(ints = {1, 2, 3})
    void fullInventoryMixedPickupCycleReturnsEveryStackWithoutACursorRemainder(int seed) {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        var samples = new ItemStack[36];
        Item[] materials = {Items.COBBLESTONE, Items.OAK_PLANKS, Items.TORCH, Items.IRON_INGOT,
                Items.BREAD, Items.ARROW, Items.STONE, Items.DIRT, Items.DIAMOND_PICKAXE};
        var order = new java.util.ArrayList<Integer>();
        for (int i = 0; i < samples.length; i++) {
            var stack = new ItemStack(materials[i % materials.length]);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved " + seed + " slot " + i));
            stack.setCount(1 + (i * 13 + seed * 7) % stack.getMaxStackSize());
            samples[i] = stack;
            homes.toggle(i, stack);
            order.add(i);
        }
        java.util.Collections.shuffle(order, new java.util.Random(seed));
        for (int i = 0; i < order.size(); i++) {
            var stack = samples[order.get(i)];
            collect(batch, i, stack, stack.getCount());
        }
        route(batch, menu);
        for (int i = 0; i < samples.length; i++)
            assertTrue(ItemStack.matches(samples[i], inventory.getItem(i)), "Home " + i);
    }

    @Test void wholeBackpackMoveReturnsAnUnexpectedServerOccupantToTheSource() {
        var menu = new InventoryMenu(inventory, false, player);
        var incoming = new ItemStack(Items.IRON_INGOT, 50);
        var unexpected = new ItemStack(Items.BREAD, 63);
        var parked = new ItemStack(Items.DIAMOND_PICKAXE);
        inventory.setItem(0, parked.copy());
        inventory.setItem(9, incoming.copy());
        record Input(int slot, int button, ContainerInput action) {}
        var clicks = new java.util.ArrayList<Input>();
        PickupBatch.move(at(menu, 9), at(menu, 12), 50, (id, button, action) -> {
            clicks.add(new Input(id, button, action));
            menu.clicked(id, button, action, player);
            assertTrue(menu.getCarried().isEmpty(), "Intermediate correction must not contain a cursor stack");
        });
        // Replay exactly the same packets against a server that had already picked
        // up another stack into the destination before receiving our clicks.
        inventory.setItem(9, incoming.copy());
        inventory.setItem(12, unexpected.copy());
        for (var click : clicks) {
            menu.clicked(click.slot(), click.button(), click.action(), player);
            assertTrue(menu.getCarried().isEmpty());
        }
        assertTrue(menu.getCarried().isEmpty());
        assertTrue(ItemStack.matches(parked, inventory.getItem(0)));
        assertTrue(ItemStack.matches(incoming, inventory.getItem(12)));
        assertTrue(ItemStack.matches(unexpected, inventory.getItem(9)));
    }

    @Test void delayedRoutingDoesNotReuseAnUnsettledSwapSource() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        homes.toggle(0, silk);
        homes.toggle(9, fortune);
        collect(batch, 9, silk, 1);
        assertEquals(1, afterPacket(batch, menu));
        collect(batch, 10, fortune, 1);
        batch.route(player, menu, homes, (id, button, action) -> fail("Unsettled source reused"),
                () -> fail("Unexpected equipment use"));
        serverSlot(batch, 0, silk);
        serverSlot(batch, 9, ItemStack.EMPTY);
        afterPacket(batch, menu);
        batch.tickReceipt();
        route(batch, menu);
        assertTrue(ItemStack.matches(fortune, inventory.getItem(9)));
        assertTrue(ItemStack.matches(silk, inventory.getItem(0)));
        assertTrue(inventory.getItem(10).isEmpty());
    }

    @Test void unechoedSwapExpiresBeforeTheWaitingPickupIsDiscarded() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        homes.toggle(0, silk);
        homes.toggle(9, fortune);
        collect(batch, 9, silk, 1);
        assertEquals(1, afterPacket(batch, menu));
        collect(batch, 10, fortune, 1);
        // Successful vanilla clicks need not be echoed. Both pickups can arrive
        // in one client tick, giving the pending move and waiting gain the same age.
        for (int i = 0; i < 20; i++) {
            batch.tickReceipt();
            if (batch.ready()) route(batch, menu);
        }
        assertTrue(ItemStack.matches(fortune, inventory.getItem(9)));
        assertTrue(ItemStack.matches(silk, inventory.getItem(0)));
        assertTrue(inventory.getItem(10).isEmpty());
    }

    @Test void overlappingFourToolNotificationsSurviveEveryArrivalOrder() {
        var menu = new InventoryMenu(inventory, false, player);
        var tools = new ItemStack[]{new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.NETHERITE_PICKAXE),
                new ItemStack(Items.NETHERITE_AXE), new ItemStack(Items.NETHERITE_SHOVEL)};
        for (int i = 0; i < tools.length; i++) homes.toggle(i, tools[i]);
        int[] landed = {0, 1, 2, 7};
        for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) for (int c = 0; c < 4; c++) {
            if (a == b || a == c || b == c) continue;
            int[] order = {a, b, c, 6-a-b-c};
            inventory.clearContent();
            var batch = new PickupBatch();
            for (ItemStack item : tools) batch.collected(item, 1, false);
            for (int i = 0; i < order.length; i++) {
                ItemStack item = tools[order[i]];
                batch.updated(landed[i], ItemStack.EMPTY, item);
                inventory.setItem(landed[i], item.copy());
            }
            assertFalse(batch.ready());
            ItemStack[] view = batch.preview(player, menu, homes);
            for (int i = 0; i < 4; i++) {
                ItemStack shown = view == null || view[i] == null ? inventory.getItem(i) : view[i];
                assertTrue(ItemStack.matches(tools[i], shown));
                assertTrue(ItemStack.matches(tools[order[i]], inventory.getItem(landed[i])));
            }
            batch.tickReceipt();
            assertTrue(batch.ready());
            route(batch, menu);
            for (int i = 0; i < 4; i++) assertTrue(ItemStack.matches(tools[i], inventory.getItem(i)));
            assertTrue(inventory.getItem(7).isEmpty());
        }
    }

    @Test void retriesBlockedFreshToolWhenHomeIsFreed() {
        homes.toggle(2, fortune);
        var menu = ChestMenu.threeRows(4, inventory);
        inventory.setItem(2, silk.copy());
        var batch = new PickupBatch();
        collect(batch, 7, fortune, 1);
        route(batch, menu);
        assertTrue(ItemStack.matches(silk, inventory.getItem(2)));
        batch.updated(2, silk, ItemStack.EMPTY);
        inventory.setItem(2, ItemStack.EMPTY);
        int[] actions = {0};
        batch.route(player, menu, homes, (id, button, action) -> {
            assertEquals(ContainerInput.SWAP, action);
            assertEquals(2, button);
            assertEquals(7, menu.getSlot(id).getContainerSlot());
            menu.clicked(id, button, action, player);
            actions[0]++;
        }, () -> fail("Unexpected use of the selected item"));
        assertEquals(1, actions[0]);
        assertTrue(menu.getCarried().isEmpty());
        assertTrue(ItemStack.matches(fortune, inventory.getItem(2)));
        assertTrue(inventory.getItem(7).isEmpty());
    }

    @Test void identicalReceiptsCombineAcrossSlotsAndExpireIndependently() {
        var batch = new PickupBatch();
        var menu = new InventoryMenu(inventory, false, player);
        var stone = new ItemStack(Items.COBBLESTONE);
        homes.toggle(20, stone);
        batch.collected(stone, 9, false);
        for (int i = 0; i < 19; i++) batch.tickReceipt();
        batch.collected(stone, 3, false);
        batch.collected(stone, 4, false);
        batch.tickReceipt();
        for (int i = 0; i < 2; i++) {
            ItemStack after = stone.copyWithCount(5);
            batch.updated(i, ItemStack.EMPTY, after);
            inventory.setItem(i, after);
        }
        route(batch, menu);
        assertEquals(7, inventory.getItem(20).getCount());
        assertEquals(3, inventory.getItem(1).getCount());
    }

    @Test void manualInteractionCancelsBothBlockedToolsAndOutstandingReceipts() {
        var batch = new PickupBatch();
        var menu = new InventoryMenu(inventory, false, player);
        homes.toggle(2, fortune);
        inventory.setItem(2, silk.copy());
        collect(batch, 7, fortune, 1);
        batch.collected(silk, 1, false);
        route(batch, menu);
        batch.clear();
        inventory.setItem(2, ItemStack.EMPTY);
        batch.updated(2, silk, ItemStack.EMPTY);
        batch.updated(8, ItemStack.EMPTY, silk);
        assertFalse(batch.hasGains());
        for (int i = 0; i < 20; i++) batch.tickReceipt();
        assertTrue(batch.finished());
        route(batch, menu);
        assertTrue(ItemStack.matches(fortune, inventory.getItem(7)));
    }

    @Test void pickupPreviewShowsOnlyOverflowFromTheNewSlotAndClearsOnInteraction() {
        var menu = ChestMenu.threeRows(4, inventory);
        var stone = new ItemStack(Items.COBBLESTONE);
        homes.toggle(20, stone);
        inventory.setItem(0, stone.copyWithCount(62));
        inventory.setItem(20, stone.copyWithCount(61));
        var batch = new PickupBatch();
        batch.collected(stone, 5, false);
        assertNull(batch.preview(player, menu, homes));
        serverSlot(batch, 0, stone.copyWithCount(64));
        serverSlot(batch, 1, stone.copyWithCount(3));
        ItemStack[] view = batch.preview(player, menu, homes);
        assertNull(view[0]);
        assertTrue(view[1].isEmpty());
        assertEquals(64, view[20].getCount());
        assertEquals(64, inventory.getItem(0).getCount());
        assertEquals(61, inventory.getItem(20).getCount());
        menu.setCarried(silk);
        assertNull(batch.preview(player, menu, homes));
        menu.setCarried(ItemStack.EMPTY);
        batch.clear();
        assertNull(batch.preview(player, menu, homes));
    }

    @Test void pickupPreviewUsesActualOccupantsAndFollowsLaterUpdates() {
        var menu = new InventoryMenu(inventory, false, player);
        var batch = new PickupBatch();
        homes.toggle(0, silk);
        homes.toggle(4, fortune);
        inventory.setItem(4, new ItemStack(Items.APPLE));
        collect(batch, 0, fortune, 1);
        var view = batch.preview(player, menu, homes);
        assertNull(view[4]);
        assertTrue(view[0].isEmpty());
        assertTrue(ItemStack.matches(fortune, view[1]));
        batch.updated(4, inventory.getItem(4), ItemStack.EMPTY);
        inventory.setItem(4, ItemStack.EMPTY);
        view = batch.preview(player, menu, homes);
        assertNull(view[1]);
        assertTrue(ItemStack.matches(fortune, view[4]));
        route(batch, menu);
        assertTrue(ItemStack.matches(view[4], inventory.getItem(4)));
        assertNull(batch.preview(player, menu, homes));
    }

    @ParameterizedTest @ValueSource(strings = {"HEAD", "CHEST", "LEGS", "FEET"})
    void armorPickupUsesOnlyItsMatchingEmptyEquipmentSlot(String name) {
        var equipment = EquipmentSlot.valueOf(name);
        var item = new ItemStack(switch (equipment) {
            case HEAD -> Items.DIAMOND_HELMET;
            case CHEST -> Items.DIAMOND_CHESTPLATE;
            case LEGS -> Items.DIAMOND_LEGGINGS;
            default -> Items.DIAMOND_BOOTS;
        });
        item.set(DataComponents.CUSTOM_NAME, Component.literal("Survival kit"));
        when(player.canUseSlot(equipment)).thenReturn(true);
        when(player.isEquippableInSlot(any(), eq(equipment))).thenReturn(true);
        int index = equipment.getIndex(36);
        var menu = new InventoryMenu(inventory, false, player);
        homes.toggle(index, item);
        homes.toggle(1, item);
        homes = reopen();
        var batch = new PickupBatch();
        item.setDamageValue(101);
        collect(batch, 1, item, 1);
        var preview = batch.preview(player, menu, homes);
        assertTrue(ItemStack.matches(item, preview[index]));
        assertTrue(preview[1].isEmpty());
        route(batch, menu);
        assertTrue(ItemStack.matches(item, inventory.getItem(index)));
        serverSlot(batch, 1, ItemStack.EMPTY);
        serverSlot(batch, index, item);
        batch.takeImmediateCandidate();
        collect(batch, 2, item, 1);
        route(batch, menu);
        assertTrue(ItemStack.matches(item, inventory.getItem(index)));
        assertTrue(ItemStack.matches(item, inventory.getItem(1)));
        inventory.setItem(index, ItemStack.EMPTY);
        ItemStack spare = new ItemStack(item.getItem());
        collect(batch, 3, spare, 1);
        route(batch, menu);
        assertTrue(inventory.getItem(index).isEmpty());
        assertTrue(homes.toggle(index, ItemStack.EMPTY));
        assertTrue(reopen().icon(index).isEmpty());
    }

    @Test void intermediateEquipSnapshotPreservesLaterClicksAndAcceptsServerCorrections() {
        var ownMenu = new InventoryMenu(inventory, false, player);
        var chest = ChestMenu.threeRows(1, inventory);
        var sync = new ArmorEquipSync();
        var sword = new ItemStack(Items.NETHERITE_SWORD);
        inventory.setItem(39, new ItemStack(Items.NETHERITE_HELMET));
        sync.equipped(inventory, 39, 7);
        var snapshot = ownMenu.slots.stream().map(slot -> slot.getItem().copy()).toList();
        inventory.setItem(0, sword.copy());
        sync.clicked(chest, java.util.List.of(at(chest, 0).index));
        var corrected = new java.util.ArrayList<>(snapshot);
        corrected.set(at(ownMenu, 19).index, new ItemStack(Items.APPLE));
        var shown = sync.reconcile(ownMenu, corrected);
        assertTrue(ItemStack.matches(sword, shown.get(at(ownMenu, 0).index)));
        assertTrue(shown.get(at(ownMenu, 19).index).is(Items.APPLE));
        assertSame(corrected, sync.reconcile(ownMenu, corrected));

        inventory.setItem(0, ItemStack.EMPTY);
        sync.equipped(inventory, 39, 8);
        inventory.setItem(0, sword.copy());
        sync.clicked(chest, java.util.List.of(at(chest, 0).index));
        corrected.set(at(ownMenu, 0).index, new ItemStack(Items.DIRT));
        assertSame(corrected, sync.reconcile(ownMenu, corrected));
        sync.acknowledged(8);
        assertSame(snapshot, sync.reconcile(ownMenu, snapshot));
    }

    @Test void movingTheSwordBeforeEquipConfirmationKeepsItsNewSlot() {
        var ownMenu = new InventoryMenu(inventory, false, player);
        var chest = ChestMenu.threeRows(1, inventory);
        var sync = new ArmorEquipSync();
        inventory.setItem(39, new ItemStack(Items.NETHERITE_HELMET));
        sync.equipped(inventory, 39, 10);
        var before = ownMenu.slots.stream().map(slot -> slot.getItem().copy()).toList();
        inventory.setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        sync.clicked(chest, java.util.List.of(at(chest, 0).index));
        chest.clicked(at(chest, 0).index, 0, ContainerInput.PICKUP, player);
        chest.clicked(at(chest, 14).index, 0, ContainerInput.PICKUP, player);
        sync.clicked(chest, java.util.List.of(at(chest, 0).index, at(chest, 14).index));
        var after = sync.reconcile(ownMenu, before);
        assertTrue(after.get(at(ownMenu, 0).index).isEmpty());
        assertTrue(after.get(at(ownMenu, 14).index).is(Items.NETHERITE_SWORD));
    }

    @Test void failedEquipRestoresTheChestAndSelectedStack() {
        var menu = ChestMenu.threeRows(1, inventory);
        var source = menu.getSlot(11);
        var boots = new ItemStack(Items.DIAMOND_BOOTS);
        var held = new ItemStack(Items.COBBLESTONE, 37);
        inventory.setItem(0, held.copy());
        source.set(boots.copy());
        var clicks = (PickupBatch.Click)(id, key, action) -> menu.clicked(id, key, action, player);
        ArmorReservations.equipFromHand(player, menu, source, clicks, () -> {
            assertTrue(ItemStack.matches(boots, inventory.getSelectedItem()));
            assertTrue(source.getItem().isEmpty());
        });
        assertTrue(ItemStack.matches(boots, source.getItem()));
        assertTrue(ItemStack.matches(held, inventory.getSelectedItem()));
        assertTrue(menu.getCarried().isEmpty());
    }

    @Test void anOccupiedArmorSlotKeepsItsOriginalItem() {
        var menu = new InventoryMenu(inventory, false, player);
        var helmet = new ItemStack(Items.DIAMOND_HELMET);
        var worn = new ItemStack(Items.IRON_HELMET);
        worn.set(DataComponents.CUSTOM_NAME, Component.literal("Keep equipped"));
        homes.toggle(39, helmet);
        inventory.setItem(39, worn.copy());
        var batch = new PickupBatch();
        collect(batch, 2, helmet, 1);
        assertNull(batch.preview(player, menu, homes));
        route(batch, menu);
        assertTrue(ItemStack.matches(worn, inventory.getItem(39)));
        assertTrue(ItemStack.matches(helmet, inventory.getItem(2)));
    }

    @Test void materialAndCustomRulesPersistAlongsideLegacyExactItems() {
        var axe = new ItemStack(Items.DIAMOND_AXE);
        var materials = java.util.List.of(Items.WOODEN_SWORD, Items.STONE_SWORD, Items.COPPER_SWORD,
                Items.IRON_SWORD, Items.GOLDEN_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD);
        var swords = registries.lookupOrThrow(Registries.ENCHANTMENT);
        var sharp = new ItemStack(Items.NETHERITE_SWORD);
        sharp.set(DataComponents.CUSTOM_NAME, Component.literal("Twin"));
        var smite = sharp.copy();
        var weaker = sharp.copy();
        sharp.enchant(swords.getOrThrow(Enchantments.SHARPNESS), 5);
        smite.enchant(swords.getOrThrow(Enchantments.SMITE), 5);
        weaker.enchant(swords.getOrThrow(Enchantments.SHARPNESS), 4);
        var entries = java.util.List.of(new ReservationRule.Entry(silk, false), new ReservationRule.Entry(axe, true),
                new ReservationRule.Entry(sharp, false), new ReservationRule.Entry(smite, false));
        assertTrue(homes.toggle(8, fortune));
        assertTrue(homes.set(7, ReservationRule.list(entries)));
        assertTrue(homes.set(6, ReservationRule.family(ItemFamily.byId("minecraft:swords"))));
        for (int i = 0; i < materials.size(); i++)
            assertTrue(homes.set(i + 10, ReservationRule.type(materials.get(i))));
        homes = reopen();
        assertEquals(ReservationRule.Mode.FAMILY, homes.rule(6).mode());
        assertEquals(1, homes.rank(7, sharp));
        assertEquals(1, homes.rank(7, smite));
        assertEquals(ReservationRule.OVERFLOW, homes.rank(7, weaker));
        assertEquals(0, homes.rank(8, fortune));
        assertEquals(ReservationRule.OVERFLOW, homes.rank(7, fortune));
        silk.setDamageValue(240);
        assertEquals(1, homes.rank(7, silk));
        axe.set(DataComponents.CUSTOM_NAME, Component.literal("Lumber"));
        assertEquals(2, homes.rank(7, axe));
        for (int i = 0; i < materials.size(); i++) {
            var named = new ItemStack(materials.get(i));
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Blade"));
            assertEquals(2, homes.rank(i + 10, named));
            assertEquals(ReservationRule.OVERFLOW, homes.rank(i + 10, axe));
        }
        assertTrue(homes.toggle(7, ItemStack.EMPTY));
        assertNull(reopen().rule(7));
    }

    @Test void exactAndListedSwordsBeatMaterialDuringWithdrawalAndPickup() {
        var menu = ChestMenu.threeRows(1, inventory);
        var blade = new ItemStack(Items.NETHERITE_SWORD);
        blade.set(DataComponents.CUSTOM_NAME, Component.literal("Blade"));
        homes.set(8, ReservationRule.type(Items.NETHERITE_SWORD));
        homes.set(5, ReservationRule.list(java.util.List.of(new ReservationRule.Entry(blade, false))));
        homes.toggle(4, blade);
        menu.getSlot(0).set(blade.copy());
        shift(menu, menu.getSlot(0));
        assertTrue(ItemStack.matches(blade, inventory.getItem(4)));
        var batch = new PickupBatch();
        collect(batch, 8, blade, 1);
        assertTrue(ItemStack.matches(blade, batch.preview(player, menu, homes)[5]));
        route(batch, menu);
        assertTrue(ItemStack.matches(blade, inventory.getItem(5)));
        assertTrue(inventory.getItem(8).isEmpty());
        menu.getSlot(0).set(new ItemStack(Items.NETHERITE_SWORD));
        shift(menu, menu.getSlot(0));
        assertTrue(inventory.getItem(8).is(Items.NETHERITE_SWORD));
    }

    @Test void oldSwordRulesStillLoad() throws Exception {
        java.nio.file.Files.writeString(directory.resolve("slots.json"), """
                {"0":{"rule":"SWORDS"},"1":{"rule":"MATERIAL","entries":[{"typeOnly":true,"item":{"id":"minecraft:diamond_sword","count":1}}]}}
                """);
        homes = reopen();
        assertEquals("minecraft:swords", homes.rule(0).family().id());
        assertEquals(2, homes.rank(1, new ItemStack(Items.DIAMOND_SWORD)));
        assertEquals(ReservationRule.OVERFLOW, homes.rank(1, fortune));
    }

    @Test void registryMaterialFamiliesAndWeaponPrioritySurviveRestart() {
        homes.set(2, ReservationRule.family(ItemFamily.byId("variants/minecraft:horse_armor")));
        homes.set(3, ReservationRule.family(ItemFamily.byId("item/minecraft:mace")));
        homes.set(4, ReservationRule.family(ItemFamily.byId("weapons")));
        homes.set(5, ReservationRule.type(Items.MACE));
        homes = reopen();
        assertEquals(3, homes.rank(2, new ItemStack(Items.IRON_HORSE_ARMOR)));
        assertEquals(3, homes.rank(2, new ItemStack(Items.DIAMOND_HORSE_ARMOR)));
        assertEquals(ReservationRule.OVERFLOW, homes.rank(2, new ItemStack(Items.IRON_CHESTPLATE)));
        var mace = new ItemStack(Items.MACE);
        mace.set(DataComponents.CUSTOM_NAME, Component.literal("Thunder"));
        assertEquals(2, homes.rank(5, mace));
        assertEquals(3, homes.rank(3, mace));
        assertEquals(4, homes.rank(4, mace));
        assertEquals(ReservationRule.OVERFLOW, homes.rank(4, new ItemStack(Items.STICK)));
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
        var menu = storageMenu(type);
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

    private AbstractContainerMenu storageMenu(String type) {
        return switch (type) {
            case "double chest" -> ChestMenu.sixRows(4, inventory);
            case "hopper" -> new HopperMenu(4, inventory);
            case "shulker" -> new ShulkerBoxMenu(4, inventory);
            case "dropper", "dispenser" -> new DispenserMenu(4, inventory);
            default -> ChestMenu.threeRows(4, inventory);
        };
    }

    @ParameterizedTest @ValueSource(strings = {"chest", "double chest", "barrel", "ender chest", "shulker", "hopper", "dropper", "dispenser"})
    void protectionAcrossStorageTypes(String type) {
        var menu = storageMenu(type);
        homes.toggle(4, silk);
        for (int i = 0; i < 36; i++) if (i != 4) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        var source = menu.getSlot(0);
        source.set(new ItemStack(Items.IRON_AXE));
        assertEquals(Routing.Result.RESERVED_SPACE, transfer(menu, source, null, true));
        assertTrue(source.getItem().is(Items.IRON_AXE));
        assertTrue(inventory.getItem(4).isEmpty());
        source.set(silk.copy());
        assertEquals(Routing.Result.HANDLED, transfer(menu, source, null, true));
        assertTrue(Reservations.matches(silk, inventory.getItem(4)));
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
