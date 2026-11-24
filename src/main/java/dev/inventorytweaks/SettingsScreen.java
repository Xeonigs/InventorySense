package dev.inventorytweaks;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class SettingsScreen extends Screen {
    private final Screen parent;
    private boolean saveFailed;

    public SettingsScreen(Screen parent) {
        super(Component.translatable("inventorytweaks.settings.title"));
        this.parent = parent;
    }

    private Component toggleLabel() {
        return Component.translatable("inventorytweaks.settings.protect",
                Component.translatable(ClientReservations.protectWithdrawals() ? "options.on" : "options.off"));
    }

    @Override protected void init() {
        int w = Math.min(width - 20, 300);
        addRenderableWidget(Button.builder(toggleLabel(), button -> {
            saveFailed = !ClientReservations.SETTINGS.setEnabled(!ClientReservations.protectWithdrawals());
            button.setMessage(toggleLabel());
        }).bounds((width - w) / 2, height / 2 - 76, w, 20).build());
        addRenderableWidget(Button.builder(refillLabel(), button -> {
            var settings = ClientReservations.SETTINGS;
            saveFailed = !settings.setRefillMode(settings.refillMode().next());
            button.setMessage(refillLabel());
        }).bounds((width - w) / 2, height / 2 - 30, w, 20).build());
        addRenderableWidget(Button.builder(recipeLabel(), button -> {
            var settings = ClientReservations.SETTINGS;
            saveFailed = !settings.setRecipeMode(settings.recipeMode().next());
            button.setMessage(recipeLabel());
        }).bounds((width - w) / 2, height / 2 + 16, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(width / 2 - 60, height / 2 + 73, 120, 20).build());
    }

    private String refillKey() {
        return "inventorytweaks.settings.refill." + ClientReservations.SETTINGS.refillMode().name().toLowerCase(java.util.Locale.ROOT);
    }

    private Component refillLabel() {
        return Component.translatable("inventorytweaks.settings.refill", Component.translatable(refillKey()));
    }

    private Component recipeLabel() {
        var mode = ClientReservations.SETTINGS.recipeMode().name().toLowerCase(java.util.Locale.ROOT);
        return Component.translatable("inventorytweaks.settings.recipes",
                Component.translatable("inventorytweaks.settings.recipes." + mode));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        super.extractRenderState(g, x, y, delta);
        g.centeredText(font, title, width / 2, height / 2 - 96, 0xFFFFFFFF);
        hint(g, "inventorytweaks.settings.hint", height / 2 - 53);
        hint(g, refillKey() + ".hint", height / 2 - 7);
        hint(g, "inventorytweaks.settings.recipes.hint", height / 2 + 39);
        if (saveFailed) g.centeredText(font, Component.translatable("inventorytweaks.settings.save_failed"),
                width / 2, height / 2 + 61, 0xFFFF9999);
    }

    private void hint(GuiGraphicsExtractor g, String key, int lineY) {
        for (var line : font.split(Component.translatable(key), Math.min(300, width - 20))) {
            g.centeredText(font, line, width / 2, lineY, 0xFFDDDDDD);
            lineY += font.lineHeight;
        }
    }

    @Override public void tick() {
        if (parent instanceof ReservationEditor editor && !editor.valid()) minecraft.gui.setScreen(null);
    }

    @Override public void onClose() {
        minecraft.gui.setScreen(parent instanceof ReservationEditor editor && !editor.valid() ? null : parent);
    }

    @Override public boolean isPauseScreen() { return parent == null || parent.isPauseScreen(); }
}
