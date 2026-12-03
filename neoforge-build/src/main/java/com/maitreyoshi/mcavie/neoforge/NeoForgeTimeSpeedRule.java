package com.maitreyoshi.mcavie.neoforge;

import com.maitreyoshi.mcavie.calendar.TimeSpeed;
import com.maitreyoshi.mcavie.calendar.TimeSpeedRule;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;

/** Règle mcaVieTimeSpeed sur NeoForge (même principe que la version Forge 1.20.1). */
final class NeoForgeTimeSpeedRule implements TimeSpeedRule {
    private GameRules.Key<Rule> key;

    @Override
    public void register(TimeSpeed defaultValue, BiConsumer<MinecraftServer, TimeSpeed> onChanged) {
        GameRules.Type<Rule> type = new GameRules.Type<>(StringArgumentType::word, t -> new Rule(t, defaultValue),
                (server, rule) -> onChanged.accept(server, rule.speed), (visitor, k, t) -> {
        });
        key = GameRules.register(NAME, GameRules.Category.MISC, type);
    }

    @Override
    public TimeSpeed get(GameRules rules) {
        return rules.getRule(key).speed;
    }

    @Override
    public void set(GameRules rules, TimeSpeed value, @Nullable MinecraftServer server) {
        Rule rule = rules.getRule(key);
        rule.speed = value;
        rule.notifyChanged(server);
    }

    static final class Rule extends GameRules.Value<Rule> {
        private TimeSpeed speed;

        Rule(GameRules.Type<Rule> type, TimeSpeed speed) {
            super(type);
            this.speed = speed;
        }

        private void parse(String text) {
            for (TimeSpeed value : TimeSpeed.values()) {
                if (value.name().equalsIgnoreCase(text.trim())) {
                    speed = value;
                }
            }
        }

        void notifyChanged(@Nullable MinecraftServer server) {
            onChanged(server);
        }

        @Override
        protected void updateFromArgument(CommandContext<CommandSourceStack> context, String name) {
            parse(StringArgumentType.getString(context, name));
        }

        @Override
        protected void deserialize(String text) {
            parse(text);
        }

        @Override
        public String serialize() {
            return speed.name();
        }

        @Override
        public int getCommandResult() {
            return speed.ordinal();
        }

        @Override
        protected Rule getSelf() {
            return this;
        }

        @Override
        protected Rule copy() {
            return new Rule(type, speed);
        }

        @Override
        public void setFrom(Rule other, @Nullable MinecraftServer server) {
            speed = other.speed;
            onChanged(server);
        }
    }
}
