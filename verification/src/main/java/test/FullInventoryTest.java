package test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.inventorysense.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Callable;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;

/** Exercises the production mod in a disposable survival world, not a mocked inventory. */
public class FullInventoryTest extends LatencyTest implements ClientModInitializer {
    private static final int SIZE = 41;
    private static final Path RESULTS = Path.of("full-inventory-results.tsv");
    private final List<Integer> drops = new ArrayList<>();
    private int passed, failed;
    private String scenario;
    private ItemStack[] samples;
    private ItemStack[] expectedForRecovery;
    private BlockPos chest;

    @Override public void onInitializeClient() {
        Thread.ofPlatform().daemon().name("Fully reserved inventory checks").start(() -> {
            try {
                while ((mc = Minecraft.getInstance()) == null) Thread.sleep(100);
                waitFor(() -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
                client(() -> {
                    mc.options.pauseOnLostFocus = false;
                    mc.createWorldOpenFlows().createFreshLevel("FullInventoryTest",
                            new LevelSettings("Fully reserved inventory", GameType.SURVIVAL,
                                    LevelSettings.DifficultySettings.DEFAULT, false, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(9999L, false, false), WorldPresets::createNormalWorldDimensions, mc.gui.screen());
                    return null;
                });
                waitFor(() -> mc.player != null && mc.gui.screen() == null);
                server(() -> {
                    var p = sp();
                    p.getAbilities().invulnerable = true;
                    p.onUpdateAbilities();
                    var center = p.blockPosition();
                    for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                        var base = center.offset(x, -1, z);
                        p.level().setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
                        for (int y = 1; y <= 4; y++) p.level().setBlockAndUpdate(base.above(y), Blocks.AIR.defaultBlockState());
                    }
                    chest = center.offset(2, 0, 0);
                    p.level().setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
                    a = center.offset(-2, -1, 0);
                });
                Thread.sleep(300);
                Files.writeString(RESULTS, "round\tscenario\tresult\telapsed_ms\tdetail\n");
                for (int round = 1; round <= 3; round++) {
                    final int seed = round;
                    run(round, "reverse-36-single-items", () -> pickup(seed, 0));
                    run(round, "shuffled-36-mixed-stacks", () -> pickup(seed, 1));
                    run(round, "staggered-36-mixed-stacks", () -> pickup(seed, 2));
                    run(round, "inventory-open-36-pickups", () -> pickup(seed, 3));
                    run(round, "chest-open-36-pickups", () -> pickup(seed, 4));
                    run(round, "18-occupied-18-new-pickups", () -> pickup(seed, 5));
                    run(round, "blocked-home-reserved-overflow", () -> blockedHome(seed));
                    run(round, "full-inventory-unmatched-drop", () -> fullOverflow(seed));
                    run(round, "full-inventory-partial-merge", () -> partialMerge(seed));
                    run(round, "sort-full-36-item-cycle", () -> sortCycle(seed));
                    run(round, "27-chest-withdrawals-9-occupied", () -> withdraw(seed));
                    run(round, "41-reservations-with-equipment", () -> equipment(seed));
                    run(round, "main-refill-reserved-donor", () -> refill(false, false));
                    run(round, "offhand-refill-reserved-donor", () -> refill(true, false));
                    run(round, "main-refill-unreserved-donor-control", () -> refill(false, true));
                    run(round, "offhand-refill-unreserved-donor-control", () -> refill(true, true));
                }
                Files.writeString(Path.of(failed == 0 ? "pass.txt" : "fail.txt"),
                        "Fully reserved inventory: " + passed + " passed, " + failed + " failed. See " + RESULTS);
            } catch (Throwable e) {
                e.printStackTrace();
                try { Files.writeString(Path.of("fail.txt"), e.toString()); } catch (Exception ignored) {}
            } finally { if (mc != null) mc.execute(mc::stop); }
        });
    }

    private interface Case { void execute() throws Exception; }
    private void run(int round, String name, Case test) throws Exception {
        if (!name.matches(System.getProperty("inventorysense.caseFilter", ".*"))) return;
        scenario = round + "-" + name;
        expectedForRecovery = null;
        Files.writeString(Path.of("progress.txt"), scenario);
        long start = System.nanoTime();
        String detail = "client/server slots, quantities, ground items and empty cursor";
        String result = "PASS";
        try { test.execute(); passed++; }
        catch (Throwable e) {
            failed++; result = "FAIL"; detail = e.toString().replace('\n', ' ').replace('\t', ' ');
            Files.writeString(Path.of(scenario + "-failure.txt"), detail + "\n" + diagnostic());
            if (expectedForRecovery != null && Boolean.getBoolean("inventorysense.sortRecovery")) {
                try { detail += "; sort_recovery=" + recoverBySorting(); }
                catch (Throwable recoveryError) { detail += "; sort_recovery_error=" + recoveryError; }
            }
        }
        Files.writeString(RESULTS, round + "\t" + name + "\t" + result + "\t"
                + (System.nanoTime() - start) / 1_000_000 + "\t" + detail + "\n", StandardOpenOption.APPEND);
    }

    private static ItemStack[] empty() {
        ItemStack[] result = new ItemStack[SIZE]; Arrays.fill(result, ItemStack.EMPTY); return result;
    }
    private ItemStack[] makeSamples(int seed, boolean varied) {
        ItemStack[] result = empty();
        Item[] materials = {Items.COBBLESTONE, Items.OAK_PLANKS, Items.TORCH, Items.IRON_INGOT,
                Items.BREAD, Items.ARROW, Items.STONE, Items.DIRT, Items.DIAMOND_PICKAXE};
        for (int i = 0; i < 36; i++) {
            var item = new ItemStack(varied ? materials[i % materials.length] : Items.COBBLESTONE);
            item.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved " + seed + " slot " + i));
            if (varied) item.setCount(1 + (i * 13 + seed * 7) % item.getMaxStackSize());
            result[i] = item;
        }
        return result;
    }
    private void reset(ItemStack[] initial, ItemStack[] rules, int unreserved) throws Exception {
        client(() -> { if (mc.gui.screen() != null) mc.gui.screen().onClose(); HotbarRefill.cancelBoth(); return null; });
        waitFor(() -> mc.player.containerMenu == mc.player.inventoryMenu);
        waitServer(() -> sp().containerMenu == sp().inventoryMenu);
        server(() -> {
            // Clearing the generated terrain can drop seeds or flowers. They
            // are unrelated to the scenario and must not occupy a reserved slot.
            sp().level().getEntitiesOfClass(ItemEntity.class, sp().getBoundingBox().inflate(32))
                    .forEach(entity -> entity.discard());
            for (int id : drops) { var entity = sp().level().getEntity(id); if (entity != null) entity.discard(); }
            drops.clear();
            var p = sp();
            p.getInventory().clearContent();
            for (int i = 0; i < SIZE; i++) p.getInventory().setItem(i, initial[i].copy());
            p.inventoryMenu.setCarried(ItemStack.EMPTY);
            // Reset the carried stack authoritatively too: a failed previous
            // case may have left a cursor item despite the screen being closed.
            p.inventoryMenu.broadcastFullState();
            if (p.level().getBlockEntity(chest) instanceof net.minecraft.world.Container storage) storage.clearContent();
            p.level().setBlockAndUpdate(a, Blocks.STONE.defaultBlockState());
            p.level().setBlockAndUpdate(a.above(), Blocks.AIR.defaultBlockState());
        });
        waitFor(() -> matches(mc.player.getInventory(), initial) && menu().getCarried().isEmpty());
        client(() -> { ((PickupBatch.Session) mc.getConnection()).inventorysense$cancelPickups(); return null; });
        // Avoid treating transient Windows file locks during synthetic bulk setup
        // as a gameplay result. Each failed save gets a bounded, visible retry.
        for (int i = 0; i < SIZE; i++) {
            final int slot = i;
            boolean saved = false;
            for (int retry = 0; retry < 10 && !saved; retry++) {
                saved = client(() -> ClientReservations.store(mc).set(slot,
                        slot == unreserved || rules[slot].isEmpty() ? null : ReservationRule.exact(rules[slot])));
                Thread.sleep(30);
            }
            require(saved, "save reservation " + slot);
        }
        client(() -> {
            var store = ClientReservations.store(mc);
            for (int i = 0; i < 36; i++) require((store.rule(i) != null) == (i != unreserved), "reservation coverage " + i);
            return null;
        });
        Thread.sleep(150);
        client(() -> { require(matches(mc.player.getInventory(), initial) && menu().getCarried().isEmpty(), "clean client fixture"); return null; });
        server(() -> {
            require(matches(sp().getInventory(), initial), "clean server fixture");
            require(sp().level().getEntitiesOfClass(ItemEntity.class, sp().getBoundingBox().inflate(8)).isEmpty(), "clean test arena");
        });
    }
    private static boolean matches(Inventory inventory, ItemStack[] expected) {
        for (int i = 0; i < SIZE; i++) if (!ItemStack.matches(inventory.getItem(i), expected[i])) return false;
        return true;
    }
    private List<Integer> order(int seed, boolean reverse, int start, int end) {
        var order = new ArrayList<Integer>(); for (int i = start; i < end; i++) order.add(i);
        if (reverse) Collections.reverse(order); else Collections.shuffle(order, new Random(seed));
        return order;
    }
    private void spawn(ItemStack item, int delay) {
        var p = sp();
        var entity = new ItemEntity(p.level(), p.getX(), p.getY() + .1, p.getZ(), item.copy(), 0, 0, 0);
        entity.setPickUpDelay(delay); p.level().addFreshEntity(entity); drops.add(entity.getId());
    }
    private Map<String,Integer> ground() {
        var result = new TreeMap<String,Integer>();
        for (int id : drops) if (sp().level().getEntity(id) instanceof ItemEntity entity)
            result.merge(identity(entity.getItem()), entity.getItem().getCount(), Integer::sum);
        return result;
    }
    private static String identity(ItemStack item) { return item.getItem() + " / " + item.getHoverName().getString(); }
    private void verify(ItemStack[] expected, Map<String,Integer> expectedGround, boolean chestEmpty) throws Exception {
        expectedForRecovery = expected;
        long deadline = System.nanoTime() + 12_000_000_000L;
        boolean good;
        do {
            good = client(() -> matches(mc.player.getInventory(), expected) && menu().getCarried().isEmpty())
                    && mc.getSingleplayerServer().submit(() -> matches(sp().getInventory(), expected)
                        && sp().containerMenu.getCarried().isEmpty() && ground().equals(expectedGround)).get();
            if (!good) Thread.sleep(30);
        } while (!good && System.nanoTime() < deadline);
        require(good, "inventory did not converge");
        Thread.sleep(350);
        client(() -> { require(matches(mc.player.getInventory(), expected) && menu().getCarried().isEmpty(), "stable client inventory"); return null; });
        server(() -> {
            require(matches(sp().getInventory(), expected) && sp().containerMenu.getCarried().isEmpty(), "stable server inventory");
            require(ground().equals(expectedGround), "ground conservation");
            if (chestEmpty && sp().level().getBlockEntity(chest) instanceof net.minecraft.world.Container storage)
                require(storage.isEmpty(), "chest untouched/fully withdrawn");
        });
    }
    private void pickup(int seed, int variant) throws Exception {
        samples = makeSamples(seed, variant != 0);
        ItemStack[] initial = empty();
        if (variant == 5) for (int i = 0; i < 18; i++) initial[i] = samples[i].copy();
        reset(initial, samples, -1);
        if (variant == 3) screen();
        if (variant == 4) openChest();
        var order = order(seed, variant == 0, variant == 5 ? 18 : 0, 36);
        server(() -> { for (int n = 0; n < order.size(); n++) spawn(samples[order.get(n)], 20 + (variant == 2 ? n / 3 * 2 : 0)); });
        verify(samples, Map.of(), true);
    }
    private void blockedHome(int seed) throws Exception {
        samples = makeSamples(seed, false);
        ItemStack[] expected = empty(); expected[4] = new ItemStack(Items.DIRT, 17);
        reset(expected, samples, -1);
        expected[0] = samples[4].copy();
        server(() -> spawn(samples[4], 20));
        verify(expected, Map.of(), true);
    }
    private void fullOverflow(int seed) throws Exception {
        samples = makeSamples(seed, false); for (int i = 0; i < 36; i++) samples[i].setCount(64);
        reset(samples, samples, -1);
        var extra = new ItemStack(Items.DIRT, 7); server(() -> spawn(extra, 20));
        Thread.sleep(1600); verify(samples, Map.of(identity(extra), 7), true);
    }
    private void partialMerge(int seed) throws Exception {
        samples = makeSamples(seed, false); for (int i = 0; i < 36; i++) samples[i].setCount(64);
        ItemStack[] initial = samples.clone(); initial[0] = samples[0].copyWithCount(60);
        reset(initial, samples, -1); server(() -> spawn(samples[0].copyWithCount(7), 20));
        verify(samples, Map.of(identity(samples[0]), 3), true);
    }
    private void sortCycle(int seed) throws Exception {
        samples = makeSamples(seed, true);
        ItemStack[] initial = empty(); for (int i = 0; i < 36; i++) initial[i] = samples[(i + seed) % 36].copy();
        reset(initial, samples, -1); screen();
        client(() -> {
            hover(own(0)); var event = new KeyEvent(InputConstants.KEY_K, 'k', 0);
            mc.keyboardHandler.keyPress(mc.getWindow().handle(), InputConstants.PRESS, event);
            mc.keyboardHandler.keyPress(mc.getWindow().handle(), InputConstants.RELEASE, event); return null;
        });
        verify(samples, Map.of(), true);
    }
    private void openChest() throws Exception {
        client(() -> { mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false)); return null; });
        waitFor(() -> mc.gui.screen() != null && !(menu() instanceof InventoryMenu));
    }
    private void withdraw(int seed) throws Exception {
        samples = makeSamples(seed, true); ItemStack[] initial = empty();
        for (int i = 27; i < 36; i++) initial[i] = samples[i].copy();
        reset(initial, samples, -1); openChest();
        var order = order(seed, false, 0, 27);
        server(() -> { for (int i = 0; i < 27; i++) sp().containerMenu.getSlot(i).set(samples[order.get(i)].copy()); sp().containerMenu.broadcastChanges(); });
        waitFor(() -> menu().getSlot(26).hasItem());
        client(() -> {
            for (int i = 0; i < 27; i++) {
                var slot = menu().getSlot(i);
                var event = new MouseButtonEvent(origin("leftPos") + slot.x + 8, origin("topPos") + slot.y + 8,
                        new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOD_SHIFT));
                mc.gui.screen().mouseClicked(event, false); mc.gui.screen().mouseReleased(event);
            }
            return null;
        });
        verify(samples, Map.of(), true);
    }
    private void equipment(int seed) throws Exception {
        samples = makeSamples(seed, true);
        Item[] equipment = {Items.DIAMOND_BOOTS, Items.DIAMOND_LEGGINGS, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_HELMET, Items.SHIELD};
        for (int i = 0; i < 5; i++) samples[36+i] = new ItemStack(equipment[i]);
        reset(empty(), samples, -1);
        var order = order(seed, false, 0, SIZE);
        server(() -> { for (int i : order) spawn(samples[i], 20); });
        verify(samples, Map.of(), true);
    }
    private void refill(boolean offhand, boolean donorUnreserved) throws Exception {
        samples = makeSamples(123, false);
        Item item = offhand ? Items.TORCH : Items.COBBLESTONE;
        samples[0] = offhand ? new ItemStack(Items.IRON_PICKAXE) : new ItemStack(item);
        samples[9] = new ItemStack(item, 23);
        if (offhand) samples[40] = new ItemStack(item);
        ItemStack[] initial = samples.clone(); initial[4] = ItemStack.EMPTY;
        reset(initial, samples, donorUnreserved ? 9 : -1);
        server(() -> spawn(samples[4], 20));
        client(() -> {
            var result = mc.gameMode.useItemOn(mc.player, offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(a).add(0,.5,0), Direction.UP, a, false));
            require(result.consumesAction(), "last block placed");
            require(inv(offhand ? 40 : 0).getCount() == (donorUnreserved ? 23 : 0), "reserved donor policy / immediate refill");
            return null;
        });
        ItemStack[] expected = samples.clone(); expected[offhand ? 40 : 0] = donorUnreserved ? new ItemStack(item, 23) : ItemStack.EMPTY;
        if (donorUnreserved) expected[9] = ItemStack.EMPTY;
        verify(expected, Map.of(), true);
        server(() -> require(sp().level().getBlockState(a.above()).is(offhand ? Blocks.TORCH : Blocks.COBBLESTONE), "server placement"));
    }
    private String diagnostic() throws Exception {
        String local = client(() -> describe(mc.player.getInventory()) + "\ncursor=" + menu().getCarried());
        String remote = mc.getSingleplayerServer().submit(() -> describe(sp().getInventory()) + "\nground=" + ground()
                + "\ncursor=" + sp().containerMenu.getCarried()).get();
        String expected = "";
        if (expectedForRecovery != null) for (int i = 0; i < SIZE; i++) {
            var item = expectedForRecovery[i];
            if (!item.isEmpty()) expected += i + "=" + item + " " + item.getHoverName().getString() + "\n";
        }
        return "CLIENT\n" + local + "\nSERVER\n" + remote + "\nEXPECTED\n" + expected;
    }
    private boolean recoverBySorting() throws Exception {
        client(() -> { if (mc.gui.screen() != null) mc.gui.screen().onClose(); return null; });
        waitFor(() -> menu() instanceof InventoryMenu);
        screen();
        client(() -> {
            hover(own(0)); var event = new KeyEvent(InputConstants.KEY_K, 'k', 0);
            mc.keyboardHandler.keyPress(mc.getWindow().handle(), InputConstants.PRESS, event);
            mc.keyboardHandler.keyPress(mc.getWindow().handle(), InputConstants.RELEASE, event); return null;
        });
        Thread.sleep(800);
        return client(() -> matches(mc.player.getInventory(), expectedForRecovery) && menu().getCarried().isEmpty())
                && mc.getSingleplayerServer().submit(() -> matches(sp().getInventory(), expectedForRecovery)
                    && sp().containerMenu.getCarried().isEmpty() && ground().isEmpty()).get();
    }
    private static String describe(Inventory inventory) {
        var text = new StringBuilder();
        for (int i = 0; i < SIZE; i++) if (!inventory.getItem(i).isEmpty()) text.append(i).append('=').append(inventory.getItem(i)).append(' ').append(inventory.getItem(i).getHoverName().getString()).append('\n');
        return text.toString();
    }
}
