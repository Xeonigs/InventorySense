package dev.inventorytweaks;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import java.util.List;
import java.util.function.Consumer;

public final class SortScreen extends Screen {
    private final AbstractContainerScreen<?> parent;
    private final Consumer<InventorySort.Job> start;
    private boolean storage;
    private SortPreferences prefs;
    private InventorySort.Mode mode;
    private String profile, items, error = "";
    private int left, top;
    private boolean openingBindDown;

    public SortScreen(AbstractContainerScreen<?> parent, boolean storage, boolean openingBindDown, Consumer<InventorySort.Job> start) {
        super(Component.literal("Sort inventory"));
        this.parent = parent;
        this.start = start;
        this.openingBindDown = openingBindDown;
        load(storage);
    }

    private void load(boolean side) {
        storage = side;
        prefs = new SortPreferences(ClientReservations.SETTINGS, storage);
        mode = prefs.mode();
        profile = prefs.selected();
        items = prefs.items(profile);
        error = "";
    }

    private Button button(int x, int y, int w, String text, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text), b -> action.run())
                .bounds(left + x, top + y, w, 20).build());
    }

    private EditBox field(int y, String label, String value, int limit, Consumer<String> changed) {
        var box = addRenderableWidget(new EditBox(font, left, top + y, 280, 18, Component.literal(label)));
        box.setMaxLength(limit);
        box.setValue(value);
        box.setResponder(changed);
        return box;
    }

    @Override protected void init() {
        left = (width - 280) / 2;
        top = (height - 194) / 2;
        button(0, 18, 138, "Player inventory", () -> { load(false); rebuildWidgets(); }).active = storage;
        button(142, 18, 138, "Storage", () -> { load(true); rebuildWidgets(); }).active =
                !storage && !(parent.getMenu() instanceof InventoryMenu);
        int x = 0;
        for (var option : InventorySort.Mode.values()) {
            button(x, 43, 69, option.label, () -> { mode = option; error = ""; rebuildWidgets(); }).active = option != mode;
            x += 70;
        }
        if (mode == InventorySort.Mode.CUSTOM) {
            button(0, 68, 138, "Next saved order", this::next).active = !prefs.profiles().isEmpty();
            button(142, 68, 138, "New order", () -> { profile = ""; items = ""; error = ""; rebuildWidgets(); });
            field(100, "Order name", profile, 40, value -> profile = value);
            field(133, "Item IDs in priority order", items, 4096, value -> items = value)
                    .setHint(Component.literal("diamond, iron_ingot, stone"));
        }
        button(0, 172, 138, "Cancel", this::onClose);
        button(142, 172, 138, mode == InventorySort.Mode.CUSTOM ? "Save and sort" : "Sort", this::sort);
    }

    private void next() {
        List<String> names = prefs.profiles();
        profile = names.get((names.indexOf(profile) + 1) % names.size());
        items = prefs.items(profile);
        error = "";
        rebuildWidgets();
    }

    private boolean valid() {
        return minecraft.player != null && minecraft.gameMode != null && minecraft.player.isAlive()
                && !minecraft.player.isCreative() && !minecraft.player.isSpectator()
                && minecraft.player.containerMenu == parent.getMenu();
    }

    private void sort() {
        if (!valid()) { minecraft.gui.setScreen(null); return; }
        List<String> order = List.of();
        if (mode == InventorySort.Mode.CUSTOM) {
            profile = profile.strip();
            if (profile.isEmpty()) { error = "Give this order a name."; return; }
            try { order = SortPreferences.parse(items); }
            catch (IllegalArgumentException e) { error = e.getMessage(); return; }
        }
        if (!parent.getMenu().getCarried().isEmpty()) { error = "Set down the stack on your cursor first."; return; }
        var job = ClientReservations.planSort(parent.getMenu(), storage, mode, order);
        if (job == null) { error = "Sorting is unavailable here."; return; }
        if (!prefs.save(mode, profile, order)) { error = "Could not save your sort settings."; return; }
        minecraft.gui.setScreen(parent);
        start.accept(job);
    }

    @Override public void tick() { if (!valid()) minecraft.gui.setScreen(null); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean keyPressed(KeyEvent event) {
        return (openingBindDown && ClientReservations.SORT.matches(event)) || super.keyPressed(event);
    }
    @Override public boolean keyReleased(KeyEvent event) {
        if (openingBindDown && ClientReservations.SORT.matches(event)) { openingBindDown = false; return true; }
        return super.keyReleased(event);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (openingBindDown && ClientReservations.SORT.matchesMouse(event)) { openingBindDown = false; return true; }
        return super.mouseReleased(event);
    }
    @Override public void onClose() { minecraft.gui.setScreen(valid() ? parent : null); }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        g.centeredText(font, title, width / 2, top + 3, 0xFFFFFFFF);
        if (mode == InventorySort.Mode.CUSTOM) {
            g.text(font, "Order name", left, top + 90, 0xFFDDDDDD);
            g.text(font, "Item IDs, first to last", left, top + 123, 0xFFDDDDDD);
        } else {
            String hint = switch (mode) {
                case ID -> "By namespaced item ID, A to Z.";
                case NAME -> "By displayed item name, A to Z.";
                default -> "Highest rarity first, then item ID.";
            };
            g.centeredText(font, Component.literal(hint), width / 2, top + 88, 0xFFDDDDDD);
        }
        if (!error.isEmpty()) g.centeredText(font, Component.literal(font.plainSubstrByWidth(error, 280)),
                width / 2, top + 158, 0xFFFF9999);
    }
}
