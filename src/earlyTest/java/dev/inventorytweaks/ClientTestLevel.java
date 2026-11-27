package dev.inventorytweaks;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import static org.mockito.Mockito.*;

final class ClientTestLevel {
    static void prepare(Level level) {
        // The older grid handler reads the concrete world field directly.
        try {
            var client = Level.class.getField("isClientSide");
            client.setAccessible(true);
            client.setBoolean(level, true);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        var recipes = mock(RecipeManager.class);
        when(level.getRecipeManager()).thenReturn(recipes);
        when(recipes.getRemainingItemsFor(eq(RecipeType.CRAFTING), any(CraftingInput.class), same(level)))
                .thenAnswer(call -> NonNullList.withSize(call.<CraftingInput>getArgument(1).size(), ItemStack.EMPTY));
    }
}
