package dev.inventorytweaks.mixin;

import dev.inventorytweaks.CraftingChain;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.ArrayList;
import java.util.List;

@Mixin(RecipeButton.class)
abstract class RecipeButtonMixin {
    @Shadow public abstract RecipeDisplayId getCurrentRecipe();

    @Inject(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIII)V", shift = At.Shift.AFTER))
    private void inventorytweaks$tint(GuiGraphics graphics, int x, int y, float delta, CallbackInfo ci) {
        CraftingChain.tint(graphics, (AbstractWidget)(Object)this, Integer.toString(getCurrentRecipe().index()));
    }

    @Inject(method = "getTooltipText", at = @At("RETURN"), cancellable = true)
    private void inventorytweaks$describeLayers(ItemStack stack, CallbackInfoReturnable<List<Component>> ci) {
        if (CraftingChain.layered(Integer.toString(getCurrentRecipe().index()))) {
            var lines = new ArrayList<>(ci.getReturnValue());
            lines.add(Component.translatable("inventorytweaks.craft.layered").withColor(0x9BC8E7));
            ci.setReturnValue(lines);
        }
    }
}

@Mixin(targets = "net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent$OverlayRecipeButton")
abstract class OverlayRecipeButtonMixin {
    @Shadow @Final private RecipeDisplayId recipe;

    @Inject(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIII)V", shift = At.Shift.AFTER))
    private void inventorytweaks$tint(GuiGraphics graphics, int x, int y, float delta, CallbackInfo ci) {
        CraftingChain.tint(graphics, (AbstractWidget)(Object)this, Integer.toString(recipe.index()));
    }
}
