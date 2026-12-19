package com.maitreyoshi.mcavie.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.function.BiConsumer;

@Mixin(GameRules.IntegerValue.class)
public interface IntRuleInvoker {
    @Invoker("create")
    static GameRules.Type<GameRules.IntegerValue> mcavie$create(int initialValue, BiConsumer<MinecraftServer, GameRules.IntegerValue> changeCallback) {
        throw new AssertionError();
    }
}
