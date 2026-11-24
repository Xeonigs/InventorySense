package dev.inventorytweaks;

import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class HotbarBlockCounts {
    private static final Identifier DIGITS = Identifier.fromNamespaceAndPath("inventorytweaks", "textures/gui/block_count_digits.png");
    private final Reference2IntOpenHashMap<Item> totals = new Reference2IntOpenHashMap<>();

    public void update(Inventory inventory) {
        totals.clear();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) add(inventory.getItem(i));
        add(inventory.getItem(Inventory.SLOT_OFFHAND));
    }

    private void add(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem) totals.addTo(stack.getItem(), stack.getCount());
    }

    public int total(ItemStack displayed) {
        return totals.getInt(displayed.getItem());
    }

    /** A native 3 by 5 pixel font stays legible even at GUI scale 1. */
    public static void draw(GuiGraphicsExtractor graphics, int x, int y, int total) {
        String label = Integer.toString(total);
        graphics.fill(x - 1, y - 1, x + label.length() * 4, y + 5, 0xD9263034);
        for (int i = 0; i < label.length(); i++) {
            int digit = label.charAt(i) - '0';
            graphics.blit(RenderPipelines.GUI_TEXTURED, DIGITS, x + 4 * i, y, digit * 4, 0, 3, 5, 40, 5);
        }
    }
}
