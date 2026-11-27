package verify.mixin;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.*;
import net.minecraft.client.gui.screens.recipebook.*;
@Mixin(RecipeBookPage.class)
public interface PageAccess {
    @Accessor("buttons") List<RecipeButton> verifyButtons();
}