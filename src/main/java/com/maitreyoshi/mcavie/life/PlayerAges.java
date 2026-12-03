package com.maitreyoshi.mcavie.life;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.compat.ServerPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import net.conczin.mca.cobalt.network.NetworkHandler;
import net.conczin.mca.entity.EntitiesMCA;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.network.s2c.PlayerDataMessage;
import net.conczin.mca.server.world.data.PlayerSaveData;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Âge des joueurs : date de naissance choisie dans l'écran Destin de MCA (ou héritée du corps à la renaissance).
 * Un joueur jeune a l'apparence MCA d'un enfant et grandit avec le calendrier.
 */
public final class PlayerAges {
    public static final Identifier SET_AGE = MCAVie.id("set_player_age");
    /** Âge donné à un joueur qui n'en a jamais choisi, au moment où il en faut un (renaissance). */
    public static final int DEFAULT_AGE = 25;
    public static final int MAX_AGE = 100;
    /** Âge du joueur dans ses données MCA, lu côté client pour les cheveux blancs et la canne. */
    public static final String YEARS_KEY = "mca_vie:age_years";
    /** Âge à partir duquel on peut s'endormir pour la dernière fois (mode génération). */
    public static final int FINAL_SLEEP_AGE = 80;
    public static final Identifier FINAL_SLEEP_OFFER = MCAVie.id("final_sleep_offer");
    public static final Identifier FINAL_SLEEP = MCAVie.id("final_sleep");
    /** Ouvre chez le client la fenêtre « Quel âge as-tu ? ». */
    public static final Identifier ASK_AGE = MCAVie.id("ask_age");
    /** Indique au client si le mode génération est actif (case Âge de l'écran Destin). */
    public static final Identifier MODE = MCAVie.id("generation_mode");
    private static boolean sentMode;
    private static final java.util.Set<UUID> OFFERED = new java.util.HashSet<>();
    private static final java.util.Set<UUID> HINTED = new java.util.HashSet<>();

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
            HINTED.remove(handler.player.getUuid());
            sendMode(handler.player, modeActive(server));
            apply(handler.player);
        }));
        dev.architectury.event.events.common.CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                net.minecraft.server.command.CommandManager.literal("generation").requires(src -> src.hasPermissionLevel(2))
                        .then(net.minecraft.server.command.CommandManager.literal("on").executes(ctx -> setGeneration(ctx.getSource(), true)))
                        .then(net.minecraft.server.command.CommandManager.literal("off").executes(ctx -> setGeneration(ctx.getSource(), false)))));
        dev.architectury.event.events.common.CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                net.minecraft.server.command.CommandManager.literal("myage")
                        .executes(ctx -> {
                            ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                            int years = years(player);
                            ctx.getSource().sendFeedback(() -> years < 0
                                    ? net.minecraft.text.Text.translatable("command.mca_vie.myage.none")
                                    : net.minecraft.text.Text.translatable("command.mca_vie.myage.current", years), false);
                            return Math.max(0, years);
                        })
                        .then(net.minecraft.server.command.CommandManager.argument("years", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, MAX_AGE))
                                .executes(ctx -> {
                                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                                    int years = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "years");
                                    if (!modeActive(player.getServer())) {
                                        ctx.getSource().sendError(net.minecraft.text.Text.translatable("command.mca_vie.myage.off"));
                                        return 0;
                                    }
                                    // sans être opérateur : une seule fois, tant qu'aucun âge n'est enregistré
                                    if (!ctx.getSource().hasPermissionLevel(2) && years(player) >= 0) {
                                        ctx.getSource().sendError(net.minecraft.text.Text.translatable("command.mca_vie.myage.already"));
                                        return 0;
                                    }
                                    setAge(player, years);
                                    apply(player);
                                    ctx.getSource().sendFeedback(() -> net.minecraft.text.Text.translatable("command.mca_vie.myage.set", years), false);
                                    return 1;
                                })
                                .then(net.minecraft.server.command.CommandManager.argument("targets", net.minecraft.command.argument.EntityArgumentType.players())
                                        .requires(src -> src.hasPermissionLevel(2))
                                        .executes(ctx -> {
                                            if (!modeActive(ctx.getSource().getServer())) {
                                                ctx.getSource().sendError(net.minecraft.text.Text.translatable("command.mca_vie.myage.off"));
                                                return 0;
                                            }
                                            int years = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "years");
                                            java.util.Collection<ServerPlayerEntity> targets = net.minecraft.command.argument.EntityArgumentType.getPlayers(ctx, "targets");
                                            for (ServerPlayerEntity target : targets) {
                                                setAge(target, years);
                                                apply(target);
                                            }
                                            ctx.getSource().sendFeedback(() -> net.minecraft.text.Text.translatable("command.mca_vie.myage.set_others", targets.size(), years), true);
                                            return targets.size();
                                        })))));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 200 == 0) {
                server.getPlayerManager().getPlayerList().forEach(PlayerAges::apply);
            }
            if (server.getTicks() % 20 == 0) {
                boolean mode = modeActive(server);
                if (mode != sentMode) {
                    sentMode = mode;
                    server.getPlayerManager().getPlayerList().forEach(player -> sendMode(player, mode));
                }
                server.getPlayerManager().getPlayerList().forEach(PlayerAges::hint);
            }
            if (server.getTicks() % 10 == 0) {
                server.getPlayerManager().getPlayerList().forEach(PlayerAges::offerFinalSleep);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(FINAL_SLEEP, (server, player, handler, buf, responseSender) ->
                server.execute(() -> {
                    if (player.isSleeping() && canSleepForever(player)) {
                        die(player, "msg.mca_vie.final_sleep.death");
                    }
                }));
    }

    /** Pas d'âge de joueur hors mode génération : il réapparaîtrait sans fin en vieillissant. */
    public static boolean modeActive(MinecraftServer server) {
        return server.getGameRules().getBoolean(Rebirth.RULE);
    }

    private static void sendMode(ServerPlayerEntity player, boolean active) {
        var buf = com.maitreyoshi.mcavie.compat.PacketByteBufs.create();
        buf.writeBoolean(active);
        ServerPlayNetworking.send(player, MODE, buf);
    }

    public static void setAge(ServerPlayerEntity player, int years) {
        ServerWorld world = player.getServerWorld();
        // comme pour les PNJ : anniversaire au milieu de l'année d'âge
        long now = WorldCalendar.exactCalendarDay(world);
        LocalDate born = WorldCalendar.dateOfCalendarDay(now).minusYears(years).minusMonths(6);
        long exact = ChronoUnit.DAYS.between(WorldCalendar.dateOfCalendarDay(0), born);
        LifeRegistry.get(world.getServer()).recordBirth(player.getUuid(), WorldCalendar.gameDayOf(exact), exact);
    }

    /** Date de naissance du joueur, créée avec l'âge par défaut s'il n'en a pas. */
    public static void ensureBirth(ServerPlayerEntity player) {
        if (LifeRegistry.get(player.getServer()).getBirthDay(player.getUuid()) == null) {
            setAge(player, DEFAULT_AGE);
        }
    }

    /** Copie la naissance d'une personne vers une autre (renaissance : corps → joueur, joueur → ancienne vie). */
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

    /** Met l'apparence MCA du joueur au stade de son âge (bébé, enfant, ado, adulte). */
    public static void apply(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        Long birth = LifeRegistry.get(server).getBirthDay(player.getUuid());
        PlayerSaveData data = PlayerSaveData.get(player);
        if (birth == null || !data.isEntityDataSet() || data.getEntityData() == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        // mode désactivé : l'âge enregistré reste gardé mais le corps est celui d'un adulte ordinaire
        int years = modeActive(server) ? LifeCycle.ageInYears(birth, WorldCalendar.now(world).dayIndex()) : DEFAULT_AGE;
        com.maitreyoshi.mcavie.aging.Aging.applyAttributes(player, years);
        if (years >= Wellbeing.MAX_AGE && player.isAlive() && Rebirth.possible(player)) {
            die(player, "msg.mca_vie.old_age.death");
            return;
        }
        // jamais au stade bébé : MCA dessine les bébés couchés, les jambes passaient dans le sol
        int target = breedingAgeFor(years);
        NbtCompound look = data.getEntityData().copy();
        VillagerEntityMCA body = EntitiesMCA.MALE_VILLAGER.get().create(world);
        if (body == null) {
            return;
        }
        body.readCustomDataFromNbt(look);
        int current = body.getBreedingAge();
        boolean sameYears = look.contains(YEARS_KEY) && look.getInt(YEARS_KEY) == years;
        if (sameYears && (current == target || (target < 0 && Math.abs(current - target) <= TOLERANCE && body.getAgeState() == net.conczin.mca.entity.ai.relationship.AgeState.byCurrentAge(target)))) {
            return;
        }
        body.setBreedingAge(target);
        NbtCompound written = new NbtCompound();
        body.writeCustomDataToNbt(written);
        written.remove("Inventory");
        look.copyFrom(written);
        look.putInt(YEARS_KEY, years);
        data.setEntityData(look);
        for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
            NetworkHandler.sendToPlayer(new PlayerDataMessage(player.getUuid(), look), other);
        }
    }

    /** Âge MCA du corps pour un âge en années (jamais bébé : MCA les dessine couchés). */
    public static int breedingAgeFor(int years) {
        return years >= ADULT_YEARS ? 0 : LifeCycle.targetBreedingAge(Math.max(2.5, years + 0.5));
    }

    public static int years(ServerPlayerEntity player) {
        Long birth = LifeRegistry.get(player.getServer()).getBirthDay(player.getUuid());
        return birth == null ? -1 : LifeCycle.ageInYears(birth, WorldCalendar.now(player.getServerWorld()).dayIndex());
    }

    private static boolean canSleepForever(ServerPlayerEntity player) {
        return Rebirth.possible(player) && years(player) >= FINAL_SLEEP_AGE;
    }

    /** Couché dans son lit et assez âgé : le client affiche « S'endormir pour la dernière fois ». */
    private static void offerFinalSleep(ServerPlayerEntity player) {
        boolean can = player.isSleeping() && canSleepForever(player);
        if (can && OFFERED.add(player.getUuid())) {
            ServerPlayNetworking.send(player, FINAL_SLEEP_OFFER, com.maitreyoshi.mcavie.compat.PacketByteBufs.create());
        } else if (!can) {
            OFFERED.remove(player.getUuid());
        }
    }

    /** Mort paisible (sommeil, grand âge) : la renaissance suit comme pour toute mort. */
    private static void die(ServerPlayerEntity player, String message) {
        OFFERED.remove(player.getUuid());
        player.getServer().getPlayerManager().broadcast(net.minecraft.text.Text.translatable(message, player.getDisplayName()), false);
        if (player.isSleeping()) {
            player.wakeUp();
        }
        boolean shown = player.getServerWorld().getGameRules().getBoolean(net.minecraft.world.GameRules.SHOW_DEATH_MESSAGES);
        player.getServerWorld().getGameRules().get(net.minecraft.world.GameRules.SHOW_DEATH_MESSAGES).set(false, player.getServer());
        try {
            player.damage(player.getDamageSources().outOfWorld(), Float.MAX_VALUE);
        } finally {
            player.getServerWorld().getGameRules().get(net.minecraft.world.GameRules.SHOW_DEATH_MESSAGES).set(shown, player.getServer());
        }
    }

    /** Mode génération activé (création du monde, /generation ou /gamerule) : demande son âge à qui n'en a pas. */
    private static void hint(ServerPlayerEntity player) {
        if (!player.isAlive() || !Rebirth.possible(player) || years(player) >= 0 || !HINTED.add(player.getUuid())) {
            return;
        }
        ServerPlayNetworking.send(player, ASK_AGE, com.maitreyoshi.mcavie.compat.PacketByteBufs.create());
    }

    /** /generation on|off : active le mode et demande tout de suite leur âge aux joueurs connectés. */
    public static int setGeneration(net.minecraft.server.command.ServerCommandSource source, boolean on) {
        MinecraftServer server = source.getServer();
        server.getGameRules().get(Rebirth.RULE).set(on, server);
        HINTED.clear();
        if (on) {
            server.getPlayerManager().getPlayerList().forEach(PlayerAges::hint);
        }
        source.sendFeedback(() -> net.minecraft.text.Text.translatable(on ? "command.mca_vie.generation.on" : "command.mca_vie.generation.off"), true);
        return 1;
    }
}
