package dev.inventorytweaks;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;


import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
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
    private record Choice(Entry entry, ItemFamily family) {
        Component label() { return family == null ? entry.sample().getHoverName() : Component.literal(family.label()); }
    }
    private final List<Item> catalog;
    private final Map<ItemFamily, List<Item>> families = new LinkedHashMap<>();
    private List<Choice> choices = List.of();
    private Mode mode;
    private Source source = Source.SAMPLES;
    private Item itemType;
    private ItemFamily family;
    private boolean familyOnly;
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
        var flags = net.minecraft.client.Minecraft.getInstance().level.enabledFeatures();
        var stacks = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && i.isEnabled(flags))
                .map(Item::getDefaultInstance).filter(slot::mayPlace).toList();
        catalog = stacks.stream().map(ItemStack::getItem).toList();
        for (var group : ItemFamily.ALL) {
            var variants = stacks.stream().filter(group.accepts()).map(ItemStack::getItem).toList();
            if (!variants.isEmpty()) families.put(group, variants);
        }
        ItemStack seed = old == null ? exact : old.icon();
        family = old != null && old.mode() == Mode.FAMILY ? old.family() : families.keySet().stream()
                .filter(f -> f.accepts().test(seed)).findFirst().orElse(null);
        familyOnly = family != null || seed.isEmpty();
        if (family == null) family = families.keySet().stream().findFirst().orElse(null);
        itemType = !seed.isEmpty() && catalog.contains(seed.getItem()) ? seed.getItem() : firstVariant();
        mode = old != null ? old.mode() : !exact.isEmpty() ? Mode.EXACT : family != null ? Mode.FAMILY : Mode.LIST;
        if (old != null && old.mode() == Mode.LIST) selected.addAll(old.entries());
    }

    private Item firstVariant() {
        var variants = families.getOrDefault(family, List.of());
        if (variants.isEmpty()) return catalog.isEmpty() ? Items.AIR : catalog.getFirst();
        return variants.contains(family.icon()) ? family.icon() : variants.getFirst();
    }

    private static String slotName(Slot slot, boolean own) {
        int i = slot.getContainerSlot();
        if (!own) return "Ender chest " + (i + 1);
        if (i < 9) return "Hotbar " + (i + 1);
        if (i < Inventory.INVENTORY_SIZE) return "Inventory " + (i - 8);
        if (i == Inventory.SLOT_OFFHAND) return "Offhand";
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
                case EXACT -> "Exact item"; case FAMILY -> "Family";
                case TYPE -> "Item type"; case LIST -> "Custom list";
            };
            Button tab = button(x, 24, 72, label, () -> { mode = option; query = ""; page = 0; error = ""; rebuildWidgets(); });
            tab.active = option != mode && (option != Mode.EXACT || !exact.isEmpty());
            if (option == Mode.FAMILY && families.isEmpty() || option == Mode.TYPE && catalog.isEmpty()) tab.active = false;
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
        } else if (mode == Mode.TYPE) {
            button(0, 49, 144, "Family variants", () -> changeFilter(true)).active = !familyOnly && families.containsKey(family);
            button(148, 49, 144, "All items", () -> changeFilter(false)).active = familyOnly;
        }
        if (mode != Mode.EXACT) {
            String hint = mode == Mode.FAMILY ? "Search families" : "Search items";
            var search = addRenderableWidget(new EditBox(font, left + 1, top + 74, 290, 18, Component.literal(hint)));
            search.setHint(Component.literal(hint));
            search.setValue(query);
            search.setResponder(value -> { query = value; page = 0; refreshGrid(); });
        }
        previous = button(0, 161, 30, "<", () -> { page--; refreshGrid(); });
        next = button(262, 161, 30, ">", () -> { page++; refreshGrid(); });
        previous.visible = next.visible = mode != Mode.EXACT;
        button(0, 194, 92, "Cancel", this::onClose);
        button(100, 194, 92, "Settings", () -> minecraft.setScreen(new SettingsScreen(this)));
        save = button(200, 194, 92, "Save", this::save);
        choices = options();
        refreshGrid();
    }

    private void changeFilter(boolean only) {
        familyOnly = only;
        if (only && !families.get(family).contains(itemType)) itemType = firstVariant();
        page = 0;
        query = "";
        rebuildWidgets();
    }

    private List<Choice> options() {
        if (mode == Mode.EXACT) return List.of();
        if (mode == Mode.FAMILY) return families.entrySet().stream().map(group -> {
            Item icon = group.getValue().contains(group.getKey().icon()) ? group.getKey().icon() : group.getValue().getFirst();
            return new Choice(new Entry(icon.getDefaultInstance(), true), group.getKey());
        }).toList();
        if (mode == Mode.TYPE || source == Source.TYPES) {
            var items = mode == Mode.TYPE && familyOnly ? families.getOrDefault(family, List.of()) : catalog;
            return items.stream().map(i -> new Choice(new Entry(i.getDefaultInstance(), true), null)).toList();
        }
        if (source == Source.SELECTED) return selected.stream().map(e -> new Choice(e, null)).toList();
        var options = new ArrayList<Choice>();
        for (Slot visible : parent.getMenu().slots) {
            if (!visible.hasItem() || !slot.mayPlace(visible.getItem())) continue;
            Entry entry = new Entry(visible.getItem(), false);
            if (options.stream().noneMatch(c -> entry.same(c.entry()))) options.add(new Choice(entry, null));
        }
        return options;
    }

    private void refreshGrid() {
        for (Button b : cells) removeWidget(b);
        cells.clear();
        String filter = query.strip().toLowerCase(Locale.ROOT);
        var filtered = filter.isEmpty() ? choices : choices.stream().filter(e ->
                e.label().getString().toLowerCase(Locale.ROOT).contains(filter)
                || BuiltInRegistries.ITEM.getKey(e.entry().sample().getItem()).toString().contains(filter)).toList();
        pages = Math.max(1, (filtered.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.clamp(page, 0, pages - 1);
        for (int i = page * PER_PAGE; i < Math.min(filtered.size(), (page + 1) * PER_PAGE); i++) {
            Choice choice = filtered.get(i);
            Entry entry = choice.entry();
            int cell = i % PER_PAGE;
            boolean marked = mode == Mode.FAMILY ? choice.family() == family : mode == Mode.TYPE ? entry.sample().is(itemType) :
                    mode == Mode.LIST && selected.stream().anyMatch(entry::same);
            cells.add(addRenderableWidget(new ItemButton(left + cell % 12 * 24 + 2, top + 103 + cell / 12 * 26,
                    choice, marked, () -> choose(choice))));
        }
        previous.active = page > 0;
        next.active = page + 1 < pages;
        save.active = switch (mode) {
            case LIST -> !selected.isEmpty();
            case FAMILY -> families.containsKey(family);
            case TYPE -> catalog.contains(itemType);
            case EXACT -> !exact.isEmpty();
        };
    }

    private void choose(Choice choice) {
        Entry entry = choice.entry();
        if (mode == Mode.FAMILY) {
            family = choice.family();
            familyOnly = true;
            if (!families.get(family).contains(itemType)) itemType = firstVariant();
        } else if (mode == Mode.TYPE) itemType = entry.sample().getItem();
        else if (mode == Mode.LIST) {
            if (!selected.removeIf(entry::same)) selected.add(entry);
            if (source == Source.SELECTED) choices = options();
        } else return;
        refreshGrid();
    }

    boolean valid() {
        return minecraft.player != null && minecraft.player.isAlive() && minecraft.player.containerMenu == parent.getMenu();
    }

    private void save() {
        if (!valid()) { onClose(); return; }
        ReservationRule rule = switch (mode) {
            case EXACT -> exact(exact); case FAMILY -> ReservationRule.family(family); case TYPE -> type(itemType); case LIST -> list(selected);
        };
        if (!store.set(slot.getContainerSlot(), rule)) { error = "Could not save reservation"; return; }
        onClose();
        feedback.run();
    }

    @Override public void onClose() { minecraft.setScreen(valid() ? parent : null); }
    @Override public void tick() { if (!valid()) onClose(); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        return (openingBindDown && ClientReservations.TOGGLE.matches(key, scan)) || super.keyPressed(key, scan, mods);
    }

    @Override public boolean keyReleased(int key, int scan, int mods) {
        if (openingBindDown && ClientReservations.TOGGLE.matches(key, scan)) { openingBindDown = false; return true; }
        return super.keyReleased(key, scan, mods);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (openingBindDown && ClientReservations.TOGGLE.matchesMouse(button)) { openingBindDown = false; return true; }
        return super.mouseReleased(x, y, button);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(left - 8, top - 6, left + 300, top + 220, 0xF2212226);
        g.drawCenteredString(font, title, width / 2, top + 5, 0xFFFFFFFF);
        if (mode == Mode.EXACT) {
            g.drawString(font, "Matches the item, custom name and enchantments.", left + 2, top + 70, 0xFFDDDDDD);
            g.renderItem(exact, left + 2, top + 103);
            g.drawString(font, exact.getHoverName(), left + 24, top + 107, 0xFFFFFFFF);
        } else if (mode == Mode.FAMILY) {
            g.drawString(font, "Choose a family to accept all its variants.", left + 2, top + 55, 0xFFDDDDDD);
        }
        String status = switch (mode) {
            case LIST -> selected.size() + " selected";
            case TYPE -> itemType.getDefaultInstance().getHoverName().getString();
            case FAMILY -> family == null ? "" : family.label();
            case EXACT -> "";
        };
        if (pages > 1) status += "   ·   Page " + (page + 1) + " / " + pages;
        g.drawCenteredString(font, error.isEmpty() ? status : error, width / 2, top + 167, 0xFFE5D39F);
        super.render(g, mx, my, delta);
        for (var button : cells) if (button.isHoveredOrFocused()) {
            var choice = ((ItemButton)button).choice;
            var e = choice.entry();
            if (choice.family() != null)
                g.setTooltipForNextFrame(Component.literal(choice.family().label() + " · " + families.get(choice.family()).size() + " item types"), mx, my);
            else if (e.typeOnly())
                g.setTooltipForNextFrame(Component.literal(e.sample().getHoverName().getString() + " · Any variant"), mx, my);
            else g.setTooltipForNextFrame(font, e.sample(), mx, my);
            if (button.isHovered()) break;
        }
    }

    private static final class ItemButton extends Button {
        final Choice choice;
        final boolean marked;
        ItemButton(int x, int y, Choice choice, boolean marked, Runnable action) {
            super(x, y, 23, 23, choice.label(), b -> action.run(), DEFAULT_NARRATION);
            this.choice = choice;
            this.marked = marked;
        }
        // The icon supplies the visual label. Keep the item name for narration.
        @Override public void renderString(GuiGraphics g, net.minecraft.client.gui.Font font, int color) {}

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            super.renderWidget(g, mx, my, delta);
            g.renderItem(choice.entry().sample(), getX() + 3, getY() + 3);
            if (marked) g.fill(getX() + 2, getY() + 19, getX() + 21, getY() + 21, 0xFFFFD374);
        }
    }
}
