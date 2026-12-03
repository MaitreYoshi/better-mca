package com.maitreyoshi.mcavie.fabric;

import com.maitreyoshi.mcavie.calendar.TimeSpeed;
import com.maitreyoshi.mcavie.calendar.TimeSpeedRule;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.fabricmc.fabric.api.gamerule.v1.rule.EnumRule;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;

final class FabricTimeSpeedRule implements TimeSpeedRule {
    private GameRules.Key<EnumRule<TimeSpeed>> rule;

    @Override
    public void register(TimeSpeed defaultValue, BiConsumer<MinecraftServer, TimeSpeed> onChanged) {
        rule = GameRuleRegistry.register(NAME, GameRules.Category.UPDATES,
                GameRuleFactory.createEnumRule(defaultValue, (server, value) -> onChanged.accept(server, value.get())));
    }

    @Override
    public TimeSpeed get(GameRules rules) {
        return rules.getRule(rule).get();
    }

    @Override
    public void set(GameRules rules, TimeSpeed value, @Nullable MinecraftServer server) {
        rules.getRule(rule).set(value, server);
    }
}
