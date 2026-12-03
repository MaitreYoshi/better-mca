package com.maitreyoshi.mcavie.mixin;

import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// GameRules.BooleanValue.create n'est pas public : sert aux gamerules booléennes de Better MCA (Fabric et NeoForge).
@Mixin(GameRules.BooleanValue.class)
public interface BooleanRuleInvoker {
    @Invoker("create")
    static GameRules.Type<GameRules.BooleanValue> mcavie$create(boolean initialValue) {
        throw new AssertionError();
    }
}
