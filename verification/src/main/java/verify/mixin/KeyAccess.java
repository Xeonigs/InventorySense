package verify.mixin;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(KeyboardHandler.class)
public interface KeyAccess {
    @Invoker("keyPress") void verifyKey(long window, int key, int scancode, int action, int modifiers);
}
