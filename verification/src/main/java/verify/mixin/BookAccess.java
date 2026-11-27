package verify.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.*;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.gui.screens.recipebook.*;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
@Mixin(RecipeBookComponent.class)
public interface BookAccess {
    @Invoker("tryPlaceRecipe") boolean verifySelect(RecipeCollection group, RecipeDisplayId recipe);
}
