package dev.inventorytweaks;

import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;

import java.util.Set;

public final class HotbarCounts {
    public static final int HIDDEN = -1;
    private static final ResourceLocation DIGITS = ResourceLocation.fromNamespaceAndPath("inventorytweaks", "textures/gui/block_count_digits.png");
    // Vanilla implements these one-use interactions in item or block code rather than a stack component.
    private static final Set<Item> USE_SUPPLIES = Set.of(Items.ENDER_PEARL, Items.ENDER_EYE, Items.END_CRYSTAL,
            Items.BONE_MEAL, Items.HONEYCOMB, Items.INK_SAC, Items.GLOW_INK_SAC, Items.NAME_TAG,
            Items.GLASS_BOTTLE, Items.MAP, Items.KNOWLEDGE_BOOK, Items.WHEAT);
    private final Reference2IntOpenHashMap<Item> totals = new Reference2IntOpenHashMap<>();
    private int arrows;

    public void update(Inventory inventory) {
        totals.clear();
        arrows = 0;
        // Start with backpack stacks so a type only gets a label if some of it is out of view.
        for (int i = Inventory.SELECTION_SIZE; i < Inventory.INVENTORY_SIZE; i++) add(inventory.getItem(i), true);
        for (int i = 0; i < Inventory.SELECTION_SIZE; i++) add(inventory.getItem(i), false);
        add(inventory.getItem(Inventory.SLOT_OFFHAND), false);
    }

    private void add(ItemStack stack, boolean backpack) {
        if (stack.isEmpty()) return;
        if (ProjectileWeaponItem.ARROW_ONLY.test(stack)) arrows += stack.getCount();
        if ((backpack || totals.containsKey(stack.getItem())) && countedType(stack))
            totals.addTo(stack.getItem(), stack.getCount());
    }

    private static boolean countedType(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof BlockItem || stack.has(DataComponents.FOOD) || stack.has(DataComponents.CONSUMABLE)
                || stack.has(DataComponents.USE_REMAINDER) || stack.has(DataComponents.DEATH_PROTECTION)
                || (item instanceof ProjectileItem && !stack.has(DataComponents.MAX_DAMAGE))
                || item instanceof SpawnEggItem || item instanceof DyeItem || item instanceof BucketItem
                || USE_SUPPLIES.contains(item);
    }

    public int countFor(ItemStack displayed) {
        if (displayed.getItem() instanceof BowItem) return arrows;
        if (!countedType(displayed)) return HIDDEN;
        return totals.getOrDefault(displayed.getItem(), HIDDEN);
    }

    /** A native 3 by 5 pixel font stays legible even at GUI scale 1. */
    public static void draw(GuiGraphics graphics, int x, int y, int total) {
        String label = Integer.toString(total);
        graphics.fill(x - 1, y - 1, x + label.length() * 4, y + 5, 0xD9263034);
        for (int i = 0; i < label.length(); i++) {
            int digit = label.charAt(i) - '0';
            graphics.blit(RenderPipelines.GUI_TEXTURED, DIGITS, x + 4 * i, y, digit * 4, 0, 3, 5, 40, 5);
        }
    }
}
