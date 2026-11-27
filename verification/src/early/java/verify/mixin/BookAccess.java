package verify.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.*;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.*;
@Mixin(RecipeBookComponent.class)
public interface BookAccess {
    @Accessor("recipeBookPage") RecipeBookPage verifyPage();
    @Accessor("searchBox") EditBox verifySearch();
    @Invoker("checkSearchStringUpdate") void verifyRefresh();
}