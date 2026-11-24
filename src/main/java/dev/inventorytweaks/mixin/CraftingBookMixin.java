package dev.inventorytweaks.mixin;

import dev.inventorytweaks.CraftingChain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.gui.screens.recipebook.GhostSlots;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeBookComponent.class)
abstract class CraftingBookMixin {
    @Shadow @Final protected RecipeBookMenu menu;
    @Shadow @Final private StackedItemContents stackedContents;
    @Shadow @Final private GhostSlots ghostSlots;
    @Shadow private RecipeDisplayId lastPlacedRecipe;
    @Unique private final CraftingChain.Book inventorytweaks$book = new CraftingChain.Book();

    @Inject(method = "selectMatchingRecipes()V", at = @At("RETURN"))
    private void inventorytweaks$findCraftable(CallbackInfo ci) {
        if (menu instanceof AbstractCraftingMenu crafting)
            CraftingChain.findCraftable(Minecraft.getInstance(), crafting, inventorytweaks$book);
    }

    @Inject(method = "tryPlaceRecipe", at = @At("HEAD"), cancellable = true)
    private void inventorytweaks$craft(RecipeCollection collection, RecipeDisplayId id, boolean shift,
                                       CallbackInfoReturnable<Boolean> ci) {
        if (CraftingChain.busy(menu)) {
            Minecraft.getInstance().player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("inventorytweaks.craft.finishing"));
            ci.setReturnValue(false);
            return;
        }
        CraftingChain.manualInput();
        if (!shift && menu instanceof AbstractCraftingMenu crafting
                && collection.getRecipes().stream().anyMatch(entry -> entry.id().equals(id) && !entry.canCraft(stackedContents))
                && CraftingChain.prepare(Minecraft.getInstance(), crafting, inventorytweaks$book, id)) {
            ghostSlots.clear();
            lastPlacedRecipe = null;
            ci.setReturnValue(true);
        }
    }
}
