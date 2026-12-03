package com.maitreyoshi.mcavie;

import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import com.maitreyoshi.mcavie.life.TombstoneBlocks;
import com.maitreyoshi.mcavie.life.WellbeingRegistry;
import com.maitreyoshi.mcavie.social.Social;
import com.maitreyoshi.mcavie.social.SocialRegistry;
import com.maitreyoshi.mcavie.village.VillageRank;
import com.maitreyoshi.mcavie.village.VillageState;
import com.maitreyoshi.mcavie.work.Job;
import com.maitreyoshi.mcavie.work.WorkManager;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.InteractionEvent;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.server.world.data.FamilyTree;
import net.conczin.mca.server.world.data.FamilyTreeNode;
import net.conczin.mca.server.world.data.Village;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class Achievements {
    private static final int INTERVAL = 100;
    private static final float HAPPY_VILLAGE = 75;
    private static final int HAPPY_VILLAGE_MIN = 5;
    private static final int LONG_LIFE_YEARS = 80;
    private static final String[] BUILDINGS = {"school", "market", "chapel", "theater", "town_hall"};

    private Achievements() {
    }

    public static void register() {
        InteractionEvent.INTERACT_ENTITY.register((player, entity, hand) -> {
            if (player instanceof ServerPlayer sp && entity instanceof VillagerEntityMCA) {
                grant(sp, "meeting");
            }
            return EventResult.pass();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % INTERVAL != 0) {
                return;
            }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                family(player);
            }
        });
    }

    private static AdvancementHolder advancement(ServerPlayer player, String id) {
        return player.level().getServer().getAdvancements().get(MCAVie.id("better_mca/" + id));
    }

    public static void grant(ServerPlayer player, String id) {
        AdvancementHolder advancement = advancement(player, id);
        if (advancement == null) {
            return;
        }
        var tracker = player.getAdvancements();
        if (!tracker.getOrStartProgress(advancement).isDone()) {
            tracker.award(advancement, "done");
        }
    }

    private static boolean missing(List<ServerPlayer> players, String... ids) {
        for (ServerPlayer player : players) {
            for (String id : ids) {
                AdvancementHolder advancement = advancement(player, id);
                if (advancement != null && !player.getAdvancements().getOrStartProgress(advancement).isDone()) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void nearby(ServerLevel world, BlockPos pos, int radius, String id) {
        for (ServerPlayer player : world.players()) {
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= (double) radius * radius) {
                grant(player, id);
            }
        }
    }

    public static void placed(ServerPlayer player, Block block) {
        if (block instanceof net.conczin.mca.block.TombstoneBlock) {
            grant(player, "first_tomb");
        }
        if (block == TombstoneBlocks.MARBLE) {
            grant(player, "marble_tomb");
        } else if (block == TombstoneBlocks.VAULT) {
            grant(player, "family_vault");
        } else if (block == TombstoneBlocks.MEMORIAL) {
            grant(player, "war_memorial");
        } else if (block == TombstoneBlocks.GHOST_ALTAR) {
            grant(player, "ghost_altar");
        }
    }

    public static void tombAppeared(ServerLevel world, BlockPos pos, Block block) {
        nearby(world, pos, 48, "first_tomb");
        if (block == TombstoneBlocks.MARBLE) {
            nearby(world, pos, 48, "marble_tomb");
        }
    }

    public static void died(ServerLevel world, VillagerEntityMCA villager) {
        WellbeingRegistry.Record record = WellbeingRegistry.get(world.getServer()).get(villager.getUUID());
        if (record == null) {
            return;
        }
        if (record.happiness <= 0.5F) {
            nearby(world, villager.blockPosition(), 48, "sad_death");
        } else if (record.happiness >= 99.5F) {
            nearby(world, villager.blockPosition(), 48, "happy_death");
        }
    }

    private static void family(ServerPlayer player) {
        ServerLevel world = player.serverLevel();
        FamilyTree tree = FamilyTree.get(world);
        FamilyTreeNode node = tree.getOrEmpty(player.getUUID()).orElse(null);
        if (node == null) {
            return;
        }
        boolean hasPartner = FamilyTreeNode.isValid(node.partner());
        if (hasPartner) {
            grant(player, "marriage");
        }
        if (!node.children().isEmpty()) {
            grant(player, "child");
        }
        Set<UUID> living = new HashSet<>();
        living.add(node.id());
        if (hasPartner) {
            living.add(node.partner());
        }
        node.getAllRelatives(3).forEach(living::add);
        long alive = living.stream().filter(id -> tree.getOrEmpty(id).map(n -> !n.isDeceased()).orElse(false)).count();
        if (alive >= 5) {
            grant(player, "family_of_five");
        }
        if (alive >= 10) {
            grant(player, "big_family");
        }
        int generations = down(tree, node, 0);
        if (generations >= 2) {
            grant(player, "grandparent");
        }
        if (generations >= 3) {
            grant(player, "great_grandparent");
        }
        if (generations >= 4) {
            grant(player, "great_great_grandparent");
        }
        if (generations >= 10) {
            grant(player, "patriarch");
        }
        if (up(tree, node, 0) + down(tree, node, 0) + 1 >= 4) {
            grant(player, "four_generations");
        }
    }

    private static int up(FamilyTree tree, FamilyTreeNode node, int depth) {
        if (depth >= 4) {
            return 0;
        }
        return node.getParents().mapToInt(p -> 1 + up(tree, p, depth + 1)).max().orElse(0);
    }

    private static int down(FamilyTree tree, FamilyTreeNode node, int depth) {
        if (depth >= 10) {
            return 0;
        }
        return node.children().stream().map(tree::getOrEmpty).filter(java.util.Optional::isPresent)
                .mapToInt(c -> 1 + down(tree, c.get(), depth + 1)).max().orElse(0);
    }

    public static void village(Village village, ServerLevel world) {
        List<ServerPlayer> players = world.players().stream().filter(village::isWithinBorder).toList();
        if (players.isEmpty()) {
            return;
        }
        int population = village.getPopulation();
        if (population >= 5) {
            players.forEach(p -> grant(p, "village_5"));
        }
        if (population >= 60) {
            players.forEach(p -> grant(p, "village_60"));
        }
        VillageRank rank = VillageState.of(village).rank;
        if (rank.isAtLeast(VillageRank.VILLAGE)) {
            players.forEach(p -> grant(p, "rank_village"));
        }
        if (rank.isAtLeast(VillageRank.TOWN)) {
            players.forEach(p -> grant(p, "rank_town"));
        }
        if (rank.isAtLeast(VillageRank.CITY)) {
            players.forEach(p -> grant(p, "rank_city"));
        }
        for (String type : BUILDINGS) {
            if (village.hasBuilding(type)) {
                players.forEach(p -> grant(p, type));
            }
        }
        if (population >= 10) {
            players.forEach(p -> grant(p, "village_10"));
        }
        if (population >= 30) {
            players.forEach(p -> grant(p, "village_30"));
        }
        WellbeingRegistry wellbeing = WellbeingRegistry.get(world.getServer());
        SocialRegistry social = SocialRegistry.get(world.getServer());
        List<UUID> residents = village.getResidentsUUIDs().toList();
        Set<UUID> residentSet = new HashSet<>(residents);
        boolean allHappy = residents.size() >= HAPPY_VILLAGE_MIN && missing(players, "happy_village", "happy_town");
        for (int k = 0; k < residents.size() && allHappy; k++) {
            WellbeingRegistry.Record record = wellbeing.get(residents.get(k));
            if (record == null) {
                allHappy = false;
                continue;
            }
            allHappy &= record.happiness >= HAPPY_VILLAGE;
        }
        if (allHappy) {
            players.forEach(p -> grant(p, "happy_village"));
            if (residents.size() >= 10) {
                players.forEach(p -> grant(p, "happy_town"));
            }
        }
        FamilyTree tree = FamilyTree.get(world);
        int couples = 0;
        for (UUID id : missing(players, "couples") ? residents : List.<UUID>of()) {
            FamilyTreeNode n = tree.getOrEmpty(id).orElse(null);
            if (n != null && FamilyTreeNode.isValid(n.partner()) && residentSet.contains(n.partner()) && id.compareTo(n.partner()) < 0) {
                couples++;
            }
        }
        if (couples >= 3) {
            players.forEach(p -> grant(p, "couples"));
        }
        boolean friends = !missing(players, "best_friend");
        boolean already = friends;
        for (int i = 0; i < residents.size() && !friends; i++) {
            for (int j = i + 1; j < residents.size(); j++) {
                if (Social.score(social, residents.get(i), residents.get(j)) >= Social.MAX_SCORE
                        && Social.score(social, residents.get(j), residents.get(i)) >= Social.MAX_SCORE) {
                    friends = true;
                    break;
                }
            }
        }
        if (friends && !already) {
            players.forEach(p -> grant(p, "best_friend"));
        }
        int employed = 0;
        int oldest = 0;
        boolean people = missing(players, "long_life", "centenarian", "employed_5", "employed_10");
        for (VillagerEntityMCA villager : people ? village.getResidents(world) : List.<VillagerEntityMCA>of()) {
            oldest = Math.max(oldest, Aging.years(villager));
            if (WorkManager.getJob(villager) != Job.NONE) {
                employed++;
            }
        }
        if (oldest >= LONG_LIFE_YEARS) {
            players.forEach(p -> grant(p, "long_life"));
        }
        if (oldest >= 100) {
            players.forEach(p -> grant(p, "centenarian"));
        }
        if (employed >= 5) {
            players.forEach(p -> grant(p, "employed_5"));
        }
        if (employed >= 10) {
            players.forEach(p -> grant(p, "employed_10"));
        }
    }
}
