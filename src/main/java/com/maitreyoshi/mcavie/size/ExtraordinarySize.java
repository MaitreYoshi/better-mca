package com.maitreyoshi.mcavie.size;

import com.google.gson.Gson;
import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerLifecycleEvents;
import com.maitreyoshi.mcavie.compat.ServerPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import com.maitreyoshi.mcavie.mixin.PlayerSaveDataSizeAccessor;
import net.conczin.mca.CommonConfig;
import net.conczin.mca.entity.VillagerLike;
import net.conczin.mca.entity.ai.Genetics;
import net.conczin.mca.server.world.data.PlayerSaveData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.flag.FeatureFlagSet;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.serialization.Codec;

public final class ExtraordinarySize {
    public static final GameRule<Boolean> RULE = new GameRule<>(GameRuleCategory.MOBS, GameRuleType.BOOL, BoolArgumentType.bool(),
            (visitor, rule) -> visitor.visitBoolean(rule), Codec.BOOL, value -> value ? 1 : 0, false, FeatureFlagSet.of());
    public static final Identifier SYNC = MCAVie.id("extraordinary_sizes");
    public static final Identifier SET = MCAVie.id("extraordinary_sizes_set");

    private static final float MIN = 0.2f;
    private static final float MAX = 4.0f;
    private static final Gson GSON = new Gson();

    private static volatile boolean active;
    private static Boolean serverValue;
    private static CommonConfig patchedFrom;
    private static CommonConfig patched;

    private ExtraordinarySize() {
    }

    public static boolean active() {
        return active;
    }

    public static void setActive(boolean on) {
        active = on;
    }

    public static void register() {
        com.maitreyoshi.mcavie.compat.Registration.register(net.minecraft.core.registries.Registries.GAME_RULE, "extraordinary_sizes", () -> RULE, rule -> {
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) {
                return;
            }
            boolean on = server.overworld().getGameRules().get(RULE);
            if (serverValue == null || serverValue != on) {
                serverValue = on;
                active = on;
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    send(player, on);
                }
                refresh(server);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                send(handler.player, server.overworld().getGameRules().get(RULE)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            serverValue = null;
            active = false;
        });
        ServerPlayNetworking.registerGlobalReceiver(SET, (server, player, handler, buf, responseSender) -> {
            boolean on = buf.readBoolean();
            server.execute(() -> {
                if (canChange(player)) {
                    server.overworld().getGameRules().set(RULE, on, server);
                }
            });
        });
    }

    public static boolean canChange(ServerPlayer player) {
        return player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER) || player.level().getServer().isSingleplayerOwner(player.nameAndId());
    }

    private static void send(ServerPlayer player, boolean on) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(on);
        ServerPlayNetworking.send(player, SYNC, buf);
    }

    private static void refresh(MinecraftServer server) {
        for (ServerLevel world : server.getAllLevels()) {
            for (Entity entity : world.getAllEntities()) {
                if (entity instanceof ServerPlayer player) {
                    ((PlayerSaveDataSizeAccessor) PlayerSaveData.get(player)).mcavie$setDimensionsScale(null);
                    player.refreshDimensions();
                } else if (entity instanceof VillagerLike<?>) {
                    entity.refreshDimensions();
                }
            }
        }
    }

    public static void refresh(Iterable<Entity> entities) {
        for (Entity entity : entities) {
            if (entity instanceof VillagerLike<?> || entity instanceof Player) {
                entity.refreshDimensions();
            }
        }
    }

    public static float scale(float gene) {
        float g = Math.max(0.0f, Math.min(1.0f, gene));
        return g < 0.5f ? logLerp(MIN, 1.0f, g * 2.0f) : logLerp(1.0f, MAX, (g - 0.5f) * 2.0f);
    }

    public static void reroll(VillagerLike<?> villager, RandomSource random) {
        villager.getGenetics().setGene(Genetics.SIZE, random.nextFloat());
        villager.getGenetics().setGene(Genetics.WIDTH, random.nextFloat());
    }

    private static float logLerp(float min, float max, float t) {
        return (float) (min * Math.pow(max / min, t));
    }

    public static synchronized CommonConfig withPlayerHitbox(CommonConfig config) {
        if (config.scalePlayerHitboxWithSizeAndWidth) {
            return config;
        }
        if (patched == null || patchedFrom != config) {
            CommonConfig copy = GSON.fromJson(GSON.toJson(config), CommonConfig.class);
            copy.scalePlayerHitboxWithSizeAndWidth = true;
            patched = copy;
            patchedFrom = config;
        }
        return patched;
    }
}
