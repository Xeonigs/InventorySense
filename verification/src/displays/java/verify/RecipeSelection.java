package verify;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.world.item.Items;
import verify.mixin.*;

final class RecipeSelection {
    static void hopper(Minecraft mc) {
            var book=((RecipeScreenAccess)mc.screen).verifyBook(); if (!book.isVisible()) book.toggleVisibility();
            var ctx=net.minecraft.world.item.crafting.display.SlotDisplayContext.fromLevel(mc.level);
            for(var group:mc.player.getRecipeBook().getCollections()) for(var recipe:group.getRecipes())
                if(recipe.display().result().resolveForFirstStack(ctx).is(Items.HOPPER)) {
                    if (!((BookAccess)book).verifySelect(group,recipe.id())) throw new AssertionError("select hopper");
                    return;
                }
            throw new AssertionError("hopper recipe missing");
    }
}
