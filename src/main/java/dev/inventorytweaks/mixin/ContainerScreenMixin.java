package dev.inventorytweaks.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.inventorytweaks.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenMixin implements ClientReservations.HoverAction {
    @Shadow @Final protected AbstractContainerMenu menu;
    @Shadow protected Slot hoveredSlot;
    @Invoker("getHoveredSlot") protected abstract Slot inventorytweaks$hover(double x, double y);
    @Unique private int inventorytweaks$flashSlot = -1;
    @Unique private long inventorytweaks$flashUntil;
    @Unique private int inventorytweaks$consumedButton = -1;
    @Unique private boolean inventorytweaks$tookPreview;
    @Unique private Slot inventorytweaks$pressed;
    @Unique private long inventorytweaks$pressedAt;
    @Unique private long inventorytweaks$sortPressedAt;
    @Unique private boolean inventorytweaks$sortDown, inventorytweaks$sortStorage;
    @Unique private int inventorytweaks$sortButton = -1;
    @Unique private boolean inventorytweaks$openingEditor;
    @Unique private static final long INVENTORYTWEAKS_HOLD = 450_000_000L;
    @Unique private ItemStack[] inventorytweaks$view;
    @Unique private Component inventorytweaks$notice;
    @Unique private long inventorytweaks$noticeUntil;

    @Inject(method = {"extractSlots", "extractTooltip"}, at = @At("HEAD"))
    private void inventorytweaks$beginDisplay(CallbackInfo ci) { inventorytweaks$view = PickupDisplay.current(); }

    @Inject(method = {"extractSlots", "extractTooltip"}, at = @At("RETURN"))
    private void inventorytweaks$endDisplay(CallbackInfo ci) { inventorytweaks$view = null; }

    @WrapOperation(method = {"extractSlot", "extractTooltip"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorytweaks$displayedStack(Slot slot, Operation<ItemStack> original) {
        ItemStack shown = CraftingChain.display(menu, slot);
        if (shown == null) shown = PickupDisplay.forSlot(inventorytweaks$view, slot);
        return shown == null ? original.call(slot) : shown;
    }

    @WrapOperation(method = "extractTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;hasItem()Z"))
    private boolean inventorytweaks$hasTooltip(Slot slot, Operation<Boolean> original) {
        ItemStack shown = CraftingChain.display(menu, slot);
        if (shown == null) shown = PickupDisplay.forSlot(inventorytweaks$view, slot);
        return shown == null ? original.call(slot) : !shown.isEmpty();
    }

    @WrapOperation(method = "extractCarriedItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;getCarried()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorytweaks$craftCursor(AbstractContainerMenu container, Operation<ItemStack> original) {
        return CraftingChain.displayCursor(container, original.call(container));
    }

    @Unique private boolean inventorytweaks$active(Minecraft mc) {
        return mc.player != null && mc.player.containerMenu == menu && mc.gui.screen() == (Object)this
            && !(mc.gui.screen() instanceof CreativeModeInventoryScreen) && Routing.supported(menu);
    }

    @Unique private void inventorytweaks$sort(InventorySort.Job job) {
        Minecraft mc = Minecraft.getInstance();
        if (!inventorytweaks$active(mc) || mc.gameMode == null) return;
        var result = job.execute(mc.player, (id, key, input) ->
                mc.gameMode.handleContainerInput(menu.containerId, id, key, input, mc.player));
        inventorytweaks$notice = Component.literal(result == InventorySort.State.DONE
                ? "Sorted" : "Inventory changed. Sort again to continue.");
        inventorytweaks$noticeUntil = System.nanoTime() + 1_500_000_000L;
    }

    @Override public boolean inventorytweaks$pressSort(double x, double y, boolean repeat) {
        if (repeat || inventorytweaks$sortDown) return inventorytweaks$sortDown;
        Minecraft mc = Minecraft.getInstance();
        if (!inventorytweaks$active(mc) || !mc.player.isAlive() || mc.player.isCreative() || mc.player.isSpectator()) return false;
        Slot hover = inventorytweaks$hover(x, y);
        inventorytweaks$sortStorage = !(menu instanceof InventoryMenu) && (hover == null || hover.container != mc.player.getInventory());
        inventorytweaks$sortDown = true;
        inventorytweaks$sortPressedAt = System.nanoTime();
        return true;
    }

    @Override public boolean inventorytweaks$releaseSort() {
        if (!inventorytweaks$sortDown) return false;
        inventorytweaks$finishSort(System.nanoTime() - inventorytweaks$sortPressedAt >= INVENTORYTWEAKS_HOLD, false);
        return true;
    }

    @Unique private void inventorytweaks$finishSort(boolean held, boolean stillDown) {
        inventorytweaks$sortDown = false;
        Minecraft mc = Minecraft.getInstance();
        if (CraftingChain.busy(menu) || !inventorytweaks$active(mc) || !mc.player.isAlive() || mc.player.isCreative() || mc.player.isSpectator()) return;
        if (!held) {
            try {
                var job = ClientReservations.savedSort(menu, inventorytweaks$sortStorage);
                if (job != null) { inventorytweaks$sort(job); return; }
                inventorytweaks$notice = Component.literal("Set down the stack on your cursor first.");
            } catch (IllegalArgumentException invalidOrder) {
                inventorytweaks$notice = Component.literal(invalidOrder.getMessage());
            }
            inventorytweaks$noticeUntil = System.nanoTime() + 1_500_000_000L;
            return;
        }
        inventorytweaks$openingEditor = true;
        try {
            mc.gui.setScreen(new SortScreen((AbstractContainerScreen<?>)(Object)this, inventorytweaks$sortStorage, stillDown, this::inventorytweaks$sort));
        } finally { inventorytweaks$openingEditor = false; }
    }

    @Override public boolean inventorytweaks$press(double x, double y, boolean repeat) {
        if (repeat) return inventorytweaks$pressed != null;
        Minecraft mc = Minecraft.getInstance();
        if (!inventorytweaks$active(mc)) return false;
        Slot slot = inventorytweaks$hover(x, y);
        if (slot == null) return false;
        boolean playerSlot = Routing.reservableSlot(slot, mc.player.getInventory());
        Reservations ender = EnderChestReservations.forMenu(menu);
        if (!playerSlot && ender == null) return false;
        inventorytweaks$pressed = slot;
        inventorytweaks$pressedAt = System.nanoTime();
        return true;
    }

    @Override public boolean inventorytweaks$release() {
        Slot slot = inventorytweaks$pressed;
        if (slot == null) return false;
        inventorytweaks$finishPress(slot, System.nanoTime() - inventorytweaks$pressedAt >= INVENTORYTWEAKS_HOLD, false);
        return true;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void inventorytweaks$hold(CallbackInfo ci) {
        if (!Minecraft.getInstance().isWindowActive()) {
            inventorytweaks$pressed = null;
            inventorytweaks$sortDown = false;
            return;
        }
        if (inventorytweaks$sortDown && System.nanoTime() - inventorytweaks$sortPressedAt >= INVENTORYTWEAKS_HOLD)
            inventorytweaks$finishSort(true, true);
        if (inventorytweaks$pressed != null && System.nanoTime() - inventorytweaks$pressedAt >= INVENTORYTWEAKS_HOLD)
            inventorytweaks$finishPress(inventorytweaks$pressed, true, true);
    }

    @Unique private void inventorytweaks$finishPress(Slot slot, boolean held, boolean stillDown) {
        inventorytweaks$pressed = null;
        Minecraft mc = Minecraft.getInstance();
        if (!inventorytweaks$active(mc) || CraftingChain.busy(menu)) return;
        boolean own = Routing.reservableSlot(slot, mc.player.getInventory());
        Reservations store = own ? ClientReservations.store(mc) : EnderChestReservations.forMenu(menu);
        if (store == null) return;
        if (held) {
            inventorytweaks$openingEditor = true;
            try {
                mc.gui.setScreen(new ReservationEditor((AbstractContainerScreen<?>)(Object)this, slot, store, own, stillDown,
                        () -> inventorytweaks$feedback(mc, slot)));
            } finally { inventorytweaks$openingEditor = false; }
        } else if (store.toggle(slot.getContainerSlot(), slot.getItem())) inventorytweaks$feedback(mc, slot);
    }

    @Inject(method = "removed", at = @At("HEAD"), cancellable = true)
    private void inventorytweaks$leaveScreen(CallbackInfo ci) {
        CraftingChain.manualInput();
        inventorytweaks$tookPreview = false;
        inventorytweaks$sortDown = false;
        inventorytweaks$sortButton = -1;
        inventorytweaks$pressed = null;
        inventorytweaks$consumedButton = -1;
        // The editor temporarily replaces the screen while its server-side menu stays open.
        if (inventorytweaks$openingEditor) ci.cancel();
    }

    @Unique private void inventorytweaks$feedback(Minecraft mc, Slot slot) {
        inventorytweaks$flashSlot = slot.index;
        inventorytweaks$flashUntil = System.nanoTime() + 200_000_000L;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.15F, 0.22F));
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void inventorytweaks$mouseBind(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
                && CraftingChain.takePreview(Minecraft.getInstance(), inventorytweaks$hover(event.x(), event.y()), event.hasShiftDown())) {
            inventorytweaks$tookPreview = true;
            cir.setReturnValue(true);
            return;
        }
        if (ClientReservations.SORT.matchesMouse(event) && inventorytweaks$pressSort(event.x(), event.y(), false)) {
            inventorytweaks$sortButton = event.button();
            cir.setReturnValue(true);
            return;
        }
        if (ClientReservations.TOGGLE.matchesMouse(event) && inventorytweaks$press(event.x(), event.y(), false)) {
            inventorytweaks$consumedButton = event.button();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void inventorytweaks$release(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (inventorytweaks$tookPreview && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            inventorytweaks$tookPreview = false;
            cir.setReturnValue(true);
            return;
        }
        if (inventorytweaks$sortButton == event.button()) {
            inventorytweaks$sortButton = -1;
            inventorytweaks$releaseSort();
            cir.setReturnValue(true);
            return;
        }
        if (inventorytweaks$consumedButton == event.button()) {
            inventorytweaks$consumedButton = -1;
            inventorytweaks$release();
            cir.setReturnValue(true);
        }
    }

    @WrapOperation(method = "mouseReleased", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;canItemQuickReplace(Lnet/minecraft/world/inventory/Slot;Lnet/minecraft/world/item/ItemStack;Z)Z"))
    private boolean inventorytweaks$bulkSource(Slot candidate, ItemStack stack, boolean allowFull, Operation<Boolean> original,
                                               MouseButtonEvent event) {
        if (menu instanceof InventoryMenu && inventorytweaks$active(Minecraft.getInstance())) {
            Slot origin = inventorytweaks$hover(event.x(), event.y());
            var inventory = Minecraft.getInstance().player.getInventory();
            if (Routing.playerSlot(origin, inventory) && (!Routing.playerSlot(candidate, inventory)
                    || net.minecraft.world.entity.player.Inventory.isHotbarSlot(origin.getContainerSlot())
                    != net.minecraft.world.entity.player.Inventory.isHotbarSlot(candidate.getContainerSlot()))) return false;
        }
        return original.call(candidate, stack, allowFull);
    }

    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
        at = @At("HEAD"), cancellable = true)
    private void inventorytweaks$quickMove(Slot slot, int id, int button, ContainerInput action, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (CraftingChain.busy(menu)) {
            mc.player.sendOverlayMessage(Component.translatable("inventorytweaks.craft.finishing"));
            ci.cancel();
            return;
        }
        if ((action != ContainerInput.QUICK_MOVE && action != ContainerInput.PICKUP_ALL)
                || !inventorytweaks$active(mc) || mc.gameMode == null || mc.player.isCreative() || mc.player.isSpectator()) return;
        var homes = ClientReservations.store(mc);
        PickupBatch.Click click = (index, key, input) -> mc.gameMode.handleContainerInput(menu.containerId, index, key, input, mc.player);
        Reservations ender = EnderChestReservations.forMenu(menu);
        Routing.Result result;
        if (action == ContainerInput.PICKUP_ALL) {
            result = CursorGather.gather(menu, slot, button, mc.player, homes, ender, click);
        } else {
            result = ArmorReservations.withdraw(mc.player, menu, slot, homes, click, () -> ArmorEquipSync.use(mc, mc.player));
            if (result == Routing.Result.VANILLA)
                result = Routing.transfer(menu, slot, mc.player, homes, ender, ClientReservations.protectWithdrawals(), click);
        }
        if (result != Routing.Result.VANILLA) ci.cancel();
        if (result == Routing.Result.RESERVED_SPACE || result == Routing.Result.CURSOR_BUSY) {
            inventorytweaks$notice = Component.translatable(result == Routing.Result.RESERVED_SPACE
                    ? "inventorytweaks.withdraw.reserved" : "inventorytweaks.withdraw.cursor");
            inventorytweaks$noticeUntil = System.nanoTime() + 1_500_000_000L;
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void inventorytweaks$withdrawalNotice(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        if (inventorytweaks$notice == null || System.nanoTime() >= inventorytweaks$noticeUntil) return;
        var font = Minecraft.getInstance().font;
        int middle = g.guiWidth() / 2;
        int half = font.width(inventorytweaks$notice) / 2 + 5;
        g.fill(middle - half, 2, middle + half, 7 + font.lineHeight, 0xE0202020);
        g.centeredText(font, inventorytweaks$notice, middle, 5, 0xFFFFFFFF);
    }

    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void inventorytweaks$decorate(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        var preview = CraftingChain.ghost(menu, slot);
        if (!preview.isEmpty()) {
            graphics.fakeItem(preview, slot.x, slot.y);
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x668B8B8B);
            graphics.itemDecorations(mc.font, preview, slot.x, slot.y);
            return;
        }
        if (!inventorytweaks$active(mc)) return;
        boolean playerSlot = Routing.reservableSlot(slot, mc.player.getInventory());
        Reservations ender = EnderChestReservations.forMenu(menu);
        if (!playerSlot && ender == null) return;
        int index = slot.getContainerSlot();
        ItemStack icon = playerSlot ? ClientReservations.store(mc).icon(index) : ender.icon(index);
        int x = slot.x, y = slot.y;
        if (!icon.isEmpty()) {
            ItemStack shown = CraftingChain.display(menu, slot);
            if (shown == null) shown = PickupDisplay.forSlot(inventorytweaks$view, slot);
            if (shown == null ? !slot.hasItem() : shown.isEmpty()) {
                graphics.fakeItem(icon, x, y);
                graphics.fill(x, y, x + 16, y + 16, 0x998B8B8B);
            }
            graphics.fill(x + 12, y, x + 16, y + 4, 0xFF33413C);
            graphics.fill(x + 13, y + 1, x + 15, y + 3, 0xFFFFD374);
        }
        if (slot.index == inventorytweaks$flashSlot && System.nanoTime() < inventorytweaks$flashUntil) {
            graphics.fill(x, y, x + 16, y + 16, 0x80FFE593);
        }
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"))
    private void inventorytweaks$craftTooltip(GuiGraphicsExtractor graphics, int x, int y, CallbackInfo ci) {
        var lines = CraftingChain.tooltip(menu, hoveredSlot);
        if (!lines.isEmpty()) graphics.setComponentTooltipForNextFrame(Minecraft.getInstance().font, lines, x, y);
    }
}
