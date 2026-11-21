package dev.inventorytweaks;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ArmorSlot;
import net.minecraft.world.item.*;
import java.util.*;

import static dev.inventorytweaks.ReservationRule.*;

/** Edits a local draft. Item buttons select signatures and never click an inventory slot. */
public final class ReservationEditor extends Screen {
    private enum Source { SAMPLES, TYPES, SELECTED }
    private final AbstractContainerScreen<?> parent;
    private final Slot slot;
    private final Reservations store;
    private final Runnable feedback;
    private final ItemStack exact;
    private final List<Entry> selected = new ArrayList<>();
    private final List<Button> cells = new ArrayList<>();
    private List<Entry> choices = List.of();
    private Mode mode;
    private Source source = Source.SAMPLES;
    private Item material = Items.NETHERITE_SWORD;
    private boolean openingBindDown;
    private int left, top, page, pages;
    private String query = "", error = "";
    private Button save, previous, next;
    private static final int PER_PAGE = 24;

    public ReservationEditor(AbstractContainerScreen<?> parent, Slot slot, Reservations store, boolean own, boolean openingBindDown, Runnable feedback) {
        super(Component.literal("Slot reservation · " + slotName(slot, own)));
        this.parent = parent;
        this.slot = slot;
        this.store = store;
        this.feedback = feedback;
        this.openingBindDown = openingBindDown;
        ReservationRule old = store.rule(slot.getContainerSlot());
        exact = old != null && old.mode() == Mode.EXACT ? old.icon().copy() : slot.getItem().copy();
        mode = old != null ? old.mode() : !exact.isEmpty() ? Mode.EXACT : slot instanceof ArmorSlot ? Mode.LIST : Mode.SWORDS;
        if (old != null && old.mode() == Mode.LIST) selected.addAll(old.entries());
        if (old != null && old.mode() == Mode.MATERIAL) material = old.icon().getItem();
        else if (MATERIALS.contains(exact.getItem())) material = exact.getItem();
    }

    private static String slotName(Slot slot, boolean own) {
        int i = slot.getContainerSlot();
        if (!own) return "Ender chest " + (i + 1);
        if (i < 9) return "Hotbar " + (i + 1);
        if (i < Inventory.INVENTORY_SIZE) return "Inventory " + (i - 8);
        return switch (i) { case 36 -> "Boots"; case 37 -> "Leggings"; case 38 -> "Chest"; default -> "Head"; };
    }

    private Button button(int x, int y, int w, String label, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(left + x, top + y, w, 20).build());
    }

    @Override protected void init() {
        cells.clear();
        left = (width - 292) / 2;
        top = (height - 214) / 2;
        int x = 0;
        for (Mode option : Mode.values()) {
            String label = switch (option) {
                case EXACT -> "Exact item"; case SWORDS -> "Any sword";
                case MATERIAL -> "Material"; case LIST -> "Custom list";
            };
            Button tab = button(x, 24, 72, label, () -> { mode = option; page = 0; error = ""; rebuildWidgets(); });
            tab.active = option != mode && (option != Mode.EXACT || !exact.isEmpty());
            if (slot instanceof ArmorSlot && (option == Mode.SWORDS || option == Mode.MATERIAL)) tab.active = false;
            x += 73;
        }
        if (mode == Mode.LIST) {
            x = 0;
            for (Source option : Source.values()) {
                String label = switch (option) { case SAMPLES -> "Exact copies"; case TYPES -> "Item types"; case SELECTED -> "Selected"; };
                Button tab = button(x, 49, 96, label, () -> { source = option; query = ""; page = 0; rebuildWidgets(); });
                tab.active = source != option;
                tab.setTooltip(Tooltip.create(Component.literal(switch (option) {
                    case SAMPLES -> "Choose visible items by type, custom name and enchantments.";
                    case TYPES -> "Choose item types from the catalog. All names and enchantments match.";
                    case SELECTED -> "Review the list. Click an entry to remove it.";
                })));
                x += 98;
            }
            var search = addRenderableWidget(new EditBox(font, left + 1, top + 74, 290, 18, Component.literal("Search items")));
            search.setHint(Component.literal("Search items"));
            search.setValue(query);
            search.setResponder(value -> { query = value; page = 0; refreshGrid(); });
        }
        previous = button(0, 161, 30, "<", () -> { page--; refreshGrid(); });
        next = button(262, 161, 30, ">", () -> { page++; refreshGrid(); });
        previous.visible = next.visible = mode == Mode.LIST;
        button(0, 194, 140, "Cancel", this::onClose);
        save = button(152, 194, 140, "Save", this::save);
        choices = options();
        refreshGrid();
    }

    private List<Entry> options() {
        if (mode == Mode.EXACT) return List.of(new Entry(exact, false));
        if (mode == Mode.SWORDS) return swords().entries();
        if (mode == Mode.MATERIAL) return MATERIALS.stream().map(i -> new Entry(new ItemStack(i), true)).toList();
        if (source == Source.SELECTED) return List.copyOf(selected);
        var options = new ArrayList<Entry>();
        if (source == Source.TYPES) {
            for (Item item : BuiltInRegistries.ITEM) {
                if (item == Items.AIR || !item.isEnabled(minecraft.level.enabledFeatures())) continue;
                var stack = new ItemStack(item);
                if (slot.mayPlace(stack)) options.add(new Entry(stack, true));
            }
        } else {
            for (Slot visible : parent.getMenu().slots) {
                if (!visible.hasItem() || !slot.mayPlace(visible.getItem())) continue;
                Entry entry = new Entry(visible.getItem(), false);
                if (options.stream().noneMatch(entry::same)) options.add(entry);
            }
        }
        return options;
    }

    private void refreshGrid() {
        for (Button b : cells) removeWidget(b);
        cells.clear();
        String filter = query.strip().toLowerCase(Locale.ROOT);
        var filtered = mode != Mode.LIST || filter.isEmpty() ? choices : choices.stream().filter(e ->
                e.sample().getHoverName().getString().toLowerCase(Locale.ROOT).contains(filter)
                || BuiltInRegistries.ITEM.getKey(e.sample().getItem()).toString().contains(filter)).toList();
        pages = Math.max(1, (filtered.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.clamp(page, 0, pages - 1);
        for (int i = page * PER_PAGE; i < Math.min(filtered.size(), (page + 1) * PER_PAGE); i++) {
            if (mode == Mode.EXACT || mode == Mode.SWORDS) break;
            Entry entry = filtered.get(i);
            int cell = i % PER_PAGE;
            boolean marked = mode == Mode.MATERIAL ? entry.sample().is(material) :
                    mode == Mode.LIST && selected.stream().anyMatch(entry::same);
            cells.add(addRenderableWidget(new ItemButton(left + cell % 12 * 24 + 2, top + 103 + cell / 12 * 26,
                    entry, marked, () -> choose(entry))));
        }
        previous.active = page > 0;
        next.active = page + 1 < pages;
        save.active = mode != Mode.LIST || !selected.isEmpty();
    }

    private void choose(Entry entry) {
        if (mode == Mode.MATERIAL) material = entry.sample().getItem();
        else if (mode == Mode.LIST) {
            if (!selected.removeIf(entry::same)) selected.add(entry);
            if (source == Source.SELECTED) choices = options();
        } else return;
        refreshGrid();
    }

    private boolean valid() {
        return minecraft.player != null && minecraft.player.isAlive() && minecraft.player.containerMenu == parent.getMenu();
    }

    private void save() {
        if (!valid()) { onClose(); return; }
        ReservationRule rule = switch (mode) {
            case EXACT -> exact(exact); case SWORDS -> swords(); case MATERIAL -> material(material); case LIST -> list(selected);
        };
        if (!store.set(slot.getContainerSlot(), rule)) { error = "Could not save reservation"; return; }
        onClose();
        feedback.run();
    }

    @Override public void onClose() { minecraft.gui.setScreen(valid() ? parent : null); }
    @Override public void tick() { if (!valid()) onClose(); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean keyPressed(KeyEvent event) {
        return (openingBindDown && ClientReservations.TOGGLE.matches(event)) || super.keyPressed(event);
    }

    @Override public boolean keyReleased(KeyEvent event) {
        if (openingBindDown && ClientReservations.TOGGLE.matches(event)) { openingBindDown = false; return true; }
        return super.keyReleased(event);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (openingBindDown && ClientReservations.TOGGLE.matchesMouse(event)) { openingBindDown = false; return true; }
        return super.mouseReleased(event);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(left - 8, top - 6, left + 300, top + 220, 0xF2212226);
        g.centeredText(font, title, width / 2, top + 5, 0xFFFFFFFF);
        if (mode != Mode.LIST) {
            String description = switch (mode) {
                case EXACT -> "Matches the item, custom name and enchantments.";
                case SWORDS -> "Accepts any sword, including named swords.";
                default -> "Choose a sword material. Any enchantments match.";
            };
            g.text(font, description, left + 2, top + 70, 0xFFDDDDDD);
        }
        if (mode == Mode.EXACT || mode == Mode.SWORDS) {
            ItemStack sample = choices.getFirst().sample();
            g.item(sample, left + 2, top + 103);
            g.text(font, mode == Mode.EXACT ? sample.getHoverName() : Component.literal("Any sword"), left + 24, top + 107, 0xFFFFFFFF);
        }
        String status = mode == Mode.LIST ? selected.size() + " selected   ·   Page " + (page + 1) + " / " + pages
                : mode == Mode.MATERIAL ? new ItemStack(material).getHoverName().getString() : "";
        g.centeredText(font, error.isEmpty() ? status : error, width / 2, top + 167, 0xFFE5D39F);
        super.extractRenderState(g, mx, my, delta);
        for (var button : cells) if (button.isHoveredOrFocused()) {
            var e = ((ItemButton)button).entry;
            if (mode == Mode.LIST && e.typeOnly())
                g.setTooltipForNextFrame(Component.literal(e.sample().getHoverName().getString() + " · Any variant"), mx, my);
            else g.setTooltipForNextFrame(font, e.sample(), mx, my);
            if (button.isHovered()) break;
        }
    }

    private static final class ItemButton extends Button {
        final Entry entry;
        final boolean marked;
        ItemButton(int x, int y, Entry entry, boolean marked, Runnable action) {
            super(x, y, 23, 23, entry.sample().getHoverName(), b -> action.run(), DEFAULT_NARRATION);
            this.entry = entry;
            this.marked = marked;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
            extractDefaultSprite(g);
            g.item(entry.sample(), getX() + 3, getY() + 3);
            if (marked) g.fill(getX() + 2, getY() + 19, getX() + 21, getY() + 21, 0xFFFFD374);
        }
    }
}
