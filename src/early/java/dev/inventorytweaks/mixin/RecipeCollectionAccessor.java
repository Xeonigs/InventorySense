package dev.inventorytweaks.mixin;

import java.util.Set;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RecipeCollection.class)
public interface RecipeCollectionAccessor {
    @Accessor("known") Set<RecipeHolder<?>> inventorytweaks$known();
    @Accessor("fitsDimensions") Set<RecipeHolder<?>> inventorytweaks$fitting();
    @Accessor("craftable") Set<RecipeHolder<?>> inventorytweaks$craftable();
}
