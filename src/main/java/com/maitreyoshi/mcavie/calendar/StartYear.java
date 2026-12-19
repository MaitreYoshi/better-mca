package com.maitreyoshi.mcavie.calendar;

import com.maitreyoshi.mcavie.mixin.IntRuleInvoker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.GameRules;
import org.jetbrains.annotations.Nullable;

public final class StartYear {
    public static final int DEFAULT = 1;
    public static final int MAX = 9999;

    public static final GameRules.Key<GameRules.IntRule> RULE = GameRules.register("betterMcaStartYear",
            GameRules.Category.MISC, IntRuleInvoker.mcavie$create(DEFAULT, StartYear::onChanged));

    private StartYear() {
    }

    static void register() {
    }

    public static int clamp(int year) {
        return Math.max(DEFAULT, Math.min(MAX, year));
    }

    public static int get(GameRules rules) {
        return clamp(rules.getInt(RULE));
    }

    public static void set(GameRules rules, int year, @Nullable MinecraftServer server) {
        rules.get(RULE).set(clamp(year), server);
    }

    private static void onChanged(MinecraftServer server, GameRules.IntRule rule) {
        int year = clamp(rule.get());
        if (year != rule.get()) {
            rule.set(year, server);
            return;
        }
        WorldCalendar.onStartYearChanged(server, year);
    }
}
