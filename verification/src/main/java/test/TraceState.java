package test;

import net.minecraft.world.inventory.AbstractContainerMenu;

public final class TraceState {
    public static String describe(AbstractContainerMenu menu) {
        var text = new StringBuilder("state=" + menu.getStateId() + " cursor=" + menu.getCarried() + " " + menu.getCarried().getHoverName().getString());
        for (var slot : menu.slots) if (slot.hasItem())
            text.append(" | ").append(slot.index).append('=').append(slot.getItem().getCount()).append(':').append(slot.getItem().getHoverName().getString());
        return text.toString();
    }
}
