package verify.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.*;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.gui.screens.recipebook.*;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
@Mixin(AbstractRecipeBookScreen.class)
public interface RecipeScreenAccess {
    @Accessor("recipeBookComponent") RecipeBookComponent<?> verifyBook();
}
