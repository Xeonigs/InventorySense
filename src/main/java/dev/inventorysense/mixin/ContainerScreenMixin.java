package dev.inventorysense.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.inventorysense.*;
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
    @Invoker("getHoveredSlot") protected abstract Slot inventorysense$hover(double x, double y);
    @Unique private int inventorysense$flashSlot = -1;
    @Unique private long inventorysense$flashUntil;
    @Unique private int inventorysense$consumedButton = -1;
    @Unique private boolean inventorysense$tookPreview;
    @Unique private Slot inventorysense$pressed;
    @Unique private long inventorysense$pressedAt;
    @Unique private long inventorysense$sortPressedAt;
    @Unique private boolean inventorysense$sortDown, inventorysense$sortStorage;
    @Unique private int inventorysense$sortButton = -1;
    @Unique private boolean inventorysense$openingEditor;
    @Unique private static final long INVENTORYSENSE_HOLD = 450_000_000L;
    @Unique private ItemStack[] inventorysense$view;
    @Unique private Component inventorysense$notice;
    @Unique private long inventorysense$noticeUntil;

    @Inject(method = {"extractSlots", "extractTooltip"}, at = @At("HEAD"))
    private void inventorysense$beginDisplay(CallbackInfo ci) { inventorysense$view = PickupDisplay.current(); }

    @Inject(method = {"extractSlots", "extractTooltip"}, at = @At("RETURN"))
    private void inventorysense$endDisplay(CallbackInfo ci) { inventorysense$view = null; }

    @WrapOperation(method = {"extractSlot", "extractTooltip"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorysense$displayedStack(Slot slot, Operation<ItemStack> original) {
        ItemStack shown = PickupDisplay.forSlot(inventorysense$view, slot);
        return shown == null ? original.call(slot) : shown;
    }

    @WrapOperation(method = "extractTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;hasItem()Z"))
    private boolean inventorysense$hasTooltip(Slot slot, Operation<Boolean> original) {
        ItemStack shown = PickupDisplay.forSlot(inventorysense$view, slot);
        return shown == null ? original.call(slot) : !shown.isEmpty();
    }

    @Unique private boolean inventorysense$active(Minecraft mc) {
        return mc.player != null && mc.player.containerMenu == menu && mc.gui.screen() == (Object)this
            && !(mc.gui.screen() instanceof CreativeModeInventoryScreen) && Routing.supported(menu);
    }

    @Unique private void inventorysense$sort(InventorySort.Job job) {
        Minecraft mc = Minecraft.getInstance();
        if (!inventorysense$active(mc) || mc.gameMode == null) return;
        var result = job.execute(mc.player, (id, key, input) ->
                mc.gameMode.handleContainerInput(menu.containerId, id, key, input, mc.player));
        inventorysense$notice = Component.literal(result == InventorySort.State.DONE
                ? "Sorted" : "Inventory changed. Sort again to continue.");
        inventorysense$noticeUntil = System.nanoTime() + 1_500_000_000L;
    }

    @Override public boolean inventorysense$pressSort(double x, double y, boolean repeat) {
        if (repeat || inventorysense$sortDown) return inventorysense$sortDown;
        Minecraft mc = Minecraft.getInstance();
        if (!inventorysense$active(mc) || !mc.player.isAlive() || mc.player.isCreative() || mc.player.isSpectator()) return false;
        Slot hover = inventorysense$hover(x, y);
        inventorysense$sortStorage = !(menu instanceof InventoryMenu) && (hover == null || hover.container != mc.player.getInventory());
        inventorysense$sortDown = true;
        inventorysense$sortPressedAt = System.nanoTime();
        return true;
    }

    @Override public boolean inventorysense$releaseSort() {
        if (!inventorysense$sortDown) return false;
        inventorysense$finishSort(System.nanoTime() - inventorysense$sortPressedAt >= INVENTORYSENSE_HOLD, false);
        return true;
    }

    @Unique private void inventorysense$finishSort(boolean held, boolean stillDown) {
        inventorysense$sortDown = false;
        Minecraft mc = Minecraft.getInstance();
        if (!inventorysense$active(mc) || !mc.player.isAlive() || mc.player.isCreative() || mc.player.isSpectator()) return;
        if (!held) {
            try {
                var job = ClientReservations.savedSort(menu, inventorysense$sortStorage);
                if (job != null) { inventorysense$sort(job); return; }
                inventorysense$notice = Component.literal("Set down the stack on your cursor first.");
            } catch (IllegalArgumentException invalidOrder) {
                inventorysense$notice = Component.literal(invalidOrder.getMessage());
            }
            inventorysense$noticeUntil = System.nanoTime() + 1_500_000_000L;
            return;
        }
        inventorysense$openingEditor = true;
        try {
            mc.gui.setScreen(new SortScreen((AbstractContainerScreen<?>)(Object)this, inventorysense$sortStorage, stillDown, this::inventorysense$sort));
        } finally { inventorysense$openingEditor = false; }
    }

    @Override public boolean inventorysense$press(double x, double y, boolean repeat) {
        if (repeat) return inventorysense$pressed != null;
        Minecraft mc = Minecraft.getInstance();
        if (!inventorysense$active(mc)) return false;
        Slot slot = inventorysense$hover(x, y);
        if (slot == null) return false;
        boolean playerSlot = Routing.reservableSlot(slot, mc.player.getInventory());
        Reservations ender = EnderChestReservations.forMenu(menu);
        if (!playerSlot && ender == null) return false;
        inventorysense$pressed = slot;
        inventorysense$pressedAt = System.nanoTime();
        return true;
    }

    @Override public boolean inventorysense$release() {
        Slot slot = inventorysense$pressed;
        if (slot == null) return false;
        inventorysense$finishPress(slot, System.nanoTime() - inventorysense$pressedAt >= INVENTORYSENSE_HOLD, false);
        return true;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void inventorysense$hold(CallbackInfo ci) {
        if (!Minecraft.getInstance().isWindowActive()) {
            inventorysense$pressed = null;
            inventorysense$sortDown = false;
            return;
        }
        if (inventorysense$sortDown && System.nanoTime() - inventorysense$sortPressedAt >= INVENTORYSENSE_HOLD)
            inventorysense$finishSort(true, true);
        if (inventorysense$pressed != null && System.nanoTime() - inventorysense$pressedAt >= INVENTORYSENSE_HOLD)
            inventorysense$finishPress(inventorysense$pressed, true, true);
    }

    @Unique private void inventorysense$finishPress(Slot slot, boolean held, boolean stillDown) {
        inventorysense$pressed = null;
        Minecraft mc = Minecraft.getInstance();
        if (!inventorysense$active(mc)) return;
        boolean own = Routing.reservableSlot(slot, mc.player.getInventory());
        Reservations store = own ? ClientReservations.store(mc) : EnderChestReservations.forMenu(menu);
        if (store == null) return;
        if (held) {
            inventorysense$openingEditor = true;
            try {
                mc.gui.setScreen(new ReservationEditor((AbstractContainerScreen<?>)(Object)this, slot, store, own, stillDown,
                        () -> inventorysense$feedback(mc, slot)));
            } finally { inventorysense$openingEditor = false; }
        } else if (store.toggle(slot.getContainerSlot(), slot.getItem())) inventorysense$feedback(mc, slot);
    }

    @Inject(method = "removed", at = @At("HEAD"), cancellable = true)
    private void inventorysense$leaveScreen(CallbackInfo ci) {
        CraftingChain.closed(menu);
        inventorysense$tookPreview = false;
        inventorysense$sortDown = false;
        inventorysense$sortButton = -1;
        inventorysense$pressed = null;
        inventorysense$consumedButton = -1;
        // The editor temporarily replaces the screen while its server-side menu stays open.
        if (inventorysense$openingEditor) ci.cancel();
    }

    @Unique private void inventorysense$feedback(Minecraft mc, Slot slot) {
        inventorysense$flashSlot = slot.index;
        inventorysense$flashUntil = System.nanoTime() + 200_000_000L;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.15F, 0.22F));
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void inventorysense$mouseBind(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
                && CraftingChain.takePreview(Minecraft.getInstance(), inventorysense$hover(event.x(), event.y()), event.hasShiftDown())) {
            inventorysense$tookPreview = true;
            cir.setReturnValue(true);
            return;
        }
        if (ClientReservations.SORT.matchesMouse(event) && inventorysense$pressSort(event.x(), event.y(), false)) {
            inventorysense$sortButton = event.button();
            cir.setReturnValue(true);
            return;
        }
        if (ClientReservations.TOGGLE.matchesMouse(event) && inventorysense$press(event.x(), event.y(), false)) {
            inventorysense$consumedButton = event.button();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void inventorysense$release(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (inventorysense$tookPreview && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            inventorysense$tookPreview = false;
            cir.setReturnValue(true);
            return;
        }
        if (inventorysense$sortButton == event.button()) {
            inventorysense$sortButton = -1;
            inventorysense$releaseSort();
            cir.setReturnValue(true);
            return;
        }
        if (inventorysense$consumedButton == event.button()) {
            inventorysense$consumedButton = -1;
            inventorysense$release();
            cir.setReturnValue(true);
        }
    }

    @WrapOperation(method = "mouseReleased", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;canItemQuickReplace(Lnet/minecraft/world/inventory/Slot;Lnet/minecraft/world/item/ItemStack;Z)Z"))
    private boolean inventorysense$bulkSource(Slot candidate, ItemStack stack, boolean allowFull, Operation<Boolean> original,
                                               MouseButtonEvent event) {
        if (menu instanceof InventoryMenu && inventorysense$active(Minecraft.getInstance())) {
            Slot origin = inventorysense$hover(event.x(), event.y());
            var inventory = Minecraft.getInstance().player.getInventory();
            if (Routing.playerSlot(origin, inventory) && (!Routing.playerSlot(candidate, inventory)
                    || net.minecraft.world.entity.player.Inventory.isHotbarSlot(origin.getContainerSlot())
                    != net.minecraft.world.entity.player.Inventory.isHotbarSlot(candidate.getContainerSlot()))) return false;
        }
        return original.call(candidate, stack, allowFull);
    }

    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
        at = @At("HEAD"), cancellable = true)
    private void inventorysense$quickMove(Slot slot, int id, int button, ContainerInput action, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if ((action != ContainerInput.QUICK_MOVE && action != ContainerInput.PICKUP_ALL)
                || !inventorysense$active(mc) || mc.gameMode == null || mc.player.isCreative() || mc.player.isSpectator()) return;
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
            inventorysense$notice = Component.translatable(result == Routing.Result.RESERVED_SPACE
                    ? "inventorysense.withdraw.reserved" : "inventorysense.withdraw.cursor");
            inventorysense$noticeUntil = System.nanoTime() + 1_500_000_000L;
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void inventorysense$withdrawalNotice(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        if (inventorysense$notice == null || System.nanoTime() >= inventorysense$noticeUntil) return;
        var font = Minecraft.getInstance().font;
        int middle = g.guiWidth() / 2;
        int half = font.width(inventorysense$notice) / 2 + 5;
        g.fill(middle - half, 2, middle + half, 7 + font.lineHeight, 0xE0202020);
        g.centeredText(font, inventorysense$notice, middle, 5, 0xFFFFFFFF);
    }

    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void inventorysense$decorate(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        var preview = CraftingChain.ghost(menu, slot);
        if (!preview.isEmpty()) {
            graphics.fakeItem(preview, slot.x, slot.y);
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x668B8B8B);
            graphics.itemDecorations(mc.font, preview, slot.x, slot.y);
            return;
        }
        if (!inventorysense$active(mc)) return;
        boolean playerSlot = Routing.reservableSlot(slot, mc.player.getInventory());
        Reservations ender = EnderChestReservations.forMenu(menu);
        if (!playerSlot && ender == null) return;
        int index = slot.getContainerSlot();
        ItemStack icon = playerSlot ? ClientReservations.store(mc).icon(index) : ender.icon(index);
        int x = slot.x, y = slot.y;
        if (!icon.isEmpty()) {
            ItemStack shown = PickupDisplay.forSlot(inventorysense$view, slot);
            if (shown == null ? !slot.hasItem() : shown.isEmpty()) {
                graphics.fakeItem(icon, x, y);
                graphics.fill(x, y, x + 16, y + 16, 0x998B8B8B);
            }
            graphics.fill(x + 12, y, x + 16, y + 4, 0xFF33413C);
            graphics.fill(x + 13, y + 1, x + 15, y + 3, 0xFFFFD374);
        }
        if (slot.index == inventorysense$flashSlot && System.nanoTime() < inventorysense$flashUntil) {
            graphics.fill(x, y, x + 16, y + 16, 0x80FFE593);
        }
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"))
    private void inventorysense$craftTooltip(GuiGraphicsExtractor graphics, int x, int y, CallbackInfo ci) {
        var lines = CraftingChain.tooltip(menu, hoveredSlot);
        if (!lines.isEmpty()) graphics.setComponentTooltipForNextFrame(Minecraft.getInstance().font, lines, x, y);
    }
}
