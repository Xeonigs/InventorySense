package dev.inventorytweaks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;
import java.util.function.Consumer;

/** Edits a copy of a custom profile. All item buttons act on the draft only. */
final class SortItemPicker extends Screen {
    private record Choice(String id, ItemStack icon, String name) {}
    private static final int COLUMNS = 7, PAGE_SIZE = COLUMNS * 4, ORDER_ROWS = 5;
    private final SortScreen parent;
    private final Consumer<String> accept;
    private final Map<String, Choice> catalog = new LinkedHashMap<>();
    private final List<Choice> nearby;
    private final List<String> order = new ArrayList<>();
    private final List<Button> entries = new ArrayList<>();
    private final boolean storage;
    private boolean all, emptyResults;
    private String query = "";
    private int left, top, page, pages, orderPage, orderPages, selected = -1;

    SortItemPicker(SortScreen parent, AbstractContainerMenu menu, boolean storage, String saved, Consumer<String> accept) {
        super(Component.literal("Custom item order"));
        this.parent = parent;
        this.storage = storage;
        this.accept = accept;
        var mc = Minecraft.getInstance();
        var flags = mc.level.enabledFeatures();
        BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR && item.isEnabled(flags)).map(item -> {
            var icon = item.getDefaultInstance();
            return new Choice(BuiltInRegistries.ITEM.getKey(item).toString(), icon, icon.getHoverName().getString());
        }).sorted(Comparator.comparing(Choice::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Choice::id))
                .forEach(choice -> catalog.put(choice.id(), choice));
        nearby = menu.slots.stream().filter(slot -> slot.isActive() && slot.hasItem() && (storage
                        ? slot.container != mc.player.getInventory() : Routing.playerSlot(slot, mc.player.getInventory())))
                .map(slot -> BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString())
                .distinct().map(catalog::get).filter(Objects::nonNull).toList();
        all = nearby.isEmpty();
        for (String token : saved.strip().split("[,\\s]+")) {
            if (token.isEmpty()) continue;
            ResourceLocation id = ResourceLocation.tryParse(token);
            String key = id == null ? token : id.toString();
            if (!order.contains(key)) order.add(key);
        }
    }

    private Button button(int x, int y, int w, String label, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(left + x, top + y, w, 18).build());
    }

    @Override protected void init() {
        entries.clear();
        left = (width - 308) / 2;
        top = (height - 220) / 2;
        button(0, 18, 81, storage ? "In storage" : "In inventory", () -> show(false)).active = all && !nearby.isEmpty();
        button(83, 18, 71, "All items", () -> show(true)).active = !all;
        var search = addRenderableWidget(new EditBox(font, left + 1, top + 40, 152, 18, Component.literal("Search items")));
        search.setHint(Component.literal("Search items"));
        search.setValue(query);
        search.setResponder(text -> { query = text; page = 0; refresh(); });
        button(0, 202, 150, "Cancel", this::onClose);
        button(158, 202, 150, "Done", () -> { accept.accept(String.join(", ", order)); onClose(); });
        refresh();
    }

    private void show(boolean showAll) {
        all = showAll;
        page = 0;
        rebuildWidgets();
    }

    private void refresh() {
        for (Button button : entries) removeWidget(button);
        entries.clear();
        String filter = query.strip().toLowerCase(Locale.ROOT);
        var filtered = (all ? catalog.values() : nearby).stream().filter(c ->
                c.name().toLowerCase(Locale.ROOT).contains(filter) || c.id().contains(filter)).toList();
        pages = Math.max(1, Math.ceilDiv(filtered.size(), PAGE_SIZE));
        page = Math.clamp(page, 0, pages - 1);
        for (int i = page * PAGE_SIZE; i < Math.min(filtered.size(), (page + 1) * PAGE_SIZE); i++) {
            Choice choice = filtered.get(i);
            int cell = i % PAGE_SIZE;
            entries.add(addRenderableWidget(new IconButton(left + cell % COLUMNS * 22, top + 63 + cell / COLUMNS * 22,
                    choice, order.contains(choice.id()), () -> {
                        if (!order.contains(choice.id())) order.add(choice.id());
                        select(order.indexOf(choice.id()));
                    })));
        }
        orderPages = Math.max(1, Math.ceilDiv(order.size(), ORDER_ROWS));
        orderPage = Math.clamp(orderPage, 0, orderPages - 1);
        for (int i = orderPage * ORDER_ROWS; i < Math.min(order.size(), (orderPage + 1) * ORDER_ROWS); i++) {
            int index = i;
            Choice choice = catalog.get(order.get(i));
            String name = choice == null ? order.get(i) : choice.name();
            String label = (i + 1) + ". " + name;
            Button row = button(160, 41 + (i % ORDER_ROWS) * 22, 148, font.plainSubstrByWidth(label, 140), () -> select(index));
            row.active = index != selected;
            row.setTooltip(Tooltip.create(Component.literal(label)));
            entries.add(row);
        }
        addControl(0, 155, 28, "<", page > 0, () -> { page--; refresh(); });
        addControl(126, 155, 28, ">", page + 1 < pages, () -> { page++; refresh(); });
        addControl(160, 155, 28, "<", orderPage > 0, () -> { orderPage--; selected = -1; refresh(); });
        addControl(280, 155, 28, ">", orderPage + 1 < orderPages, () -> { orderPage++; selected = -1; refresh(); });
        if (!all && query.isBlank()) {
            addControl(0, 178, 154, storage ? "Add storage contents" : "Add inventory contents",
                    nearby.stream().anyMatch(choice -> !order.contains(choice.id())), () -> {
                        int firstNew = order.size();
                        for (Choice choice : nearby) if (!order.contains(choice.id())) order.add(choice.id());
                        select(firstNew);
                    });
        }
        addControl(160, 178, 39, "Up", selected > 0, () -> move(-1));
        addControl(201, 178, 45, "Down", selected >= 0 && selected + 1 < order.size(), () -> move(1));
        addControl(248, 178, 60, "Remove", selected >= 0, () -> {
            order.remove(selected);
            select(Math.min(selected, order.size() - 1));
        });
        emptyResults = filtered.isEmpty();
    }

    private void addControl(int x, int y, int w, String label, boolean enabled, Runnable action) {
        Button b = button(x, y, w, label, action);
        b.active = enabled;
        entries.add(b);
    }

    private void select(int index) {
        selected = index;
        orderPage = Math.max(0, index / ORDER_ROWS);
        refresh();
    }

    private void move(int offset) {
        Collections.swap(order, selected, selected + offset);
        select(selected + offset);
    }

    @Override public void tick() { if (!parent.valid()) minecraft.setScreen(null); }
    @Override public void onClose() { minecraft.setScreen(parent.valid() ? parent : null); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(left - 4, top - 4, left + 312, top + 224, 0xEC212226);
        g.drawCenteredString(font, title, width / 2, top, 0xFFFFFFFF);
        g.drawString(font, "Priority order", left + 162, top + 23, 0xFFFFFFFF);
        if (order.isEmpty()) g.drawString(font, "Click items to add them.", left + 163, top + 46, 0xFFDDDDDD);
        if (emptyResults) g.drawCenteredString(font, "No matching items", left + 77, top + 92, 0xFFDDDDDD);
        g.drawCenteredString(font, (page + 1) + " / " + pages, left + 77, top + 160, 0xFFDDDDDD);
        g.drawCenteredString(font, (orderPage + 1) + " / " + orderPages, left + 234, top + 160, 0xFFDDDDDD);
        super.render(g, mx, my, delta);
    }

    private static final class IconButton extends Button {
        private final Choice choice;
        private final boolean marked;
        IconButton(int x, int y, Choice choice, boolean marked, Runnable action) {
            super(x, y, 21, 21, Component.literal(choice.name()), b -> action.run(), DEFAULT_NARRATION);
            this.choice = choice;
            this.marked = marked;
            setTooltip(Tooltip.create(Component.literal(choice.name())));
        }
        // The icon supplies the visual label. Keep the item name for narration.
        @Override public void renderString(GuiGraphics g, net.minecraft.client.gui.Font font, int color) {}

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            super.renderWidget(g, mx, my, delta);
            g.renderItem(choice.icon(), getX() + 2, getY() + 2);
            if (marked) g.fill(getX() + 2, getY() + 18, getX() + 19, getY() + 20, 0xFFFFD374);
        }
    }
}
