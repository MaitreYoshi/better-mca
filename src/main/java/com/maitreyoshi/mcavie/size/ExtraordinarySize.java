package com.maitreyoshi.mcavie.size;

import com.google.gson.Gson;
import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerLifecycleEvents;
import com.maitreyoshi.mcavie.compat.ServerPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import com.maitreyoshi.mcavie.mixin.BooleanRuleInvoker;
import com.maitreyoshi.mcavie.mixin.PlayerSaveDataSizeAccessor;
import net.conczin.mca.CommonConfig;
import net.conczin.mca.entity.VillagerLike;
import net.conczin.mca.entity.ai.Genetics;
import net.conczin.mca.server.world.data.PlayerSaveData;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameRules;

public final class ExtraordinarySize {
    public static final GameRules.Key<GameRules.BooleanRule> RULE = GameRules.register("betterMcaExtraordinarySizes",
            GameRules.Category.MOBS, BooleanRuleInvoker.mcavie$create(false));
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
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 10 != 0) {
                return;
            }
            boolean on = server.getGameRules().getBoolean(RULE);
            if (serverValue == null || serverValue != on) {
                serverValue = on;
                active = on;
                for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                    send(player, on);
                }
                refresh(server);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                send(handler.player, server.getGameRules().getBoolean(RULE)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            serverValue = null;
            active = false;
        });
        ServerPlayNetworking.registerGlobalReceiver(SET, (server, player, handler, buf, responseSender) -> {
            boolean on = buf.readBoolean();
            server.execute(() -> {
                if (canChange(player)) {
                    server.getGameRules().get(RULE).set(on, server);
                }
            });
        });
    }

    public static boolean canChange(ServerPlayerEntity player) {
        return player.hasPermissionLevel(2) || player.server.isHost(player.getGameProfile());
    }

    private static void send(ServerPlayerEntity player, boolean on) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(on);
        ServerPlayNetworking.send(player, SYNC, buf);
    }

    private static void refresh(MinecraftServer server) {
        for (ServerWorld world : server.getWorlds()) {
            for (Entity entity : world.iterateEntities()) {
                if (entity instanceof ServerPlayerEntity player) {
                    ((PlayerSaveDataSizeAccessor) PlayerSaveData.get(player)).mcavie$setDimensionsScale(null);
                    player.calculateDimensions();
                } else if (entity instanceof VillagerLike<?>) {
                    entity.calculateDimensions();
                }
            }
        }
    }

    public static void refresh(Iterable<Entity> entities) {
        for (Entity entity : entities) {
            if (entity instanceof VillagerLike<?> || entity instanceof PlayerEntity) {
                entity.calculateDimensions();
            }
        }
    }

    public static float scale(float gene) {
        float g = Math.max(0.0f, Math.min(1.0f, gene));
        return g < 0.5f ? logLerp(MIN, 1.0f, g * 2.0f) : logLerp(1.0f, MAX, (g - 0.5f) * 2.0f);
    }

    public static void reroll(VillagerLike<?> villager, Random random) {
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
