package com.maitreyoshi.mcavie.selftest;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.SurnameRegistry;
import com.maitreyoshi.mcavie.SurnameText;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.life.LifeRegistry;
import com.maitreyoshi.mcavie.village.BuildingQuality;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.VillagerFactory;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.conczin.mca.server.world.data.Building;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.SpawnReason;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/**
 * Selftest en jeu, lancé seulement avec {@code gradlew runSelftest} (propriété {@code bettermca.selftest}).
 * Résultat dans {@code run-selftest/selftest.txt}, puis le serveur s'arrête.
 */
public final class SelfTest {
    private static final List<String> OUT = new ArrayList<>();
    private static int fails;
    private static int checks;
    private static boolean started;

    private SelfTest() {
    }

    public static boolean enabled() {
        return Boolean.getBoolean("bettermca.selftest");
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!started && server.getTicks() > 100) {
                started = true;
                try {
                    run(server);
                } catch (Throwable t) {
                    log("CRASH " + t);
                    for (StackTraceElement e : t.getStackTrace()) {
                        log("   at " + e);
                    }
                    fails++;
                }
                log("FINI : " + checks + " contrôle(s), " + fails + " échec(s)");
                try {
                    Files.write(Path.of("selftest.txt"), OUT, StandardCharsets.UTF_8);
                } catch (Exception ignored) {
                }
                server.stop(false);
            }
        });
    }

    private static void log(String line) {
        OUT.add(line);
        System.out.println("[SELFTEST] " + line);
    }

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            fails++;
        }
        log((ok ? "OK    " : "ÉCHEC ") + what);
    }

    /** Charge chaque classe visée par nos mixins : une accroche qui ne correspond plus à MCA échoue ici, pas en pleine partie. */
    public static void mixinPhase() {
        java.util.Set<String> targets = new java.util.TreeSet<>();
        ClassLoader loader = SelfTest.class.getClassLoader();
        try (var in = loader.getResourceAsStream("mca_vie.mixins.json")) {
            var json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            boolean client = net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT;
            for (String side : client ? List.of("mixins", "client") : List.of("mixins")) {
                for (var name : json.getAsJsonArray(side)) {
                    String path = (json.get("package").getAsString() + "." + name.getAsString()).replace('.', '/') + ".class";
                    try (var bytes = loader.getResourceAsStream(path)) {
                        var node = new org.objectweb.asm.tree.ClassNode();
                        new org.objectweb.asm.ClassReader(bytes).accept(node, org.objectweb.asm.ClassReader.SKIP_CODE);
                        for (var annotation : node.invisibleAnnotations) {
                            if (!annotation.desc.endsWith("/Mixin;")) {
                                continue;
                            }
                            for (int i = 0; i < annotation.values.size(); i += 2) {
                                if (annotation.values.get(i + 1) instanceof List<?> list) {
                                    list.forEach(t -> targets.add(t instanceof org.objectweb.asm.Type type ? type.getClassName() : t.toString().replace('/', '.')));
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            check(false, "lecture des mixins : " + e);
        }
        check(targets.size() > 10, "cibles de mixins trouvées : " + targets.size());
        for (String target : targets) {
            String error = null;
            try {
                Class.forName(target, false, loader);
            } catch (Throwable t) {
                Throwable cause = t;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                error = cause.toString();
            }
            check(error == null, "mixins de " + target + (error == null ? "" : " : " + error));
        }
    }

    private static void run(MinecraftServer server) {
        ServerWorld world = server.getOverworld();
        log("== Mixins");
        mixinPhase();
        log("== Textes");
        langPhase();
        log("== Noms de famille");
        surnamePhase(server);
        log("== Calendrier");
        calendarPhase(world);
        log("== Contenu enregistré");
        registryPhase(server);
        log("== File d'apparition MCA");
        net.conczin.mca.server.SpawnQueue.getInstance().convert(net.minecraft.entity.EntityType.VILLAGER.create(world));
        boolean queued = !((com.maitreyoshi.mcavie.mixin.SpawnQueueAccessor) net.conczin.mca.server.SpawnQueue.getInstance()).mcavie$villagers().isEmpty();
        WorldCalendar.clearSpawnQueue();
        check(queued && ((com.maitreyoshi.mcavie.mixin.SpawnQueueAccessor) net.conczin.mca.server.SpawnQueue.getInstance()).mcavie$villagers().isEmpty(),
                "file vidée entre deux mondes");
        log("== Villageois MCA");
        villagerPhase(server, world);
        log("== Fenêtres des bâtiments");
        windowPhase(world);
        log("== Âges (vitesse « 1 jour = 1 mois »)");
        agePhase(server, world);
    }

    /**
     * L'âge ne doit bouger qu'avec le temps : /age set et /age birth gardent leur date exacte, l'âge du corps
     * (croissance, vieillesse) suit l'âge affiché, la réparation des familles au démarrage n'y touche pas,
     * une mort enregistrée avant la naissance ne rend pas l'âge négatif.
     */
    private static void agePhase(MinecraftServer server, ServerWorld world) {
        var speedRule = WorldCalendar.TIME_SPEED;
        com.maitreyoshi.mcavie.calendar.TimeSpeed previous = speedRule.get(world.getGameRules());
        speedRule.set(world.getGameRules(), com.maitreyoshi.mcavie.calendar.TimeSpeed.MONTH, server);
        long startTime = world.getTimeOfDay();
        BlockPos spawn = world.getSpawnPos();
        VillagerEntityMCA child = VillagerFactory.newVillager(world).withName("Agetest").withPosition(spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5).spawn(SpawnReason.COMMAND);
        if (child == null) {
            check(false, "villageois de test des âges créé");
            return;
        }
        try {
            java.util.UUID id = child.getUuid();
            LifeRegistry life = LifeRegistry.get(server);
            com.maitreyoshi.mcavie.life.LifeCycle.update(child);

            check(com.maitreyoshi.mcavie.life.LifeCycle.setAge(child, world, 3), "/age set 3 accepté");
            Long exact = life.exactBirth(id);
            check(life.hasRecordedBirth(id), "/age set garde une date de naissance exacte");
            check(Integer.valueOf(3).equals(com.maitreyoshi.mcavie.life.LifeCycle.displayedAge(world, id)), "/age set 3 : âge affiché "
                    + com.maitreyoshi.mcavie.life.LifeCycle.displayedAge(world, id));
            check(Aging.years(child) == 3, "/age set 3 : âge du corps " + Aging.years(child));
            for (int i = 0; i < 5; i++) {
                com.maitreyoshi.mcavie.life.LifeCycle.update(child);
            }
            com.maitreyoshi.mcavie.life.FamilyAges.repair(world);
            check(java.util.Objects.equals(exact, life.exactBirth(id)), "/age set : naissance inchangée après mises à jour et réparation ("
                    + exact + " -> " + life.exactBirth(id) + ")");

            // /age birth 15 6 3 : même enregistrement que la commande
            long born = WorldCalendar.calendarDayOfDisplayDate(3, 6, 15);
            world.setTimeOfDay(startTime);
            long now = WorldCalendar.exactCalendarDay(world);
            long target = born + 6 * 366;
            long ticks = world.getTimeOfDay();
            while (WorldCalendar.exactCalendarDay(world) < target) {
                ticks += WorldCalendar.TICKS_PER_DAY;
                world.setTimeOfDay(ticks);
            }
            life.forceBirth(id, WorldCalendar.gameDayOf(born), born);
            int expected = com.maitreyoshi.mcavie.life.LifeCycle.yearsBetweenCalendarDays(born, WorldCalendar.exactCalendarDay(world));
            for (int i = 0; i < 5; i++) {
                com.maitreyoshi.mcavie.life.LifeCycle.update(child);
            }
            com.maitreyoshi.mcavie.life.FamilyAges.repair(world);
            check(Long.valueOf(born).equals(life.exactBirth(id)), "/age birth 15/6/3 : naissance inchangée (" + life.exactBirth(id) + ", attendu " + born + ")");
            check(Integer.valueOf(expected).equals(com.maitreyoshi.mcavie.life.LifeCycle.displayedAge(world, id)) && expected >= 6,
                    "/age birth 15/6/3 : âge affiché " + com.maitreyoshi.mcavie.life.LifeCycle.displayedAge(world, id) + ", attendu " + expected
                            + " (an " + WorldCalendar.displayYearOfCalendarDay(WorldCalendar.exactCalendarDay(world)) + ")");
            check(Aging.years(child) == expected, "/age birth 15/6/3 : âge du corps " + Aging.years(child) + ", attendu " + expected);

            // le temps passe : 12 jours de jeu = 1 an environ, l'âge suit le calendrier et rien d'autre
            for (int i = 0; i < 12; i++) {
                ticks += WorldCalendar.TICKS_PER_DAY;
                world.setTimeOfDay(ticks);
                com.maitreyoshi.mcavie.life.LifeCycle.update(child);
            }
            int later = com.maitreyoshi.mcavie.life.LifeCycle.yearsBetweenCalendarDays(born, WorldCalendar.exactCalendarDay(world));
            check(Long.valueOf(born).equals(life.exactBirth(id)) && Aging.years(child) == later && later >= expected,
                    "un an plus tard : âge du corps " + Aging.years(child) + ", attendu " + later + ", naissance " + life.exactBirth(id));

            // mort enregistrée avant la naissance (fiche réutilisée) puis retour à la vie : pas d'âge négatif
            life.recordDeath(id, WorldCalendar.gameDayOf(born - 3 * 365), born - 3 * 365);
            com.maitreyoshi.mcavie.life.LifeCycle.update(child);
            Integer body = com.maitreyoshi.mcavie.life.LifeCycle.bodyAge(world, id);
            check(body != null && body == later && Aging.years(child) == later, "mort avant la naissance : âge du corps " + body
                    + " / " + Aging.years(child) + ", attendu " + later);
        } finally {
            child.discard();
            world.setTimeOfDay(startTime);
            speedRule.set(world.getGameRules(), previous, server);
        }
    }

    private static void langPhase() {
        JsonObject fr = lang("fr_fr");
        JsonObject en = lang("en_us");
        check(fr != null && en != null, "fichiers de langue FR et EN lisibles");
        if (fr == null || en == null) {
            return;
        }
        Set<String> missingEn = new HashSet<>(fr.keySet());
        missingEn.removeAll(en.keySet());
        Set<String> missingFr = new HashSet<>(en.keySet());
        missingFr.removeAll(fr.keySet());
        check(missingEn.isEmpty(), "toutes les clés FR existent en EN" + sample(missingEn));
        check(missingFr.isEmpty(), "toutes les clés EN existent en FR" + sample(missingFr));
    }

    private static String sample(Set<String> keys) {
        return keys.isEmpty() ? "" : " (" + keys.size() + " manquantes, ex. " + keys.stream().sorted().limit(5).toList() + ")";
    }

    private static JsonObject lang(String code) {
        try (InputStream in = MCAVie.class.getResourceAsStream("/assets/mca_vie/lang/" + code + ".json")) {
            return in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            log("lecture " + code + " : " + e);
            return null;
        }
    }

    private static void surnamePhase(MinecraftServer server) {
        check("DUPONT".equals(SurnameText.upper("Dupont")), "nom de famille en majuscules");
        check("JEAN DUPONT".equals(SurnameText.sanitize("  jean§ /dupont ")) || "JEAN DUPONT".equals(SurnameText.sanitize("jean  dupont")),
                "nettoyage du nom : " + SurnameText.sanitize("  jean§ /dupont "));
        check("Marie DUPONT".equals(SurnameText.withSurname("Marie", "dupont")), "prénom + NOM : " + SurnameText.withSurname("Marie", "dupont"));
        check("Marie DUPONT".equals(SurnameText.withSurname("Marie Dupont", "Dupont")), "pas de nom en double : " + SurnameText.withSurname("Marie Dupont", "Dupont"));
        check("MARTINE".equals(SurnameText.display("Martin/Martine", Gender.FEMALE)), "forme féminine du nom : " + SurnameText.display("Martin/Martine", Gender.FEMALE));
        check(SurnameRegistry.get(server) != null, "registre des noms de famille chargé");
    }

    private static void calendarPhase(ServerWorld world) {
        long day = world.getTimeOfDay() / WorldCalendar.TICKS_PER_DAY;
        boolean monotonic = true;
        for (long d = 0; d < 400; d++) {
            if (WorldCalendar.calendarDay(d + 1) < WorldCalendar.calendarDay(d)) {
                monotonic = false;
            }
        }
        check(monotonic, "le calendrier avance avec les jours de jeu");
        check(WorldCalendar.calendarDaysPerGameDay(day) > 0, "vitesse du calendrier positive : " + WorldCalendar.calendarDaysPerGameDay(day) + " jour(s) par jour de jeu");
        check(WorldCalendar.yearsBetween(0, 365) >= 0, "durée en années positive");
    }

    private static void registryPhase(MinecraftServer server) {
        for (String id : new String[]{"wooden_cross_tomb", "stele_tomb", "marble_tomb", "family_vault", "war_memorial", "ghost_altar"}) {
            check(Registries.BLOCK.containsId(MCAVie.id(id)), "bloc " + id + " enregistré");
        }
        for (String id : new String[]{"memory_book", "tombs_book"}) {
            check(Registries.ITEM.containsId(MCAVie.id(id)), "livre " + id + " enregistré");
        }
        check(Registries.ENTITY_TYPE.containsId(MCAVie.id("ghost")), "entité fantôme enregistrée");
        var root = server.getCommandManager().getDispatcher().getRoot();
        for (String command : new String[]{"age", "surname", "villagetitle", "villagerank", "treemerge"}) {
            check(root.getChild(command) != null, "commande /" + command);
        }
    }

    private static void villagerPhase(MinecraftServer server, ServerWorld world) {
        BlockPos spawn = world.getSpawnPos();
        VillagerEntityMCA villager = VillagerFactory.newVillager(world).withName("Selftest").withPosition(spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5).spawn(SpawnReason.COMMAND);
        check(villager != null, "villageois MCA créé");
        if (villager == null) {
            return;
        }
        // -1 = âge pas encore calculé (le villageois n'a pas encore vécu de tick)
        check(villager instanceof com.maitreyoshi.mcavie.aging.AgeHolder && Aging.years(villager) >= -1,
                "mixin de vieillesse appliqué au villageois (âge " + Aging.years(villager) + ")");
        check(LifeRegistry.get(server) != null, "registre des vies chargé");
        villager.discard();
    }

    private record WindowCase(String name, int expected, boolean drawn, java.util.function.BiConsumer<ServerWorld, BlockPos> extra) {
    }

    private static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;

    private static java.util.function.BiConsumer<ServerWorld, BlockPos> at(Block block, int... xyz) {
        return (w, o) -> {
            for (int i = 0; i + 2 < xyz.length; i += 3) {
                w.setBlockState(o.add(xyz[i], xyz[i + 1], xyz[i + 2]), block.getDefaultState(), FLAGS);
            }
        };
    }

    private static java.util.function.BiConsumer<ServerWorld, BlockPos> eaves(Block window) {
        return at(window, 0, 2, 3).andThen((w, o) -> {
            for (int z = -1; z <= 7; z++) {
                w.setBlockState(o.add(-1, 4, z), Blocks.STONE_BRICKS.getDefaultState(), FLAGS);
            }
        });
    }

    /** Mur ouest doublé (x = -1) : fenêtre dans la couche extérieure, niche d'air dans la couche intérieure. */
    private static java.util.function.BiConsumer<ServerWorld, BlockPos> recessed(Block window) {
        return (w, o) -> {
            for (int yy = 0; yy <= 4; yy++) {
                for (int z = 0; z <= 6; z++) {
                    w.setBlockState(o.add(-1, yy, z), Blocks.STONE_BRICKS.getDefaultState(), FLAGS);
                }
            }
            w.setBlockState(o.add(0, 2, 3), Blocks.AIR.getDefaultState(), FLAGS);
            w.setBlockState(o.add(-1, 2, 3), window.getDefaultState(), FLAGS);
        };
    }

    /** Étage sous un toit en escaliers, accès par une échelle ; fenêtre seulement à l'étage. */
    private static java.util.function.BiConsumer<ServerWorld, BlockPos> upstairs(Block window) {
        return (w, o) -> {
            BlockState wall = Blocks.STONE_BRICKS.getDefaultState();
            for (int x = 0; x <= 6; x++) {
                for (int z = 0; z <= 6; z++) {
                    for (int yy = 5; yy <= 7; yy++) {
                        if (x == 0 || x == 6 || z == 0 || z == 6) {
                            w.setBlockState(o.add(x, yy, z), wall, FLAGS);
                        }
                    }
                    w.setBlockState(o.add(x, 8, z), Blocks.OAK_STAIRS.getDefaultState(), FLAGS);
                }
            }
            BlockState ladder = Blocks.LADDER.getDefaultState().with(net.minecraft.block.LadderBlock.FACING, net.minecraft.util.math.Direction.SOUTH);
            for (int yy = 1; yy <= 4; yy++) {
                w.setBlockState(o.add(5, yy, 1), ladder, FLAGS);
            }
            w.setBlockState(o.add(0, 6, 3), window.getDefaultState(), FLAGS);
        };
    }

    /**
     * Pièce fermée 5x3x5 avec porte et torche ; chaque cas ajoute sa fenêtre (ou rien) et attend un nombre exact
     * de fenêtres. Les cas « dessiné » passent par la forme du plan (bâtiment dessiné, avant-toit compris).
     */
    private static void windowPhase(ServerWorld world) {
        BlockPos spawn = world.getSpawnPos();
        int y = Math.min(world.getTopY() - 30, 200);
        List<WindowCase> cases = List.of(
                new WindowCase("sans fenêtre", 0, false, (w, o) -> { }),
                new WindowCase("bloc de verre", 1, false, at(Blocks.GLASS, 0, 2, 3)),
                new WindowCase("vitre", 1, false, at(Blocks.GLASS_PANE, 0, 2, 3)),
                new WindowCase("vitre teintée", 1, false, at(Blocks.BLUE_STAINED_GLASS_PANE, 0, 2, 3)),
                new WindowCase("barreaux de fer", 1, false, at(Blocks.IRON_BARS, 0, 2, 3)),
                new WindowCase("barrière en chêne", 1, false, at(Blocks.OAK_FENCE, 0, 2, 3)),
                new WindowCase("barrière en sapin", 1, false, at(Blocks.SPRUCE_FENCE, 0, 2, 3)),
                new WindowCase("barrière du Nether", 1, false, at(Blocks.NETHER_BRICK_FENCE, 0, 2, 3)),
                new WindowCase("vitre sous avant-toit", 1, false, eaves(Blocks.GLASS_PANE)),
                new WindowCase("barreaux sous avant-toit", 1, false, eaves(Blocks.IRON_BARS)),
                new WindowCase("barrière sous avant-toit", 1, false, eaves(Blocks.OAK_FENCE)),
                new WindowCase("barreaux 2x2", 1, false, at(Blocks.IRON_BARS, 0, 2, 2, 0, 2, 3, 0, 3, 2, 0, 3, 3)),
                new WindowCase("barrières 2x2", 1, false, at(Blocks.OAK_FENCE, 0, 2, 2, 0, 2, 3, 0, 3, 2, 0, 3, 3)),
                new WindowCase("deux fenêtres séparées", 2, false, at(Blocks.IRON_BARS, 0, 2, 1, 0, 2, 5)),
                new WindowCase("barreaux en retrait", 1, false, recessed(Blocks.IRON_BARS)),
                new WindowCase("barrière en retrait", 1, false, recessed(Blocks.OAK_FENCE)),
                new WindowCase("barreaux à l'étage, toit en escaliers", 1, false, upstairs(Blocks.IRON_BARS)),
                new WindowCase("vitre à l'étage, toit en escaliers", 1, false, upstairs(Blocks.GLASS_PANE)),
                new WindowCase("barrière à l'étage, toit en escaliers", 1, false, upstairs(Blocks.OAK_FENCE)),
                new WindowCase("rambarde intérieure", 0, false, at(Blocks.OAK_FENCE, 2, 1, 4, 3, 1, 4)),
                new WindowCase("dessiné : barreaux", 1, true, at(Blocks.IRON_BARS, 0, 2, 3)),
                new WindowCase("dessiné : barrière sous avant-toit", 1, true, eaves(Blocks.OAK_FENCE)),
                new WindowCase("dessiné : barreaux à l'étage", 1, true, upstairs(Blocks.IRON_BARS)),
                new WindowCase("dessiné : rambarde intérieure", 0, true, at(Blocks.OAK_FENCE, 2, 1, 4, 3, 1, 4)));
        for (int i = 0; i < cases.size(); i++) {
            WindowCase c = cases.get(i);
            BlockPos origin = new BlockPos(spawn.getX() + 16 + i * 12, y, spawn.getZ() + 16);
            BlockPos source = buildRoom(world, origin);
            c.extra().accept(world, origin);
            Building building = new Building(source);
            if (c.drawn()) {
                com.maitreyoshi.mcavie.village.BuildingShape.set(building,
                        new int[]{origin.getX() - 1, origin.getZ() - 1, origin.getX() + 7, origin.getZ() + 7});
            }
            Building.validationResult result = building.validateBuilding(world, Set.of());
            BuildingQuality.Measure measure = result == Building.validationResult.SUCCESS ? BuildingQuality.measureOf(building) : null;
            if (measure == null) {
                check(false, c.name() + " : bâtiment non reconnu (" + result + ")");
                continue;
            }
            check(measure.windows() == c.expected(), c.name() + " : " + measure.windows() + " fenêtre(s), attendu " + c.expected()
                    + " (lumières " + measure.lights() + ", déco " + measure.decor() + ")");
            if (c.expected() > 0) {
                BuildingQuality quality = BuildingQuality.of(measure, 1000, 1);
                check(quality != BuildingQuality.RUDIMENTARY, c.name() + " : qualité " + quality + " (rudimentaire si fenêtre non comptée)");
            }
        }
    }

    private static BlockPos buildRoom(ServerWorld world, BlockPos o) {
        int flags = FLAGS;
        BlockState wall = Blocks.STONE_BRICKS.getDefaultState();
        for (int x = -3; x <= 9; x++) {
            for (int yy = -1; yy <= 10; yy++) {
                for (int z = -3; z <= 9; z++) {
                    world.setBlockState(o.add(x, yy, z), Blocks.AIR.getDefaultState(), flags);
                }
            }
        }
        for (int x = 0; x <= 6; x++) {
            for (int yy = 0; yy <= 4; yy++) {
                for (int z = 0; z <= 6; z++) {
                    boolean shell = x == 0 || x == 6 || z == 0 || z == 6 || yy == 0 || yy == 4;
                    if (shell) {
                        world.setBlockState(o.add(x, yy, z), wall, flags);
                    }
                }
            }
        }
        BlockState door = Blocks.OAK_DOOR.getDefaultState();
        world.setBlockState(o.add(3, 1, 0), door.with(DoorBlock.HALF, DoubleBlockHalf.LOWER), flags);
        world.setBlockState(o.add(3, 2, 0), door.with(DoorBlock.HALF, DoubleBlockHalf.UPPER), flags);
        world.setBlockState(o.add(5, 1, 5), Blocks.TORCH.getDefaultState(), flags);
        return o.add(3, 2, 3);
    }
}
