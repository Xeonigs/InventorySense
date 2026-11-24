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
    record Batch(ItemStack output, List<Placement> placements, int destination) {}

    private record Preview(AbstractCraftingMenu menu, Screen screen, List<RecipeCollection> recipes,
                           ItemStack[] inventory, ReservationRule[] rules, List<Batch> plan, List<ItemStack> materials) {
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
    private final Deque<Batch> batches;
    private final boolean toCursor;
    private int waitTicks;
    private boolean gridPlaced, confirmedOutput;

    private CraftingChain(Preview selected, boolean toCursor) {
        this.menu = selected.menu;
        this.screen = selected.screen;
        this.batches = new ArrayDeque<>(selected.plan);
        this.toCursor = toCursor;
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
        Map<Item, Integer> stock = new HashMap<>();
        for (int i = 0; i < slots.length; i++) {
            var stack = inventory.getItem(i);
            slots[i] = stack.copy();
            if (homes.rule(i) == null && !stack.isEmpty() && stack.getComponentsPatch().isEmpty())
                stock.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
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
                if (steps.size() > 1 && !batches(steps, options).isEmpty()) {
                    ((dev.inventorytweaks.mixin.RecipeCollectionAccessor)group).inventorytweaks$craftable().add(entry.id());
                }
            }
        }
    }

    public static boolean prepare(Minecraft mc, AbstractCraftingMenu menu, Book book, RecipeDisplayId selected) {
        var options = options(mc, menu, book);
        if (options == null) return false;
        if (menu.getResultSlot().hasItem()) return false;
        var steps = options.planner.plan(book.byId.get(selected), options.stock, 16000);
        if (steps.size() < 2) return false;
        var plan = batches(steps, options);
        if (plan.isEmpty()) mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.space"));
        else {
            var rules = new ReservationRule[options.slots.length];
            for (int i = 0; i < rules.length; i++) rules[i] = options.homes.rule(i);
            preview = new Preview(menu, mc.gui.screen(), book.collections, options.slots, rules, plan, materials(plan));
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
            if (batch.destination >= 0) produced[batch.destination] += batch.output.getCount();
        }
        return used.entrySet().stream().map(e -> new ItemStack(e.getKey(), e.getValue())).toList();
    }

    public static ItemStack ghost(AbstractContainerMenu menu, Slot slot) {
        if (preview == null || preview.menu != menu || slot == null || slot.hasItem()) return ItemStack.EMPTY;
        if (slot == preview.menu.getResultSlot()) return preview.plan.getLast().output;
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
        lines.add(Component.translatable("inventorytweaks.craft.preview"));
        for (var material : preview.materials)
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
        if (shift && selected.plan.getLast().destination < 0) {
            mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.space"));
            preview = selected;
        } else active = new CraftingChain(selected, !shift);
        return true;
    }

    private static List<Batch> batches(List<CraftPlanner.Step> steps, Options options) {
        var slots = Arrays.stream(options.slots).map(ItemStack::copy).toArray(ItemStack[]::new);
        var homes = options.homes;
        List<Batch> plan = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            var step = steps.get(i);
            List<Placement> placements = new ArrayList<>();
            for (var use : step.uses()) {
                int donor = source(slots, homes, use.item());
                if (donor < 0) return List.of();
                placements.add(new Placement(donor, use.cell(), use.item()));
                slots[donor].shrink(1);
            }
            var output = step.recipe().output();
            int dest = destination(slots, homes, output, i == steps.size() - 1);
            if (dest < 0 && i < steps.size() - 1) return List.of();
            if (dest >= 0) slots[dest] = output.copyWithCount(slots[dest].getCount() + output.getCount());
            placements.sort(Comparator.comparingInt(Placement::source));
            plan.add(new Batch(output, placements, dest));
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

    private static boolean fits(ItemStack slot, ItemStack output) {
        return slot.isEmpty() || (ItemStack.isSameItemSameComponents(slot, output)
                && slot.getCount() + output.getCount() <= output.getMaxStackSize());
    }

    private static int destination(ItemStack[] slots, Reservations homes, ItemStack output, boolean finished) {
        int best = -1, bestRank = Integer.MAX_VALUE;
        for (int i = 0; i < slots.length; i++) {
            int rank = homes.rank(i, output);
            if (rank > ReservationRule.ORDINARY || (!finished && homes.rule(i) != null) || !fits(slots[i], output)) continue;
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
        if (active != null && active.gridPlaced && active.menu.containerId == menuId && active.menu.getResultSlot().index == slot)
            active.confirmedOutput = ItemStack.matches(active.batches.getFirst().output(), result);
    }

    public static void tick(Minecraft mc) {
        if (preview != null && !preview.valid(mc)) preview = null;
        var job = active;
        if (job == null) return;
        if (mc.gui.screen() != job.screen || !playing(mc, job.menu)) { active = null; return; }
        job.clicking = true;
        try {
            if (!job.advance(mc)) {
                active = null;
                mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.stopped"));
            }
        } finally { job.clicking = false; }
    }

    private boolean advance(Minecraft mc) {
        var batch = batches.getFirst();
        var inv = mc.player.getInventory();
        var grid = menu.getInputGridSlots();
        if (++waitTicks > 100) return false;
        // A correction for an earlier click can briefly show a partial grid or items on the cursor.
        if (!menu.getCarried().isEmpty()) return true;
        if (!gridPlaced) {
            if (grid.stream().anyMatch(Slot::hasItem) || menu.getResultSlot().hasItem()) return true;
            var homes = ClientReservations.store(mc);
            int[] needed = new int[Inventory.INVENTORY_SIZE];
            for (var move : batch.placements()) {
                var source = inv.getItem(move.source());
                if (!source.is(move.item()) || !source.getComponentsPatch().isEmpty() || homes.rule(move.source()) != null
                        || source.getCount() < ++needed[move.source()]) return true;
            }
            // Pick up each donor once, distribute one item per cell, then return any surplus.
            int from = -1;
            for (var move : batch.placements()) {
                if (from != move.source()) {
                    from = move.source();
                    click(mc, menu.findSlot(inv, from).orElseThrow(), 0);
                }
                click(mc, grid.get(move.cell()).index, 1);
                if (--needed[from] == 0 && !menu.getCarried().isEmpty())
                    click(mc, menu.findSlot(inv, from).orElseThrow(), 0);
            }
            if (!menu.getCarried().isEmpty()) return false;
            gridPlaced = true;
            confirmedOutput = false;
            waitTicks = 0;
            return true;
        }
        // The server computes the result. Never take a stale or different result after placing inputs.
        if (!confirmedOutput || !ItemStack.matches(menu.getResultSlot().getItem(), batch.output())) return true;
        for (var move : batch.placements()) {
            var input = grid.get(move.cell()).getItem();
            if (input.getCount() != 1 || !input.is(move.item())) return true;
        }
        boolean leaveOnCursor = toCursor && batches.size() == 1;
        if (grid.stream().filter(Slot::hasItem).count() != batch.placements().size()
                || (!leaveOnCursor && !fits(inv.getItem(batch.destination()), batch.output()))) return true;
        click(mc, menu.getResultSlot().index, 0);
        if (!ItemStack.matches(menu.getCarried(), batch.output())) return false;
        if (!leaveOnCursor) {
            click(mc, menu.findSlot(inv, batch.destination()).orElseThrow(), 0);
            if (!menu.getCarried().isEmpty()) return false;
        }
        batches.removeFirst();
        gridPlaced = false;
        waitTicks = 0;
        if (batches.isEmpty()) active = null;
        return true;
    }

    private void click(Minecraft mc, int slot, int button) {
        mc.gameMode.handleContainerInput(menu.containerId, slot, button, ContainerInput.PICKUP, mc.player);
    }
}
