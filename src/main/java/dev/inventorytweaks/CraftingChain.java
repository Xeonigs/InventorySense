package dev.inventorytweaks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import java.util.*;

public final class CraftingChain {
    record Placement(int source, int cell, Item item) {}
    record Deposit(int slot, int count) {}
    record Batch(ItemStack output, List<Placement> placements, List<Deposit> deposits) {}

    private record Preview(AbstractCraftingMenu menu, Screen screen, List<RecipeCollection> recipes,
                           ItemStack[] inventory, ReservationRule[] rules, ItemStack output, Run single, Run bulk,
                           List<ItemStack> materials, List<ItemStack> bulkMaterials) {
        boolean valid(Minecraft mc) {
            if (!playing(mc, menu) || mc.gui.screen() != screen || !menu.getCarried().isEmpty()
                    || menu.getResultSlot().hasItem() || menu.getInputGridSlots().stream().anyMatch(Slot::hasItem)
                    || mc.player.getRecipeBook().getCollections() != recipes) return false;
            var homes = ClientReservations.store(mc);
            for (int i = 0; i < inventory.length; i++) {
                if (!ItemStack.matches(inventory[i], mc.player.getInventory().getItem(i)) || rules[i] != homes.rule(i)) return false;
            }
            return true;
        }
    }

    private static Preview preview;
    private static CraftingChain active;
    private boolean clicking;
    private final AbstractCraftingMenu menu;
    private final Screen screen;
    private final Run plan;
    private final BitSet workingSlots = new BitSet(Inventory.INVENTORY_SIZE);
    private final Deque<Batch> batches;
    private final ItemStack finalCursor;
    private int repeats, waitTicks;
    private boolean confirmedOutput;
    private enum Phase { PLACE, TAKE, STORE }
    private Phase phase = Phase.PLACE;

    record Run(List<Batch> batches, ItemStack[] inventory, int crafts) {}

    private CraftingChain(Preview selected, Run plan, boolean shift) {
        this.menu = selected.menu;
        this.screen = selected.screen;
        this.plan = plan;
        this.batches = new ArrayDeque<>(plan.batches);
        this.finalCursor = shift ? ItemStack.EMPTY : selected.output;
        for (var batch : batches) {
            for (var part : batch.placements) workingSlots.set(part.source);
            for (var deposit : batch.deposits) workingSlots.set(deposit.slot);
        }
    }

    private static boolean playing(Minecraft mc, AbstractCraftingMenu menu) {
        return mc.player != null && mc.gameMode != null && mc.level != null && mc.player.isAlive()
                && !mc.player.isCreative() && !mc.player.isSpectator() && mc.player.containerMenu == menu
                && mc.gui.screen() instanceof AbstractRecipeBookScreen<?>;
    }

    /** Each open book owns its parsed catalog. Vanilla replaces the collection list when recipes change. */
    public static final class Book {
        private List<RecipeCollection> collections;
        private final Map<RecipeDisplayId, CraftPlanner.Recipe> byId = new LinkedHashMap<>();

        private void refresh(Minecraft mc, AbstractCraftingMenu menu) {
            var current = mc.player.getRecipeBook().getCollections();
            if (collections == current) return;
            collections = current;
            var context = SlotDisplayContext.fromLevel(mc.level);
            byId.clear();
            var ordered = current.stream().flatMap(group -> group.getRecipes().stream())
                    .sorted(Comparator.comparingInt(entry -> entry.id().index())).toList();
            for (var entry : ordered) {
                var recipe = CraftPlanner.read(entry, context, menu.getGridWidth(), menu.getGridHeight());
                if (recipe != null) byId.put(entry.id(), recipe);
            }
        }
    }

    private record Options(Map<Item, Integer> stock, CraftPlanner planner, ItemStack[] slots, Reservations homes) {}

    private static Options options(Minecraft mc, AbstractCraftingMenu menu, Book book) {
        if (!playing(mc, menu) || !menu.getCarried().isEmpty() || menu.getInputGridSlots().stream().anyMatch(Slot::hasItem)) return null;
        var homes = ClientReservations.store(mc);
        var inventory = mc.player.getInventory();
        ItemStack[] slots = new ItemStack[Inventory.INVENTORY_SIZE];
        for (int i = 0; i < slots.length; i++) slots[i] = inventory.getItem(i).copy();
        var stock = available(slots, homes);
        if (stock.isEmpty()) return null;
        book.refresh(mc, menu);
        return new Options(stock, new CraftPlanner(List.copyOf(book.byId.values()), stock.keySet()), slots, homes);
    }

    public static void findCraftable(Minecraft mc, AbstractCraftingMenu menu, Book book) {
        if (active != null) return;
        var options = options(mc, menu, book);
        if (options == null) return;
        for (var group : book.collections) {
            for (var entry : group.getSelectedRecipes(RecipeCollection.CraftableStatus.NOT_CRAFTABLE)) {
                var steps = options.planner.plan(book.byId.get(entry.id()), options.stock, 256);
                if (steps.size() > 1 && !simulate(steps, copy(options.slots), options.homes, steps.getLast().recipe(), true).isEmpty()) {
                    ((dev.inventorytweaks.mixin.RecipeCollectionAccessor)group).inventorytweaks$craftable().add(entry.id());
                }
            }
        }
    }

    public static boolean prepare(Minecraft mc, AbstractCraftingMenu menu, Book book, RecipeDisplayId selected) {
        var options = options(mc, menu, book);
        if (options == null) return false;
        if (menu.getResultSlot().hasItem()) return false;
        var target = book.byId.get(selected);
        var steps = options.planner.plan(target, options.stock, 16000);
        if (steps.size() < 2) return false;
        var single = planRun(steps, target, options.planner, options.slots, options.homes, false);
        if (single.crafts == 0) mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.space"));
        else {
            var rules = new ReservationRule[options.slots.length];
            for (int i = 0; i < rules.length; i++) rules[i] = options.homes.rule(i);
            var bulk = planRun(steps, target, options.planner, options.slots, options.homes, true);
            preview = new Preview(menu, mc.gui.screen(), book.collections, options.slots, rules, target.output(),
                    single, bulk, materials(single.batches), materials(bulk.batches));
        }
        return true;
    }

    // Separate materials taken from the player's stacks from outputs reused by later steps.
    static List<ItemStack> materials(List<Batch> plan) {
        var used = new LinkedHashMap<Item, Integer>();
        int[] produced = new int[Inventory.INVENTORY_SIZE];
        for (var batch : plan) {
            for (var part : batch.placements) {
                if (produced[part.source] > 0) produced[part.source]--;
                else used.merge(part.item, 1, Integer::sum);
            }
            for (var deposit : batch.deposits) produced[deposit.slot] += deposit.count;
        }
        return used.entrySet().stream().map(e -> new ItemStack(e.getKey(), e.getValue())).toList();
    }

    public static ItemStack ghost(AbstractContainerMenu menu, Slot slot) {
        if (preview == null || preview.menu != menu || slot == null || slot.hasItem()) return ItemStack.EMPTY;
        if (slot == preview.menu.getResultSlot()) return preview.output;
        var grid = preview.menu.getInputGridSlots();
        int cell = grid.indexOf(slot);
        return preview.materials.size() <= grid.size() && cell >= 0 && cell < preview.materials.size()
                ? preview.materials.get(cell) : ItemStack.EMPTY;
    }

    public static List<Component> tooltip(AbstractContainerMenu menu, Slot slot) {
        var icon = ghost(menu, slot);
        if (icon.isEmpty()) return List.of();
        if (slot != preview.menu.getResultSlot()) return List.of(icon.getHoverName(), Component.translatable("inventorytweaks.craft.ingredient"));
        List<Component> lines = new ArrayList<>();
        lines.add(icon.getHoverName());
        boolean bulk = Minecraft.getInstance().hasShiftDown();
        lines.add(bulk ? Component.translatable("inventorytweaks.craft.bulk", preview.bulk.crafts * icon.getCount())
                : Component.translatable("inventorytweaks.craft.preview"));
        for (var material : bulk ? preview.bulkMaterials : preview.materials)
            lines.add(Component.translatable("inventorytweaks.craft.amount", material.getCount(), material.getHoverName()));
        return lines;
    }

    public static boolean takePreview(Minecraft mc, Slot slot, boolean shift) {
        // Repeated clicks on the result while waiting for the server must not take an intermediate.
        if (active != null && mc.gui.screen() == active.screen && slot == active.menu.getResultSlot()) return true;
        var selected = preview;
        if (selected == null || slot != selected.menu.getResultSlot()) return false;
        preview = null;
        if (!selected.valid(mc)) return true;
        var run = shift ? selected.bulk : selected.single;
        if (run.crafts == 0) {
            mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.space"));
            preview = selected;
        } else {
            active = new CraftingChain(selected, run, shift);
            tick(mc);
        }
        return true;
    }

    private static ItemStack[] copy(ItemStack[] slots) {
        return Arrays.stream(slots).map(ItemStack::copy).toArray(ItemStack[]::new);
    }

    private static Map<Item, Integer> available(ItemStack[] slots, Reservations homes) {
        Map<Item, Integer> stock = new HashMap<>();
        for (int i = 0; i < slots.length; i++) {
            var stack = slots[i];
            if (homes.rule(i) == null && !stack.isEmpty() && stack.getComponentsPatch().isEmpty())
                stock.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        return stock;
    }

    // Each trial owns its slots. A shortage or a full destination rolls back the whole last craft.
    static Run planRun(List<CraftPlanner.Step> first, CraftPlanner.Recipe target, CraftPlanner planner,
                       ItemStack[] inventory, Reservations homes, boolean shift) {
        var slots = copy(inventory);
        var batches = new ArrayList<Batch>();
        var order = new LinkedHashMap<CraftPlanner.Step, Integer>();
        int crafts = 0;
        var steps = first;
        while (!steps.isEmpty()) {
            var trial = copy(slots);
            var next = simulate(steps, trial, homes, target, !shift);
            if (next.isEmpty()) break;
            slots = trial;
            batches.addAll(next);
            crafts++;
            if (!shift) break;
            for (var step : steps) order.merge(step, 1, Integer::sum);
            steps = planner.plan(target, available(slots, homes), 16000);
        }
        // Make the shared intermediate recipes together when that order fits the same backpack.
        if (crafts > 1) {
            var grouped = new ArrayList<CraftPlanner.Step>();
            order.forEach((step, count) -> grouped.addAll(Collections.nCopies(count, step)));
            var trial = copy(inventory);
            var faster = simulate(grouped, trial, homes, target, false);
            if (!faster.isEmpty()) return new Run(faster, trial, crafts);
        }
        return new Run(batches, slots, crafts);
    }

    private static List<Batch> simulate(List<CraftPlanner.Step> steps, ItemStack[] slots, Reservations homes,
                                        CraftPlanner.Recipe target, boolean toCursor) {
        List<Batch> plan = new ArrayList<>();
        for (var step : steps) {
            List<Placement> placements = new ArrayList<>();
            for (var use : step.uses()) {
                int donor = source(slots, homes, use.item());
                if (donor < 0) return List.of();
                placements.add(new Placement(donor, use.cell(), use.item()));
                slots[donor].shrink(1);
            }
            var output = step.recipe().output();
            boolean finished = step.recipe() == target;
            List<Deposit> deposits = new ArrayList<>();
            int left = toCursor && finished ? 0 : output.getCount();
            while (left > 0) {
                int dest = destination(slots, homes, output, finished);
                if (dest < 0) return List.of();
                int count = Math.min(left, room(slots[dest], output));
                deposits.add(new Deposit(dest, count));
                slots[dest] = output.copyWithCount(slots[dest].getCount() + count);
                left -= count;
            }
            placements.sort(Comparator.comparingInt(Placement::source));
            plan.add(new Batch(output, placements, deposits));
        }
        return plan;
    }

    private static int source(ItemStack[] slots, Reservations homes, Item item) {
        int best = -1;
        for (int i = 0; i < slots.length; i++) {
            var s = slots[i];
            if (s.is(item) && !s.isEmpty() && s.getComponentsPatch().isEmpty() && homes.rule(i) == null
                    && (best < 0 || s.getCount() < slots[best].getCount())) best = i;
        }
        return best;
    }

    private static int room(ItemStack slot, ItemStack output) {
        if (slot.isEmpty()) return output.getMaxStackSize();
        return ItemStack.isSameItemSameComponents(slot, output) ? output.getMaxStackSize() - slot.getCount() : 0;
    }

    private static int destination(ItemStack[] slots, Reservations homes, ItemStack output, boolean finished) {
        int best = -1, bestRank = Integer.MAX_VALUE;
        for (int i = 0; i < slots.length; i++) {
            int rank = homes.rank(i, output);
            if (rank > ReservationRule.ORDINARY || (!finished && homes.rule(i) != null) || room(slots[i], output) <= 0) continue;
            int score = 4 * rank + (slots[i].isEmpty() ? 2 : 0) + (Inventory.isHotbarSlot(i) ? 1 : 0);
            if (score < bestRank) { best = i; bestRank = score; }
        }
        return best;
    }

    public static void manualInput() {
        preview = null;
        if (active != null && !active.clicking) active = null;
    }

    public static void resultUpdate(int menuId, int slot, ItemStack result) {
        if (active != null && active.phase == Phase.TAKE && active.menu.containerId == menuId
                && active.menu.getResultSlot().index == slot)
            active.confirmedOutput = ItemStack.matches(active.batches.getFirst().output(), result);
    }

    public static ItemStack display(AbstractContainerMenu menu, Slot slot) {
        if (active == null || active.menu != menu || slot == null) return null;
        if (slot == active.menu.getResultSlot() || active.menu.getInputGridSlots().contains(slot)) return ItemStack.EMPTY;
        if (slot.container == Minecraft.getInstance().player.getInventory() && active.workingSlots.get(slot.getContainerSlot()))
            return active.plan.inventory[slot.getContainerSlot()];
        return null;
    }

    public static ItemStack displayCursor(AbstractContainerMenu menu, ItemStack original) {
        return active != null && active.menu == menu ? active.finalCursor : original;
    }

    public static boolean busy(AbstractContainerMenu menu) {
        return active != null && active.menu == menu;
    }

    public static void tick(Minecraft mc) {
        if (preview != null && !preview.valid(mc)) preview = null;
        var job = active;
        if (job == null) return;
        if (mc.gui.screen() != job.screen || !playing(mc, job.menu)) { active = null; return; }
        job.clicking = true;
        try {
            if (++job.waitTicks > 100 || !job.advance(mc)) {
                active = null;
                mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.stopped"));
            }
        } finally { job.clicking = false; }
    }

    private boolean advance(Minecraft mc) {
        var batch = batches.getFirst();
        var inv = mc.player.getInventory();
        var grid = menu.getInputGridSlots();
        if (phase == Phase.PLACE) {
            if (!menu.getCarried().isEmpty() || menu.getResultSlot().hasItem() || grid.stream().anyMatch(Slot::hasItem)) return true;
            repeats = groupSize(batch);
            int[] needed = new int[Inventory.INVENTORY_SIZE];
            var homes = ClientReservations.store(mc);
            for (var move : batch.placements) {
                var source = inv.getItem(move.source);
                needed[move.source] += repeats;
                if (!source.is(move.item) || !source.getComponentsPatch().isEmpty() || homes.rule(move.source) != null
                        || source.getCount() < needed[move.source]) return true;
            }
            int from = -1;
            for (var move : batch.placements) {
                if (from != move.source) {
                    from = move.source;
                    click(mc, menu.findSlot(inv, from).orElseThrow(), 0);
                }
                int cell = grid.get(move.cell).index;
                if (menu.getCarried().getCount() == repeats) click(mc, cell, 0);
                else for (int n = 0; n < repeats; n++) click(mc, cell, 1);
                needed[from] -= repeats;
                if (needed[from] == 0 && !menu.getCarried().isEmpty())
                    click(mc, menu.findSlot(inv, from).orElseThrow(), 0);
            }
            phase = Phase.TAKE;
            confirmedOutput = false;
            waitTicks = 0;
            return menu.getCarried().isEmpty();
        }
        var total = batch.output.copyWithCount(repeats * batch.output.getCount());
        if (phase == Phase.TAKE) {
            if (!confirmedOutput || !ItemStack.matches(menu.getResultSlot().getItem(), batch.output)
                    || !menu.getCarried().isEmpty() || grid.stream().filter(Slot::hasItem).count() != batch.placements.size()) return true;
            for (var move : batch.placements) {
                var input = grid.get(move.cell).getItem();
                if (input.getCount() != repeats || !input.is(move.item)) return true;
            }
            // The server recalculates the same result for every remaining layer of this verified grid.
            // All result clicks go out together. Never manufacture the result in the client menu.
            for (int n = 0; n < repeats; n++) click(mc, menu.getResultSlot().index, 0);
            phase = Phase.STORE;
            waitTicks = 0;
        }
        if (!ItemStack.matches(menu.getCarried(), total) || grid.stream().anyMatch(Slot::hasItem)) return true;
        for (var deposit : batch.deposits) {
            if (room(inv.getItem(deposit.slot), total) < deposit.count * repeats) return false;
        }
        for (var deposit : batch.deposits) {
            int count = deposit.count * repeats;
            int slot = menu.findSlot(inv, deposit.slot).orElseThrow();
            if (Math.min(menu.getCarried().getCount(), room(inv.getItem(deposit.slot), total)) == count) click(mc, slot, 0);
            else for (int n = 0; n < count; n++) click(mc, slot, 1);
        }
        if (!batch.deposits.isEmpty() && !menu.getCarried().isEmpty()) return false;
        for (int n = 0; n < repeats; n++) batches.removeFirst();
        phase = Phase.PLACE;
        waitTicks = 0;
        if (batches.isEmpty()) active = null;
        else return advance(mc);
        return true;
    }

    private int groupSize(Batch first) {
        // Limit a single packet burst while permitting any number of bursts in the same Shift-click.
        int limit = Math.min(16, first.output.getMaxStackSize() / first.output.getCount());
        for (var move : first.placements) limit = Math.min(limit, move.item.getDefaultInstance().getMaxStackSize());
        int count = 0;
        for (var batch : batches) {
            if (count == limit || !first.deposits.equals(batch.deposits) || !first.placements.equals(batch.placements)
                    || !ItemStack.matches(first.output, batch.output)) break;
            count++;
        }
        return count;
    }

    private void click(Minecraft mc, int slot, int button) {
        mc.gameMode.handleContainerInput(menu.containerId, slot, button, ContainerInput.PICKUP, mc.player);
    }
}
