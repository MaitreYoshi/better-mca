package com.maitreyoshi.mcavie.mixin;

import net.minecraft.world.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// GameRules.BooleanRule.create n'est pas public : sert aux gamerules booléennes de Better MCA (Fabric et Forge).
@Mixin(GameRules.BooleanRule.class)
public interface BooleanRuleInvoker {
    @Invoker("create")
    static GameRules.Type<GameRules.BooleanRule> mcavie$create(boolean initialValue) {
        throw new AssertionError();
    }
}
