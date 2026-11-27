package dev.inventorytweaks.mixin;

import dev.inventorytweaks.CraftingChain;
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
    @Unique private final CraftingChain.Book inventorytweaks$book = new CraftingChain.Book();
    @Unique private boolean inventorytweaks$enabled;

    @Unique private boolean inventorytweaks$allowsRecipes() {
        return CraftingChain.enabledForSearch(searchBox == null ? "" : searchBox.getValue());
    }

    @Inject(method = "selectMatchingRecipes()V", at = @At("RETURN"))
    private void inventorytweaks$findCraftable(CallbackInfo ci) {
        if (menu instanceof AbstractCraftingMenu crafting) {
            inventorytweaks$enabled = inventorytweaks$allowsRecipes();
            CraftingChain.findCraftable(Minecraft.getInstance(), crafting, inventorytweaks$book, inventorytweaks$enabled);
        }
    }

    @Inject(method = "updateCollections", at = @At("HEAD"))
    private void inventorytweaks$syncSearch(boolean resetPage, boolean filtering, CallbackInfo ci) {
        if (menu instanceof AbstractCraftingMenu && inventorytweaks$enabled != inventorytweaks$allowsRecipes())
            selectMatchingRecipes();
    }

    @ModifyArg(method = "updateCollections", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookPage;updateCollections(Ljava/util/List;ZZ)V"), index = 0)
    private List<RecipeCollection> inventorytweaks$order(List<RecipeCollection> groups) {
        return inventorytweaks$enabled ? CraftingChain.orderedGroups(groups, isFiltering()) : groups;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void inventorytweaks$finishListing(CallbackInfo ci) {
        if (isVisible() && menu instanceof AbstractCraftingMenu crafting
                && (inventorytweaks$enabled != inventorytweaks$allowsRecipes()
                || CraftingChain.finishListing(Minecraft.getInstance(), crafting, inventorytweaks$book)))
            updateCollections(false, isFiltering());
    }

    @Inject(method = "tryPlaceRecipe", at = @At("HEAD"), cancellable = true)
    private void inventorytweaks$craft(RecipeCollection collection, RecipeDisplayId id,
                                       CallbackInfoReturnable<Boolean> ci) {
        CraftingChain.manualInput();
        if (!net.minecraft.client.gui.screens.Screen.hasShiftDown() && menu instanceof AbstractCraftingMenu crafting && inventorytweaks$allowsRecipes()
                && collection.getRecipes().stream().anyMatch(entry -> entry.id().equals(id) && !entry.canCraft(stackedContents))
                && CraftingChain.prepare(Minecraft.getInstance(), crafting, inventorytweaks$book, Integer.toString(id.index()))) {
            ghostSlots.clear();
            lastPlacedRecipe = null;
            ci.setReturnValue(true);
        }
    }
}
