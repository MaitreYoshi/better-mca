package com.maitreyoshi.mcavie.calendar;

import com.maitreyoshi.mcavie.compat.Registration;
import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRules;
import org.jetbrains.annotations.Nullable;

public final class StartYear {
    public static final int DEFAULT = 1;
    public static final int MAX = 9999;

    public static final GameRule<Integer> RULE = new GameRule<>(GameRuleCategory.MISC, GameRuleType.INT, IntegerArgumentType.integer(DEFAULT, MAX),
            (visitor, rule) -> visitor.visitInteger(rule), Codec.intRange(DEFAULT, MAX), value -> value, DEFAULT, FeatureFlagSet.of());

    private StartYear() {
    }

    static void register() {
        Registration.register(Registries.GAME_RULE, "start_year", () -> RULE, rule -> {
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 == 0) {
                int year = get(server.overworld().getGameRules());
                if (year != WorldCalendar.startYear()) {
                    WorldCalendar.onStartYearChanged(server, year);
                }
            }
        });
    }

    public static int clamp(int year) {
        return Math.max(DEFAULT, Math.min(MAX, year));
    }

    public static int get(GameRules rules) {
        return clamp(rules.get(RULE));
    }

    public static void set(GameRules rules, int year, @Nullable MinecraftServer server) {
        rules.set(RULE, clamp(year), server);
    }
}
