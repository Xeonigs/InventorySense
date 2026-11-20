package dev.inventorytweaks.mixin;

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
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenMixin implements ClientReservations.HoverAction {
    @Shadow @Final protected AbstractContainerMenu menu;
    @Invoker("getHoveredSlot") protected abstract Slot inventorytweaks$hover(double x, double y);
    @Unique private int inventorytweaks$flashSlot = -1;
    @Unique private long inventorytweaks$flashUntil;
    @Unique private int inventorytweaks$consumedButton = -1;
    @Unique private ItemStack[] inventorytweaks$view;

    @Inject(method = {"extractSlots", "extractTooltip"}, at = @At("HEAD"))
    private void inventorytweaks$beginDisplay(CallbackInfo ci) { inventorytweaks$view = PickupDisplay.current(); }

    @Inject(method = {"extractSlots", "extractTooltip"}, at = @At("RETURN"))
    private void inventorytweaks$endDisplay(CallbackInfo ci) { inventorytweaks$view = null; }

    @WrapOperation(method = {"extractSlot", "extractTooltip"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack inventorytweaks$displayedStack(Slot slot, Operation<ItemStack> original) {
        ItemStack shown = PickupDisplay.forSlot(inventorytweaks$view, slot);
        return shown == null ? original.call(slot) : shown;
    }

    @WrapOperation(method = "extractTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;hasItem()Z"))
    private boolean inventorytweaks$hasTooltip(Slot slot, Operation<Boolean> original) {
        ItemStack shown = PickupDisplay.forSlot(inventorytweaks$view, slot);
        return shown == null ? original.call(slot) : !shown.isEmpty();
    }

    @Unique private boolean inventorytweaks$active(Minecraft mc) {
        return mc.player != null && mc.player.containerMenu == menu && mc.gui.screen() == (Object)this
            && !(mc.gui.screen() instanceof CreativeModeInventoryScreen) && Routing.supported(menu);
    }

    @Override public boolean inventorytweaks$toggleAt(double x, double y, boolean repeat) {
        Minecraft mc = Minecraft.getInstance();
        if (!inventorytweaks$active(mc)) return false;
        Slot slot = inventorytweaks$hover(x, y);
        if (slot == null) return false;
        boolean playerSlot = Routing.reservableSlot(slot, mc.player.getInventory());
        Reservations ender = EnderChestReservations.forMenu(menu);
        if (!playerSlot && ender == null) return false;
        if (repeat) return true;
        boolean changed = playerSlot ? ClientReservations.store(mc).toggle(slot.getContainerSlot(), slot.getItem())
            : ender.toggle(slot.getContainerSlot(), slot.getItem());
        if (!changed) return false;
        inventorytweaks$flashSlot = slot.index;
        inventorytweaks$flashUntil = System.nanoTime() + 200_000_000L;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.15F, 0.22F));
        return true;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void inventorytweaks$mouseBind(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (ClientReservations.TOGGLE.matchesMouse(event) && inventorytweaks$toggleAt(event.x(), event.y(), false)) {
            inventorytweaks$consumedButton = event.button();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void inventorytweaks$release(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (inventorytweaks$consumedButton == event.button()) {
            inventorytweaks$consumedButton = -1;
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
        at = @At("HEAD"), cancellable = true)
    private void inventorytweaks$quickMove(Slot slot, int id, int button, ContainerInput action, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (action != ContainerInput.QUICK_MOVE || !inventorytweaks$active(mc) || mc.gameMode == null) return;
        if (ArmorReservations.withdraw(mc.player, menu, slot, ClientReservations.store(mc),
                (index, key, input) -> mc.gameMode.handleContainerInput(menu.containerId, index, key, input, mc.player),
                () -> mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND))) {
            ci.cancel();
            return;
        }
        Reservations ender = EnderChestReservations.forMenu(menu);
        if (Routing.transfer(menu, slot, mc.player, ClientReservations.store(mc), ender,
            index -> mc.gameMode.handleContainerInput(menu.containerId, index, 0, ContainerInput.PICKUP, mc.player))) ci.cancel();
    }

    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void inventorytweaks$decorate(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!inventorytweaks$active(mc)) return;
        boolean playerSlot = Routing.reservableSlot(slot, mc.player.getInventory());
        Reservations ender = EnderChestReservations.forMenu(menu);
        if (!playerSlot && ender == null) return;
        int index = slot.getContainerSlot();
        ItemStack icon = playerSlot ? ClientReservations.store(mc).icon(index) : ender.icon(index);
        int x = slot.x, y = slot.y;
        if (!icon.isEmpty()) {
            ItemStack shown = PickupDisplay.forSlot(inventorytweaks$view, slot);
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
}
