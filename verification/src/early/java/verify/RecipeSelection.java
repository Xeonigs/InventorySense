package verify;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.world.item.Items;
import verify.mixin.*;

final class RecipeSelection {
    static void hopper(Minecraft mc) {
        var book=((CraftingScreen)mc.screen).getRecipeBookComponent();
        if (!book.isVisible()) book.toggleVisibility();
        var access=(BookAccess)book;
        access.verifySearch().setValue("hopper");
        access.verifyRefresh();
        for (var button : ((PageAccess)access.verifyPage()).verifyButtons()) {
            if (button.visible && button.getRecipe().value().getResultItem(mc.level.registryAccess()).is(Items.HOPPER)) {
                if (!book.mouseClicked(button.getX()+8,button.getY()+8,0)) throw new AssertionError("select hopper");
                return;
            }
        }
        throw new AssertionError("hopper recipe missing");
    }
}
