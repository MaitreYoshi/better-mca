package com.maitreyoshi.mcavie.life;

import net.minecraft.server.permissions.Permissions;
import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.compat.ServerPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import net.conczin.mca.network.Network;
import net.conczin.mca.registry.EntitiesMCA;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.network.s2c.PlayerDataMessage;
import net.conczin.mca.server.world.data.PlayerSaveData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public final class PlayerAges {
    public static final Identifier SET_AGE = MCAVie.id("set_player_age");
    public static final int DEFAULT_AGE = 25;
    public static final int MAX_AGE = 100;
    public static final String YEARS_KEY = "better_mca:age_years";
    public static final int FINAL_SLEEP_AGE = 80;
    public static final Identifier FINAL_SLEEP_OFFER = MCAVie.id("final_sleep_offer");
    public static final Identifier FINAL_SLEEP = MCAVie.id("final_sleep");
    public static final Identifier ASK_AGE = MCAVie.id("ask_age");
    public static final Identifier MODE = MCAVie.id("generation_mode");
    private static boolean sentMode;
    private static final java.util.Set<UUID> OFFERED = new java.util.HashSet<>();
    private static final java.util.Set<UUID> HINTED = new java.util.HashSet<>();
    private static final java.util.Map<UUID, net.minecraft.network.chat.Component> DEATH_REASONS = new java.util.HashMap<>();

    private static final int ADULT_YEARS = 18;
    private static final int TOLERANCE = 1200;

    private PlayerAges() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(SET_AGE, (server, player, handler, buf, responseSender) -> {
            int years = buf.readVarInt();
            server.execute(() -> {
                if (years >= 0 && years <= MAX_AGE && modeActive(server)) {
                    setAge(player, years);
                    apply(player);
                }
            });
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            HINTED.remove(handler.player.getUUID());
            sendMode(handler.player, modeActive(server));
            apply(handler.player);
        }));
        dev.architectury.event.events.common.CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                net.minecraft.commands.Commands.literal("generation").requires(src -> src.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                        .then(net.minecraft.commands.Commands.literal("on").executes(ctx -> setGeneration(ctx.getSource(), true)))
                        .then(net.minecraft.commands.Commands.literal("off").executes(ctx -> setGeneration(ctx.getSource(), false)))));
        dev.architectury.event.events.common.CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                net.minecraft.commands.Commands.literal("myage")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            int years = years(player);
                            ctx.getSource().sendSuccess(() -> years < 0
                                    ? net.minecraft.network.chat.Component.translatable("command.better_mca.myage.none")
                                    : net.minecraft.network.chat.Component.translatable("command.better_mca.myage.current", years), false);
                            return Math.max(0, years);
                        })
                        .then(net.minecraft.commands.Commands.argument("years", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, MAX_AGE))
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    int years = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "years");
                                    if (!modeActive(player.level().getServer())) {
                                        ctx.getSource().sendFailure(net.minecraft.network.chat.Component.translatable("command.better_mca.myage.off"));
                                        return 0;
                                    }
                                    if (!ctx.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) && years(player) >= 0) {
                                        ctx.getSource().sendFailure(net.minecraft.network.chat.Component.translatable("command.better_mca.myage.already"));
                                        return 0;
                                    }
                                    setAge(player, years);
                                    apply(player);
                                    ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.translatable("command.better_mca.myage.set", years), false);
                                    return 1;
                                })
                                .then(net.minecraft.commands.Commands.argument("targets", net.minecraft.commands.arguments.EntityArgument.players())
                                        .requires(src -> src.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                                        .executes(ctx -> {
                                            if (!modeActive(ctx.getSource().getServer())) {
                                                ctx.getSource().sendFailure(net.minecraft.network.chat.Component.translatable("command.better_mca.myage.off"));
                                                return 0;
                                            }
                                            int years = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "years");
                                            java.util.Collection<ServerPlayer> targets = net.minecraft.commands.arguments.EntityArgument.getPlayers(ctx, "targets");
                                            for (ServerPlayer target : targets) {
                                                setAge(target, years);
                                                apply(target);
                                            }
                                            ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.translatable("command.better_mca.myage.set_others", targets.size(), years), true);
                                            return targets.size();
                                        })))));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 200 == 0) {
                server.getPlayerList().getPlayers().forEach(PlayerAges::apply);
            }
            if (server.getTickCount() % 20 == 0) {
                boolean mode = modeActive(server);
                if (mode != sentMode) {
                    sentMode = mode;
                    server.getPlayerList().getPlayers().forEach(player -> sendMode(player, mode));
                }
                server.getPlayerList().getPlayers().forEach(PlayerAges::hint);
            }
            if (server.getTickCount() % 10 == 0) {
                server.getPlayerList().getPlayers().forEach(PlayerAges::offerFinalSleep);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(FINAL_SLEEP, (server, player, handler, buf, responseSender) ->
                server.execute(() -> {
                    if (player.isSleeping() && canSleepForever(player)) {
                        die(player, "msg.better_mca.final_sleep.death");
                    }
                }));
    }

    public static boolean modeActive(MinecraftServer server) {
        return server.overworld().getGameRules().get(Rebirth.RULE);
    }

    private static void sendMode(ServerPlayer player, boolean active) {
        var buf = com.maitreyoshi.mcavie.compat.PacketByteBufs.create();
        buf.writeBoolean(active);
        ServerPlayNetworking.send(player, MODE, buf);
    }

    public static void setAge(ServerPlayer player, int years) {
        ServerLevel world = player.level();
        long now = WorldCalendar.exactCalendarDay(world);
        LocalDate born = WorldCalendar.dateOfCalendarDay(now).minusYears(years).minusMonths(6);
        long exact = ChronoUnit.DAYS.between(WorldCalendar.dateOfCalendarDay(0), born);
        LifeRegistry.get(world.getServer()).recordBirth(player.getUUID(), WorldCalendar.gameDayOf(exact), exact);
    }

    public static void ensureBirth(ServerPlayer player) {
        if (LifeRegistry.get(player.level().getServer()).getBirthDay(player.getUUID()) == null) {
            setAge(player, DEFAULT_AGE);
        }
    }

    public static void copyBirth(MinecraftServer server, UUID from, UUID to) {
        LifeRegistry life = LifeRegistry.get(server);
        Long birth = life.getBirthDay(from);
        if (birth == null) {
            return;
        }
        Long exact = life.exactBirth(from);
        if (exact != null) {
            life.recordBirth(to, birth, exact);
        } else {
            life.setBirthDay(to, birth);
        }
    }

    public static void apply(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return;
        }
        Long birth = LifeRegistry.get(server).getBirthDay(player.getUUID());
        if (birth == null) {
            return;
        }
        ServerLevel world = player.level();
        int years = modeActive(server) ? LifeCycle.ageInYears(birth, WorldCalendar.now(world).dayIndex()) : DEFAULT_AGE;
        if (years >= Wellbeing.MAX_AGE && player.isAlive() && Rebirth.possible(player)) {
            die(player, "msg.better_mca.old_age.death");
            return;
        }
        PlayerSaveData data = PlayerSaveData.get(player);
        if (!data.isEntityDataSet() || data.getEntityData() == null) {
            return;
        }
        com.maitreyoshi.mcavie.aging.Aging.applyAttributes(player, years);
        int target = breedingAgeFor(years);
        CompoundTag look = data.getEntityData().copy();
        VillagerEntityMCA body = EntitiesMCA.MALE_VILLAGER.create(world, net.minecraft.world.entity.EntitySpawnReason.LOAD);
        if (body == null) {
            return;
        }
        body.readAdditionalSaveData(com.maitreyoshi.mcavie.compat.Nbt.input(look, world.registryAccess()));
        int current = body.getAge();
        boolean sameYears = look.contains(YEARS_KEY) && look.getIntOr(YEARS_KEY, 0) == years;
        if (sameYears && (current == target || (target < 0 && Math.abs(current - target) <= TOLERANCE && body.getAgeState() == net.conczin.mca.entity.ai.relationship.AgeState.byCurrentAge(target)))) {
            return;
        }
        body.setAge(target);
        net.minecraft.world.level.storage.TagValueOutput output = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                net.minecraft.util.ProblemReporter.DISCARDING, world.registryAccess());
        body.addAdditionalSaveData(output);
        CompoundTag written = output.buildResult();
        written.remove("Inventory");
        written.getCompound("MCAData").ifPresent(mca -> mca.remove("Inventory"));
        look.merge(written);
        look.putInt(YEARS_KEY, years);
        data.setEntityData(look);
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            Network.sendToPlayer(new PlayerDataMessage(player.getUUID(), look), other);
        }
    }

    public static int breedingAgeFor(int years) {
        return years >= ADULT_YEARS ? 0 : LifeCycle.targetBreedingAge(Math.max(2.5, years + 0.5));
    }

    public static net.minecraft.network.chat.Component deathScreenReason(ServerPlayer player) {
        return DEATH_REASONS.get(player.getUUID());
    }

    public static int years(ServerPlayer player) {
        Long birth = LifeRegistry.get(player.level().getServer()).getBirthDay(player.getUUID());
        return birth == null ? -1 : LifeCycle.ageInYears(birth, WorldCalendar.now(player.level()).dayIndex());
    }

    private static boolean canSleepForever(ServerPlayer player) {
        return Rebirth.possible(player) && years(player) >= FINAL_SLEEP_AGE;
    }

    private static void offerFinalSleep(ServerPlayer player) {
        boolean can = player.isSleeping() && canSleepForever(player);
        if (can && OFFERED.add(player.getUUID())) {
            ServerPlayNetworking.send(player, FINAL_SLEEP_OFFER, com.maitreyoshi.mcavie.compat.PacketByteBufs.create());
        } else if (!can) {
            OFFERED.remove(player.getUUID());
        }
    }

    private static void die(ServerPlayer player, String message) {
        OFFERED.remove(player.getUUID());
        player.level().getServer().getPlayerList().broadcastSystemMessage(net.minecraft.network.chat.Component.translatable(message, player.getDisplayName()), false);
        if (player.isSleeping()) {
            player.stopSleeping();
        }
        boolean shown = player.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SHOW_DEATH_MESSAGES);
        player.level().getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SHOW_DEATH_MESSAGES, false, player.level().getServer());
        DEATH_REASONS.put(player.getUUID(), net.minecraft.network.chat.Component.translatable("death.better_mca.old_age", Math.max(0, years(player))));
        try {
            player.hurtServer(player.level(), player.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
        } finally {
            DEATH_REASONS.remove(player.getUUID());
            player.level().getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SHOW_DEATH_MESSAGES, shown, player.level().getServer());
        }
    }

    private static void hint(ServerPlayer player) {
        if (!player.isAlive() || !Rebirth.possible(player) || years(player) >= 0 || !HINTED.add(player.getUUID())) {
            return;
        }
        ServerPlayNetworking.send(player, ASK_AGE, com.maitreyoshi.mcavie.compat.PacketByteBufs.create());
    }

    public static int setGeneration(net.minecraft.commands.CommandSourceStack source, boolean on) {
        MinecraftServer server = source.getServer();
        server.overworld().getGameRules().set(Rebirth.RULE, on, server);
        HINTED.clear();
        if (on) {
            server.getPlayerList().getPlayers().forEach(PlayerAges::hint);
        }
        source.sendSuccess(() -> net.minecraft.network.chat.Component.translatable(on ? "command.better_mca.generation.on" : "command.better_mca.generation.off"), true);
        return 1;
    }
}
