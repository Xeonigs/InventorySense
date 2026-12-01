package test.trace;

import dev.inventorysense.PickupBatch;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PickupBatch.class, remap = false)
abstract class TracePickupBatch {
    @Inject(method = {"route", "routeImmediate", "tickReceipt", "clear"}, at = @At("HEAD"))
    private void before(CallbackInfo ci) { trace("BEFORE " + ci.getId()); }
    @Inject(method = {"route", "routeImmediate", "tickReceipt", "clear"}, at = @At("RETURN"))
    private void after(CallbackInfo ci) { trace("AFTER " + ci.getId()); }
    @Inject(method = "updated", at = @At("RETURN"))
    private void updated(int index, ItemStack before, ItemStack after, CallbackInfo ci) {
        trace("UPDATE " + index + " " + before.getHoverName().getString() + " -> " + after.getHoverName().getString());
    }
    @Unique private void trace(String event) {
        if (!Boolean.getBoolean("inventorysense.tracePickups")) return;
        try {
            var text = new StringBuilder("TRACE BATCH " + event);
            for (var field : PickupBatch.class.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                field.setAccessible(true);
                var value = field.get(this);
                text.append(" ").append(field.getName()).append("=");
                if (value instanceof Object[] array) {
                    for (int i = 0; i < array.length; i++) if (array[i] != null)
                        text.append(i).append(':').append(details(array[i])).append(';');
                } else if (value instanceof Iterable<?> list) {
                    for (var item : list) text.append(details(item)).append(';');
                } else text.append(value);
            }
            System.out.println(text);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    @Unique private static String details(Object value) throws ReflectiveOperationException {
        var text = new StringBuilder("[");
        for (var field : value.getClass().getDeclaredFields()) {
            field.setAccessible(true);
            var item = field.get(value);
            text.append(field.getName()).append(':');
            if (item instanceof ItemStack stack) text.append(stack.getCount()).append(':').append(stack.getHoverName().getString());
            else text.append(item);
            text.append(',');
        }
        return text.append(']').toString();
    }
}
