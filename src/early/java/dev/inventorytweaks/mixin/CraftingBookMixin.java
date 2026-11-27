package dev.inventorytweaks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.inventorytweaks.CraftingChain;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.*;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeBookComponent.class)
abstract class CraftingBookMixin {
    @Shadow protected RecipeBookMenu<?,?> menu;
    @Shadow @Final private StackedContents stackedContents;
    @Shadow private EditBox searchBox;
    @Shadow public abstract boolean isVisible();
    @Shadow private void updateCollections(boolean resetPage) { throw new AssertionError(); }
    @Unique private final CraftingChain.Book inventorytweaks$book = new CraftingChain.Book();
    @Unique private boolean inventorytweaks$refreshView;
    @Unique private boolean inventorytweaks$enabled;

    @Unique private boolean inventorytweaks$crafting() {
        return menu instanceof InventoryMenu || menu instanceof CraftingMenu;
    }

    @Inject(method = "recipesUpdated", at = @At("HEAD"))
    private void inventorytweaks$invalidate(CallbackInfo ci) { inventorytweaks$book.invalidate(); }

    @Inject(method = "updateCollections", at = @At(value = "INVOKE",
            target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V", shift = At.Shift.AFTER))
    private void inventorytweaks$find(boolean resetPage, CallbackInfo ci) {
        if (!inventorytweaks$crafting()) return;
        var mc = Minecraft.getInstance();
        inventorytweaks$enabled = CraftingChain.enabledForSearch(searchBox.getValue());
        if (inventorytweaks$refreshView) {
            for (var group : mc.player.getRecipeBook().getCollections()) {
                var flags = (RecipeCollectionAccessor)group;
                for (var holder : flags.inventorytweaks$fitting())
                    if (CraftingChain.layered(holder.id().toString())) flags.inventorytweaks$craftable().add(holder);
            }
        } else CraftingChain.findCraftable(mc, menu, inventorytweaks$book, inventorytweaks$enabled);
    }

    @ModifyArg(method = "updateCollections", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookPage;updateCollections(Ljava/util/List;Z)V"), index = 0)
    private List<RecipeCollection> inventorytweaks$order(List<RecipeCollection> groups) {
        return inventorytweaks$enabled ? CraftingChain.orderedGroups(groups, Minecraft.getInstance().player.getRecipeBook().isFiltering(menu)) : groups;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void inventorytweaks$finish(CallbackInfo ci) {
        if (!isVisible() || !inventorytweaks$crafting()) return;
        if (inventorytweaks$enabled != CraftingChain.enabledForSearch(searchBox.getValue())) updateCollections(false);
        else if (CraftingChain.finishListing(Minecraft.getInstance(), menu, inventorytweaks$book)) {
            inventorytweaks$refreshView = true;
            try { updateCollections(false); } finally { inventorytweaks$refreshView = false; }
        }
    }

    @WrapOperation(method = "mouseClicked", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;handlePlaceRecipe(ILnet/minecraft/world/item/crafting/RecipeHolder;Z)V"))
    private void inventorytweaks$preview(MultiPlayerGameMode game, int container, RecipeHolder<?> holder, boolean shift, Operation<Void> original) {
        CraftingChain.manualInput();
        if (!shift && inventorytweaks$crafting() && inventorytweaks$enabled && !stackedContents.canCraft(holder.value(), null)
                && CraftingChain.prepare(Minecraft.getInstance(), menu, inventorytweaks$book, holder.id().toString())) return;
        original.call(game, container, holder, shift);
    }
}
