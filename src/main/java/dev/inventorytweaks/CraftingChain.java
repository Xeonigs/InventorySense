package dev.inventorytweaks;

import net.minecraft.client.Minecraft;
import com.google.common.base.Suppliers;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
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
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import dev.inventorytweaks.mixin.RecipeCollectionAccessor;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import java.util.*;

public final class CraftingChain {
    record Placement(int source, int cell, Item item) {}
    record Deposit(int slot, int count) {}
    record Batch(ItemStack output, List<Placement> placements, List<Deposit> deposits) {}

    private record Preview(AbstractCraftingMenu menu, Screen screen, Book book, CraftPlanner.Recipe target,
                           List<RecipeCollection> recipes, ItemStack[] inventory, ReservationRule[] rules, ItemStack cursor,
                           Run single, List<ItemStack> materials, Supplier<Bulk> bulk, boolean repeating) {
        boolean valid(Minecraft mc) {
            if (!playing(mc, menu) || mc.gui.screen() != screen || !ItemStack.matches(cursor, menu.getCarried())
                    || menu.getResultSlot().hasItem() || menu.getInputGridSlots().stream().anyMatch(Slot::hasItem)) return false;
            var homes = ClientReservations.store(mc);
            for (int i = 0; i < inventory.length; i++) {
                if (!ItemStack.matches(inventory[i], mc.player.getInventory().getItem(i)) || rules[i] != homes.rule(i)) return false;
            }
            return true;
        }
    }

    private static Preview preview;
    private static Preview awaitingSync;
    private static long syncDeadline;
    private static AbstractCraftingMenu listedMenu;
    private static final Set<RecipeDisplayId> layeredRecipes = new HashSet<>();
    private final AbstractCraftingMenu menu;
    private final Deque<Batch> batches;
    private final Inventory inventory;
    private final Reservations homes;
    private final PickupBatch.Click clicks;

    record Run(List<Batch> batches, ItemStack[] inventory, int crafts) {}
    private record Bulk(Run run, List<ItemStack> materials) {}

    CraftingChain(AbstractCraftingMenu menu, Run plan, Inventory inventory, Reservations homes, PickupBatch.Click clicks) {
        this.inventory = inventory;
        this.homes = homes;
        this.clicks = clicks;
        this.menu = menu;
        this.batches = new ArrayDeque<>(plan.batches);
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
        private final Deque<Candidate> pending = new ArrayDeque<>();
        private Options pendingOptions;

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
    private record Candidate(RecipeCollection group, CraftPlanner.Recipe recipe) {}

    private static Options options(Minecraft mc, AbstractCraftingMenu menu, Book book, boolean keepEmpty) {
        if (!playing(mc, menu)) return null;
        var homes = ClientReservations.store(mc);
        var inventory = mc.player.getInventory();
        ItemStack[] slots = new ItemStack[Inventory.INVENTORY_SIZE];
        for (int i = 0; i < slots.length; i++) slots[i] = inventory.getItem(i).copy();
        var stock = available(slots, homes);
        if (stock.isEmpty() && !keepEmpty) return null;
        book.refresh(mc, menu);
        return new Options(stock, new CraftPlanner(List.copyOf(book.byId.values()), stock.keySet()), slots, homes);
    }

    public static boolean enabledForSearch(String query) {
        return ClientReservations.SETTINGS.recipeMode().allows(query);
    }

    public static void findCraftable(Minecraft mc, AbstractCraftingMenu menu, Book book, boolean enabled) {
        listedMenu = menu;
        layeredRecipes.clear();
        book.pending.clear();
        book.pendingOptions = null;
        if (!enabled) {
            manualInput();
            return;
        }
        var options = options(mc, menu, book, false);
        if (options == null) return;
        for (var group : book.collections) {
            for (var entry : group.getSelectedRecipes(RecipeCollection.CraftableStatus.NOT_CRAFTABLE)) {
                var recipe = book.byId.get(entry.id());
                var steps = options.planner.plan(recipe, options.stock, 256);
                if (steps.isEmpty() && options.planner.exhaustedBudget())
                    book.pending.addLast(new Candidate(group, recipe));
                else markCraftable(group, steps, options);
            }
        }
        if (!book.pending.isEmpty()) book.pendingOptions = options;
    }

    // Vanilla refreshes the catalog before this tick hook when inventory contents change.
    // Finish expensive candidates across frames using the same search as selecting a recipe.
    public static boolean finishListing(Minecraft mc, AbstractCraftingMenu menu, Book book) {
        var options = book.pendingOptions;
        if (options == null || listedMenu != menu || !playing(mc, menu)) return false;
        boolean changed = false;
        long start = System.nanoTime();
        do {
            var next = book.pending.removeFirst();
            var steps = options.planner.plan(next.recipe, options.stock);
            changed |= markCraftable(next.group, steps, options);
        } while (!book.pending.isEmpty() && System.nanoTime() - start < 2_000_000);
        if (book.pending.isEmpty()) book.pendingOptions = null;
        return changed;
    }

    private static boolean markCraftable(RecipeCollection group, List<CraftPlanner.Step> steps, Options options) {
        if (steps.size() < 2) return false;
        var target = steps.getLast().recipe();
        if (simulate(steps, copy(options.slots), options.homes, target, true).isEmpty()) return false;
        layeredRecipes.add(target.id());
        return ((RecipeCollectionAccessor)group).inventorytweaks$craftable().add(target.id());
    }

    private enum Section { DIRECT, MULTI_STEP, UNAVAILABLE }

    // Apply the order after vanilla category and text filtering, before pagination.
    public static List<RecipeCollection> orderedGroups(List<RecipeCollection> groups, boolean filtering) {
        if (layeredRecipes.isEmpty()) return groups;
        var sections = new EnumMap<Section, List<RecipeCollection>>(Section.class);
        for (var section : Section.values()) sections.put(section, new ArrayList<>());
        var status = filtering ? RecipeCollection.CraftableStatus.CRAFTABLE : RecipeCollection.CraftableStatus.ANY;
        for (var group : groups) {
            var variants = new EnumMap<Section, List<RecipeDisplayEntry>>(Section.class);
            for (var entry : group.getSelectedRecipes(status)) {
                var section = Section.UNAVAILABLE;
                if (layeredRecipes.contains(entry.id())) section = Section.MULTI_STEP;
                else if (group.isCraftable(entry.id())) section = Section.DIRECT;
                variants.computeIfAbsent(section, key -> new ArrayList<>()).add(entry);
            }
            variants.forEach((section, entries) -> sections.get(section).add(
                    variants.size() == 1 ? group : displayGroup(entries, section)));
        }
        return sections.values().stream().flatMap(List::stream).toList();
    }

    // A vanilla tile can cycle through both direct and multi-step variants.
    // Give each section its own tile without changing the player's recipe catalog.
    private static RecipeCollection displayGroup(List<RecipeDisplayEntry> entries, Section section) {
        var group = new RecipeCollection(entries);
        var flags = (RecipeCollectionAccessor)group;
        for (var entry : entries) {
            flags.inventorytweaks$selected().add(entry.id());
            if (section != Section.UNAVAILABLE) flags.inventorytweaks$craftable().add(entry.id());
        }
        return group;
    }

    public static void tint(GuiGraphicsExtractor graphics, AbstractWidget button, RecipeDisplayId id) {
        if (layered(id)) {
            graphics.fill(button.getX() + 2, button.getY() + 2, button.getX() + button.getWidth() - 2,
                    button.getY() + button.getHeight() - 2, 0x955493BF);
        }
    }

    public static boolean layered(RecipeDisplayId id) {
        var player = Minecraft.getInstance().player;
        return player != null && player.containerMenu == listedMenu && layeredRecipes.contains(id);
    }

    public static boolean prepare(Minecraft mc, AbstractCraftingMenu menu, Book book, RecipeDisplayId selected) {
        var options = options(mc, menu, book, false);
        if (options == null) return false;
        if (!menu.getCarried().isEmpty() || menu.getResultSlot().hasItem() || menu.getInputGridSlots().stream().anyMatch(Slot::hasItem)) {
            if (!layered(selected)) return false;
            mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.clear_grid"));
            return true;
        }
        var target = book.byId.get(selected);
        var steps = options.planner.plan(target, options.stock);
        if (steps.size() < 2) return false;
        preview = planPreview(mc, menu, book, target, options, steps, false);
        if (preview == null) mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.space"));
        return true;
    }

    private static Preview planPreview(Minecraft mc, AbstractCraftingMenu menu, Book book, CraftPlanner.Recipe target,
                                       Options options, List<CraftPlanner.Step> steps, boolean repeating) {
        var single = planRun(steps, target, options.planner, options.slots, options.homes, false);
        // A selected repeat recipe can have zero available batches. Keep its snapshot so
        // it needs another search only when the player's supplies or reservations change.
        if (single.crafts == 0 && !repeating) return null;
        var rules = new ReservationRule[options.slots.length];
        for (int i = 0; i < rules.length; i++) rules[i] = options.homes.rule(i);
        return new Preview(menu, mc.gui.screen(), book, target, book.collections, options.slots, rules, menu.getCarried().copy(),
                single, materials(single.batches), Suppliers.memoize(() -> {
                    var run = planRun(steps, target, options.planner, options.slots, options.homes, true);
                    return new Bulk(run, materials(run.batches));
                }), repeating);
    }

    private static void prepareNext(Minecraft mc, Preview previous, boolean repeating) {
        preview = null;
        var menu = previous.menu;
        if (!playing(mc, menu) || mc.gui.screen() != previous.screen) return;
        if (menu.getResultSlot().hasItem() || menu.getInputGridSlots().stream().anyMatch(Slot::hasItem)
                || (!menu.getCarried().isEmpty() && !ItemStack.isSameItemSameComponents(menu.getCarried(), previous.target.output()))) {
            if (repeating) awaitingSync = previous;
            return;
        }
        var options = options(mc, menu, previous.book, repeating);
        if (options == null) return;
        var target = previous.book.byId.get(previous.target.id());
        if (target == null || !ItemStack.matches(target.output(), previous.target.output())) return;
        var steps = options.planner.plan(target, options.stock);
        // Leftover intermediates can make the next batch a direct craft.
        preview = planPreview(mc, menu, previous.book, target, options, steps, repeating);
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
        if (preview == null || preview.single.crafts == 0 || preview.menu != menu || slot == null || slot.hasItem()) return ItemStack.EMPTY;
        if (slot == preview.menu.getResultSlot()) return preview.target.output();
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
        var bulk = Minecraft.getInstance().hasShiftDown() ? preview.bulk.get() : null;
        lines.add(bulk != null ? Component.translatable("inventorytweaks.craft.bulk", bulk.run.crafts * icon.getCount())
                : Component.translatable("inventorytweaks.craft.preview"));
        for (var material : bulk != null ? bulk.materials : preview.materials)
            lines.add(Component.translatable("inventorytweaks.craft.amount", material.getCount(), material.getHoverName()));
        return lines;
    }

    public static boolean takePreview(Minecraft mc, Slot slot, boolean shift) {
        var visibleOrPending = preview != null ? preview : awaitingSync;
        if (visibleOrPending == null || slot != visibleOrPending.menu.getResultSlot()) return false;
        tick(mc);
        var selected = preview;
        if (selected == null) return true;
        if (selected.single.crafts == 0) return false;
        preview = null;
        var run = shift ? selected.bulk.get().run : selected.single;
        if (run.crafts == 0) {
            mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.space"));
            preview = selected;
        } else {
            var job = new CraftingChain(selected.menu, run, mc.player.getInventory(), ClientReservations.store(mc),
                    (id, button, action) -> mc.gameMode.handleContainerInput(selected.menu.containerId, id, button, action, mc.player));
            switch (job.craftWithCursor(shift)) {
                case DONE -> { if (!shift) prepareNext(mc, selected, true); }
                case SET_DOWN -> {
                    mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.set_down"));
                    preview = selected;
                }
                case STOPPED -> mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.stopped"));
            }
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
            steps = planner.plan(target, available(slots, homes));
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
        awaitingSync = null;
    }

    public static void beforeContainerClick(AbstractContainerMenu menu, int slot, ContainerInput input) {
        var selected = preview != null ? preview : awaitingSync;
        if (selected != null && selected.repeating && selected.menu == menu) {
            // Vanilla can deposit the cursor stack either with PICKUP or a drag sequence.
            if (input == ContainerInput.QUICK_CRAFT && slot == -999) return;
            if ((input == ContainerInput.PICKUP || input == ContainerInput.QUICK_CRAFT)
                    && slot >= 0 && slot < menu.slots.size()
                    && Routing.playerSlot(menu.getSlot(slot), Minecraft.getInstance().player.getInventory())) return;
        }
        manualInput();
    }

    public static void afterContainerClick(Minecraft mc) {
        if (preview != null || awaitingSync != null) tick(mc);
    }

    public static void closed(AbstractContainerMenu menu) {
        manualInput();
        if (menu == listedMenu) {
            listedMenu = null;
            layeredRecipes.clear();
        }
    }

    public static void tick(Minecraft mc) {
        var selected = preview != null ? preview : awaitingSync;
        if (selected != null && selected.repeating) {
            awaitingSync = null;
            if (selected.valid(mc) && selected.recipes == mc.player.getRecipeBook().getCollections()) preview = selected;
            else prepareNext(mc, selected, true);
            return;
        }
        if (awaitingSync != null) {
            if (System.nanoTime() - syncDeadline >= 0 || !playing(mc, awaitingSync.menu)
                    || mc.gui.screen() != awaitingSync.screen) awaitingSync = null;
            else if (awaitingSync.valid(mc)) {
                preview = awaitingSync;
                awaitingSync = null;
            }
        }
        if (preview == null) return;
        if (!preview.valid(mc)) {
            // Slot packets for intermediate clicks can straddle client ticks. Hide the result
            // until the server returns the exact inventory and cursor expected for this batch.
            awaitingSync = preview;
            syncDeadline = System.nanoTime() + 2_000_000_000L;
            preview = null;
        }
        else if (preview.recipes != mc.player.getRecipeBook().getCollections()) prepareNext(mc, preview, false);
    }

    boolean execute() {
        while (!batches.isEmpty()) {
            var batch = batches.getFirst();
            int repeats = groupSize(batch);
            if (!executeGroup(batch, repeats)) return false;
            for (int n = 0; n < repeats; n++) batches.removeFirst();
        }
        return true;
    }

    private int cursorParking() {
        var used = new BitSet(Inventory.INVENTORY_SIZE);
        for (var batch : batches) {
            for (var move : batch.placements) used.set(move.source);
            for (var deposit : batch.deposits) used.set(deposit.slot);
        }
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++)
            if (!used.get(i) && inventory.getItem(i).isEmpty() && homes.rule(i) == null) return i;
        return -1;
    }

    enum Result { DONE, SET_DOWN, STOPPED }

    Result craftWithCursor(boolean shift) {
        var cursor = menu.getCarried().copy();
        if (cursor.isEmpty()) return execute() ? Result.DONE : Result.STOPPED;
        var batchOutput = batches.getLast().output;
        if (!shift && room(cursor, batchOutput) < batchOutput.getCount()) return Result.SET_DOWN;
        int parking = cursorParking();
        if (parking < 0) return Result.SET_DOWN;
        int slot = menu.findSlot(inventory, parking).orElseThrow();
        clicks.pickup(slot, 0);
        if (!menu.getCarried().isEmpty() || !ItemStack.matches(inventory.getItem(parking), cursor)) return Result.STOPPED;
        boolean crafted = execute();
        if (!ItemStack.matches(inventory.getItem(parking), cursor)) return Result.STOPPED;
        var output = menu.getCarried();
        int expectedCount = cursor.getCount() + output.getCount();
        if (!output.isEmpty()) {
            if (!crafted || shift || room(cursor, output) < output.getCount()) return Result.STOPPED;
            clicks.pickup(slot, 0);
            if (!menu.getCarried().isEmpty()) return Result.STOPPED;
        }
        clicks.pickup(slot, 0);
        return crafted && inventory.getItem(parking).isEmpty()
                && ItemStack.matches(menu.getCarried(), cursor.copyWithCount(expectedCount)) ? Result.DONE : Result.STOPPED;
    }

    private boolean executeGroup(Batch batch, int repeats) {
        var grid = menu.getInputGridSlots();
        if (!menu.getCarried().isEmpty() || menu.getResultSlot().hasItem() || grid.stream().anyMatch(Slot::hasItem)) return false;
        int[] needed = new int[Inventory.INVENTORY_SIZE];
        for (var move : batch.placements) {
            var source = inventory.getItem(move.source);
            needed[move.source] += repeats;
            if (!source.is(move.item) || !source.getComponentsPatch().isEmpty() || homes.rule(move.source) != null
                    || source.getCount() < needed[move.source]) return false;
        }
        int from = -1;
        for (var move : batch.placements) {
            if (from != move.source) {
                from = move.source;
                clicks.pickup(menu.findSlot(inventory, from).orElseThrow(), 0);
            }
            int cell = grid.get(move.cell).index;
            if (menu.getCarried().getCount() == repeats) clicks.pickup(cell, 0);
            else for (int n = 0; n < repeats; n++) clicks.pickup(cell, 1);
            needed[from] -= repeats;
            if (needed[from] == 0 && !menu.getCarried().isEmpty())
                clicks.pickup(menu.findSlot(inventory, from).orElseThrow(), 0);
        }
        if (!menu.getCarried().isEmpty() || grid.stream().filter(Slot::hasItem).count() != batch.placements.size()) return false;
        for (var move : batch.placements) {
            var input = grid.get(move.cell).getItem();
            if (input.getCount() != repeats || !input.is(move.item)) return false;
        }

        // Vanilla predicts input and cursor changes, but only the server fills the result slot.
        // Supply the unlocked recipe's local preview before each normal result click. The server
        // computes and grants its own result and vanilla applies all of its inventory corrections.
        for (int n = 0; n < repeats; n++) {
            menu.getResultSlot().set(batch.output.copy());
            clicks.pickup(menu.getResultSlot().index, 0);
            var held = menu.getCarried();
            if (!ItemStack.isSameItemSameComponents(held, batch.output) || held.getCount() != (n + 1) * batch.output.getCount())
                return false;
        }
        if (grid.stream().anyMatch(Slot::hasItem)) return false;
        var total = menu.getCarried().copy();
        for (var deposit : batch.deposits) {
            if (room(inventory.getItem(deposit.slot), total) < deposit.count * repeats) return false;
        }
        for (var deposit : batch.deposits) {
            int count = deposit.count * repeats;
            int slot = menu.findSlot(inventory, deposit.slot).orElseThrow();
            if (Math.min(menu.getCarried().getCount(), room(inventory.getItem(deposit.slot), total)) == count) clicks.pickup(slot, 0);
            else for (int n = 0; n < count; n++) clicks.pickup(slot, 1);
        }
        if (!batch.deposits.isEmpty() && !menu.getCarried().isEmpty()) return false;
        return true;
    }

    private int groupSize(Batch first) {
        // Each group collects one cursor stack from stackable layers of the same recipe.
        int limit = first.output.getMaxStackSize() / first.output.getCount();
        for (var move : first.placements) limit = Math.min(limit, move.item.getDefaultInstance().getMaxStackSize());
        int count = 0;
        for (var batch : batches) {
            if (count == limit || !first.deposits.equals(batch.deposits) || !first.placements.equals(batch.placements)
                    || !ItemStack.matches(first.output, batch.output)) break;
            count++;
        }
        return count;
    }
}
