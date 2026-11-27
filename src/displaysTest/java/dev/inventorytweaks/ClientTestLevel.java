package dev.inventorytweaks;

import net.minecraft.world.level.Level;
import static org.mockito.Mockito.*;

final class ClientTestLevel {
    static void prepare(Level level) { when(level.isClientSide()).thenReturn(true); }
}
