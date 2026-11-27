package verify;

import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.WorldDataConfiguration;

final class TestWorld {
    static GameRules rules(WorldDataConfiguration data) { return new GameRules(data.enabledFeatures()); }
}
