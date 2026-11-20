package dev.starter.firstmod;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class FirstMod implements ModInitializer {
    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
            dispatcher.register(Commands.literal("firstmod").executes(context -> {
                context.getSource().sendSuccess(() -> Component.literal("Hello from First Fabric Mod!"), false);
                return Command.SINGLE_SUCCESS;
            }));
        });
    }
}
