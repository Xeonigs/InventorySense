package dev.inventorysense.mixin;

import dev.inventorysense.CraftingChain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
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
import java.util.List;

@Mixin(RecipeBookComponent.class)
abstract class CraftingBookMixin {
    @Shadow @Final protected RecipeBookMenu menu;
    @Shadow @Final private StackedItemContents stackedContents;
    @Shadow @Final private GhostSlots ghostSlots;
    @Shadow private RecipeDisplayId lastPlacedRecipe;
    @Shadow private EditBox searchBox;
    @Shadow private void selectMatchingRecipes() { throw new AssertionError(); }
    @Shadow public abstract boolean isVisible();
    @Shadow private boolean isFiltering() { throw new AssertionError(); }
    @Shadow private void updateCollections(boolean resetPage, boolean filtering) { throw new AssertionError(); }
    @Unique private final CraftingChain.Book inventorysense$book = new CraftingChain.Book();
    @Unique private boolean inventorysense$enabled;

    @Unique private boolean inventorysense$allowsRecipes() {
        return CraftingChain.enabledForSearch(searchBox == null ? "" : searchBox.getValue());
    }

    @Inject(method = "selectMatchingRecipes()V", at = @At("RETURN"))
    private void inventorysense$findCraftable(CallbackInfo ci) {
        if (menu instanceof AbstractCraftingMenu crafting) {
            inventorysense$enabled = inventorysense$allowsRecipes();
            CraftingChain.findCraftable(Minecraft.getInstance(), crafting, inventorysense$book, inventorysense$enabled);
        }
    }

    @Inject(method = "updateCollections", at = @At("HEAD"))
    private void inventorysense$syncSearch(boolean resetPage, boolean filtering, CallbackInfo ci) {
        if (menu instanceof AbstractCraftingMenu && inventorysense$enabled != inventorysense$allowsRecipes())
            selectMatchingRecipes();
    }

    @ModifyArg(method = "updateCollections", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookPage;updateCollections(Ljava/util/List;ZZ)V"), index = 0)
    private List<RecipeCollection> inventorysense$order(List<RecipeCollection> groups) {
        return inventorysense$enabled ? CraftingChain.orderedGroups(groups, isFiltering()) : groups;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void inventorysense$finishListing(CallbackInfo ci) {
        if (isVisible() && menu instanceof AbstractCraftingMenu crafting
                && (inventorysense$enabled != inventorysense$allowsRecipes()
                || CraftingChain.finishListing(Minecraft.getInstance(), crafting, inventorysense$book)))
            updateCollections(false, isFiltering());
    }

    @Inject(method = "tryPlaceRecipe", at = @At("HEAD"), cancellable = true)
    private void inventorysense$craft(RecipeCollection collection, RecipeDisplayId id, boolean shift,
                                       CallbackInfoReturnable<Boolean> ci) {
        CraftingChain.manualInput();
        if (!shift && menu instanceof AbstractCraftingMenu crafting && inventorysense$allowsRecipes()
                && collection.getRecipes().stream().anyMatch(entry -> entry.id().equals(id) && !entry.canCraft(stackedContents))
                && CraftingChain.prepare(Minecraft.getInstance(), crafting, inventorysense$book, id)) {
            ghostSlots.clear();
            lastPlacedRecipe = null;
            ci.setReturnValue(true);
        }
    }
}
