package com.maitreyoshi.mcavie.life;

import com.maitreyoshi.mcavie.SurnameText;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.SurnameNetwork;
import com.maitreyoshi.mcavie.SurnameRegistry;
import com.maitreyoshi.mcavie.Surnames;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import com.maitreyoshi.mcavie.tree.server.SpouseRegistry;
import com.maitreyoshi.mcavie.village.BedClaims;
import com.maitreyoshi.mcavie.village.VillageJustice;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import dev.architectury.event.events.common.PlayerEvent;
import net.conczin.mca.block.TombstoneBlock;
import net.conczin.mca.cobalt.network.NetworkHandler;
import net.conczin.mca.entity.EntitiesMCA;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.relationship.AgeState;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.conczin.mca.entity.ai.relationship.RelationshipState;
import net.conczin.mca.entity.ai.relationship.RelationshipType;
import net.conczin.mca.network.s2c.PlayerDataMessage;
import net.conczin.mca.server.world.data.FamilyTree;
import net.conczin.mca.server.world.data.FamilyTreeNode;
import net.conczin.mca.server.world.data.PlayerSaveData;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.conczin.mca.server.world.data.VillagerTrackerManager;
import net.minecraft.block.Block;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Mode génération : à sa mort, le joueur choisit un descendant MCA (ou, à défaut, le PNJ adulte le plus proche)
 * et renaît dans son corps : position, apparence, nom, place dans l'arbre, conjoint et enfants.
 * L'ancien personnage reçoit une tombe et une fiche « décédé » dans l'arbre.
 */
public final class Rebirth {
    public static final Identifier CANDIDATES = MCAVie.id("rebirth_candidates");
    public static final Identifier CHOOSE = MCAVie.id("rebirth_choose");
    public static final Identifier WAKE = MCAVie.id("rebirth_wake");

    /** Le joueur mort garde son inventaire pour sa renaissance (tag conservé dans les données du joueur). */
    public static final String TAG = "mca_vie.rebirth";

    /** Gamerule du mode génération, réglable à la création du monde (désactivée par défaut). */
    public static final GameRules.Key<GameRules.BooleanRule> RULE = GameRules.register("mcaVieGenerationMode",
            GameRules.Category.PLAYER, com.maitreyoshi.mcavie.mixin.BooleanRuleInvoker.mcavie$create(false));

    private static final int MAX_CANDIDATES = 5;
    /** Profondeur de recherche des proches dans l'arbre (liens parent-enfant). */
    private static final int MAX_KIN_DISTANCE = 8;
    private static final int MAX_GENERATIONS = 6;

    /** Corps proposés à chaque joueur mort. */
    private static final Map<UUID, Set<UUID>> OFFERED = new HashMap<>();
    /** Corps choisi, appliqué à la réapparition. */
    private static final Map<UUID, UUID> CHOSEN = new HashMap<>();

    private record Candidate(VillagerEntityMCA villager, int generation, Long birth) {
    }

    /** Garde chargés les chunks des corps possibles hors de portée (renouvelé tant que le joueur est mort). */
    private static final ChunkTicketType<ChunkPos> TICKET = ChunkTicketType.create("mca_vie_rebirth", Comparator.comparingLong(ChunkPos::toLong), 300);
    /** Attente maximale du chargement des proches éloignés avant d'envoyer la liste. */
    private static final int SEARCH_TICKS = 100;
    /** Rayon maximal (en chunks autour du centre) du village chargé pour retrouver un proche. */
    private static final int VILLAGE_CHUNK_RADIUS = 8;
    private static final int MAX_PRELOAD = 24;
    private static final int BODY_WAIT_TICKS = 100;

    private static final class Search {
        final BlockPos deathPos;
        final Set<UUID> waiting;
        final Map<ServerWorld, Set<ChunkPos>> chunks;
        int ticks;

        Search(BlockPos deathPos, Set<UUID> waiting, Map<ServerWorld, Set<ChunkPos>> chunks) {
            this.deathPos = deathPos;
            this.waiting = waiting;
            this.chunks = chunks;
        }
    }

    /** Joueurs morts dont on charge les proches éloignés avant de proposer la liste. */
    private static final Map<UUID, Search> SEARCHING = new HashMap<>();
    /** Joueur réapparu près d'un corps encore non chargé : corps attendu et ticks restants. */
    private static final Map<UUID, UUID> AWAITING = new HashMap<>();
    private static final Map<UUID, Integer> AWAITING_TICKS = new HashMap<>();

    private Rebirth() {
    }

    public static void register() {
        RebirthConfig.load();
        EntityEvent.LIVING_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity player) {
                onDeath(player);
            }
            return EventResult.pass();
        });
        PlayerEvent.PLAYER_RESPAWN.register((player, conqueredEnd) -> {
            if (!conqueredEnd) {
                onRespawn(player);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.player;
            if (player.isDead() && player.getCommandTags().contains(TAG)) {
                search(player, player.getBlockPos());
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> server.execute(() -> {
            UUID id = handler.player.getUuid();
            CHOSEN.remove(id);
            SEARCHING.remove(id);
            AWAITING.remove(id);
            AWAITING_TICKS.remove(id);
        }));
        ServerTickEvents.END_SERVER_TICK.register(Rebirth::tick);
        ServerPlayNetworking.registerGlobalReceiver(CHOOSE, (server, player, handler, buf, responseSender) -> {
            UUID choice = buf.readBoolean() ? buf.readUuid() : null;
            server.execute(() -> choose(player, choice));
        });
    }

    public static boolean possible(ServerPlayerEntity player) {
        GameMode mode = player.interactionManager.getGameMode();
        return player.getServerWorld().getGameRules().getBoolean(RULE)
                && !player.getServer().isHardcore()
                && (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE);
    }

    private static void onDeath(ServerPlayerEntity player) {
        if (player.getCommandTags().contains(TAG) || !possible(player)) {
            return;
        }
        if (search(player, player.getBlockPos())) {
            player.addCommandTag(TAG);
        }
    }

    /**
     * Charge les chunks des descendants et proches restés loin (position connue du traqueur MCA, toutes dimensions),
     * puis envoie la liste quand ils sont là. Vrai si une liste est envoyée ou en préparation.
     */
    private static boolean search(ServerPlayerEntity player, BlockPos deathPos) {
        SEARCHING.remove(player.getUuid());
        Map<ServerWorld, Set<ChunkPos>> chunks = new HashMap<>();
        Set<UUID> waiting = preload(player, chunks);
        if (waiting.isEmpty()) {
            return offer(player, deathPos);
        }
        keepLoaded(chunks);
        SEARCHING.put(player.getUuid(), new Search(deathPos, waiting, chunks));
        return true;
    }

    /** Descendants d'abord, puis proches par degré : ceux qui ne sont pas chargés mais dont la position est connue. */
    private static Set<UUID> preload(ServerPlayerEntity player, Map<ServerWorld, Set<ChunkPos>> chunks) {
        MinecraftServer server = player.getServer();
        FamilyTree tree = FamilyTree.get(server.getOverworld());
        List<UUID> order = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        seen.add(player.getUuid());
        List<UUID> generation = new ArrayList<>(tree.getOrEmpty(player.getUuid()).map(FamilyTreeNode::children).orElse(Set.of()));
        for (int depth = 1; depth <= MAX_GENERATIONS && !generation.isEmpty(); depth++) {
            List<UUID> next = new ArrayList<>();
            for (UUID id : generation) {
                if (seen.add(id)) {
                    order.add(id);
                    tree.getOrEmpty(id).ifPresent(n -> next.addAll(n.children()));
                }
            }
            generation = next;
        }
        Map<UUID, Integer> distance = new HashMap<>();
        java.util.ArrayDeque<UUID> queue = new java.util.ArrayDeque<>();
        distance.put(player.getUuid(), 0);
        queue.add(player.getUuid());
        while (!queue.isEmpty()) {
            UUID id = queue.poll();
            int d = distance.get(id);
            if (d > 0 && seen.add(id)) {
                order.add(id);
            }
            if (d >= MAX_KIN_DISTANCE) {
                continue;
            }
            tree.getOrEmpty(id).ifPresent(node -> {
                List<UUID> next = new ArrayList<>(node.children());
                next.add(node.father());
                next.add(node.mother());
                for (UUID other : next) {
                    if (FamilyTreeNode.isValid(other) && !distance.containsKey(other)) {
                        distance.put(other, d + 1);
                        queue.add(other);
                    }
                }
            });
        }
        Set<UUID> waiting = new HashSet<>();
        for (UUID id : order) {
            if (waiting.size() >= MAX_PRELOAD) {
                break;
            }
            Optional<FamilyTreeNode> node = tree.getOrEmpty(id);
            if (node.isEmpty() || node.get().isDeceased() || node.get().isPlayer() || loaded(server, id) != null) {
                continue;
            }
            if (places(server, id, chunks)) {
                waiting.add(id);
            }
        }
        return waiting;
    }

    /**
     * Où chercher un villageois déchargé : sa dernière position connue (traqueur MCA) et tout son village,
     * quelle que soit la distance ou la dimension. Faux si on ne sait pas où il est.
     */
    private static boolean places(MinecraftServer server, UUID id, Map<ServerWorld, Set<ChunkPos>> chunks) {
        boolean found = false;
        GlobalPos pos = VillagerTrackerManager.get(server.getOverworld()).get(id);
        ServerWorld tracked = pos == null ? null : server.getWorld(pos.getDimension());
        if (tracked != null) {
            chunks.computeIfAbsent(tracked, w -> new HashSet<>()).add(new ChunkPos(pos.getPos()));
            found = true;
        }
        VillageAt home = villageOf(server, id);
        if (home != null) {
            Village village = home.village();
            ServerWorld world = home.world();
            ChunkPos center = new ChunkPos(new BlockPos(village.getCenter()));
            ChunkPos min = new ChunkPos(new BlockPos(village.getBox().getMinX(), 0, village.getBox().getMinZ()));
            ChunkPos max = new ChunkPos(new BlockPos(village.getBox().getMaxX(), 0, village.getBox().getMaxZ()));
            Set<ChunkPos> set = chunks.computeIfAbsent(world, w -> new HashSet<>());
            for (int x = Math.max(min.x, center.x - VILLAGE_CHUNK_RADIUS); x <= Math.min(max.x, center.x + VILLAGE_CHUNK_RADIUS); x++) {
                for (int z = Math.max(min.z, center.z - VILLAGE_CHUNK_RADIUS); z <= Math.min(max.z, center.z + VILLAGE_CHUNK_RADIUS); z++) {
                    set.add(new ChunkPos(x, z));
                }
            }
            set.add(center);
            found = true;
        }
        return found;
    }

    private record VillageAt(ServerWorld world, Village village) {
    }

    @Nullable
    private static VillageAt villageOf(MinecraftServer server, UUID id) {
        for (ServerWorld world : server.getWorlds()) {
            for (Village village : VillageManager.get(world)) {
                if (village.getResidentsUUIDs().anyMatch(id::equals)) {
                    return new VillageAt(world, village);
                }
            }
        }
        return null;
    }

    private static void keepLoaded(Map<ServerWorld, Set<ChunkPos>> chunks) {
        chunks.forEach((world, set) -> set.forEach(chunk -> world.getChunkManager().addTicket(TICKET, chunk, 1, chunk)));
    }

    private static void keepLoaded(MinecraftServer server, @Nullable GlobalPos pos) {
        ServerWorld world = pos == null ? null : server.getWorld(pos.getDimension());
        if (world != null) {
            ChunkPos chunk = new ChunkPos(pos.getPos());
            world.getChunkManager().addTicket(TICKET, chunk, 2, chunk);
        }
    }

    private static void tick(MinecraftServer server) {
        if (!SEARCHING.isEmpty()) {
            for (Map.Entry<UUID, Search> entry : new ArrayList<>(SEARCHING.entrySet())) {
                ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
                Search search = entry.getValue();
                if (player == null || !player.isDead()) {
                    SEARCHING.remove(entry.getKey());
                    continue;
                }
                search.waiting.removeIf(id -> loaded(server, id) != null);
                if (!search.waiting.isEmpty() && ++search.ticks < SEARCH_TICKS) {
                    if (search.ticks % 20 == 0) {
                        keepLoaded(search.chunks);
                    }
                    continue;
                }
                SEARCHING.remove(entry.getKey());
                if (!offer(player, search.deathPos)) {
                    // personne : l'inventaire tombe au lieu de mort, comme sans le mode génération
                    player.removeScoreboardTag(TAG);
                    if (!player.getWorld().getGameRules().getBoolean(GameRules.KEEP_INVENTORY)) {
                        PlayerInventory inventory = player.getInventory();
                        for (int i = 0; i < inventory.size(); i++) {
                            if (EnchantmentHelper.hasVanishingCurse(inventory.getStack(i))) {
                                inventory.removeStack(i);
                            }
                        }
                        inventory.dropAll();
                    }
                }
            }
        }
        // corps proposés : leurs chunks restent chargés tant que le joueur n'a pas réapparu
        if (server.getTicks() % 20 == 0) {
            for (Map.Entry<UUID, Set<UUID>> entry : OFFERED.entrySet()) {
                ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
                if (player == null || !player.isDead()) {
                    continue;
                }
                for (UUID id : entry.getValue()) {
                    VillagerEntityMCA villager = loaded(server, id);
                    if (villager != null) {
                        keepLoaded(server, GlobalPos.create(villager.getWorld().getRegistryKey(), villager.getBlockPos()));
                    }
                }
            }
        }
        if (!AWAITING.isEmpty()) {
            for (Map.Entry<UUID, UUID> entry : new ArrayList<>(AWAITING.entrySet())) {
                UUID pid = entry.getKey();
                ServerPlayerEntity player = server.getPlayerManager().getPlayer(pid);
                VillagerEntityMCA villager = loaded(server, entry.getValue());
                int left = AWAITING_TICKS.merge(pid, -1, Integer::sum);
                if (player == null || player.isDead() || (villager == null && left > 0)) {
                    if (player == null || player.isDead()) {
                        AWAITING.remove(pid);
                        AWAITING_TICKS.remove(pid);
                    }
                    continue;
                }
                AWAITING.remove(pid);
                AWAITING_TICKS.remove(pid);
                rebirthNow(player, villager);
            }
        }
    }

    /** Envoie au joueur mort la liste des corps possibles. Faux s'il n'y en a aucun. */
    private static boolean offer(ServerPlayerEntity player, BlockPos deathPos) {
        CHOSEN.remove(player.getUuid());
        List<Candidate> candidates = candidates(player, deathPos);
        Set<UUID> ids = new HashSet<>();
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(candidates.size());
        for (Candidate candidate : candidates) {
            VillagerEntityMCA villager = candidate.villager();
            ids.add(villager.getUuid());
            buf.writeUuid(villager.getUuid());
            buf.writeString(villager.getName().getString());
            buf.writeVarInt(candidate.generation());
            buf.writeVarInt(Aging.years(villager));
            buf.writeBoolean(villager.getGenetics().getGender() == Gender.FEMALE);
            buf.writeNbt(appearance(villager));
        }
        OFFERED.put(player.getUuid(), ids);
        ServerPlayNetworking.send(player, CANDIDATES, buf);
        return !candidates.isEmpty();
    }

    private static List<Candidate> candidates(ServerPlayerEntity player, BlockPos deathPos) {
        MinecraftServer server = player.getServer();
        FamilyTree tree = FamilyTree.get(server.getOverworld());
        LifeRegistry life = LifeRegistry.get(server);
        Set<UUID> taken = new HashSet<>(CHOSEN.values());
        List<Candidate> found = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        List<UUID> generation = new ArrayList<>(tree.getOrEmpty(player.getUuid()).map(FamilyTreeNode::children).orElse(Set.of()));
        for (int depth = 1; depth <= MAX_GENERATIONS && !generation.isEmpty(); depth++) {
            List<UUID> next = new ArrayList<>();
            for (UUID id : generation) {
                if (!seen.add(id)) {
                    continue;
                }
                Optional<FamilyTreeNode> node = tree.getOrEmpty(id);
                node.ifPresent(n -> next.addAll(n.children()));
                VillagerEntityMCA villager = loaded(server, id);
                if (villager != null && eligible(player, tree, villager, taken, true)) {
                    found.add(new Candidate(villager, depth, life.exactBirth(id)));
                }
            }
            generation = next;
        }
        found.sort(Comparator.comparingInt(Candidate::generation)
                .thenComparing(c -> c.birth() == null ? Long.MAX_VALUE : c.birth()));
        if (found.isEmpty()) {
            found.addAll(relatives(player, tree, life, taken));
        }
        if (found.isEmpty() && RebirthConfig.get().fallbackNearest) {
            // ni descendant ni proche : des villageois adultes des environs, au hasard parmi les plus proches
            ServerWorld world = player.getServerWorld();
            double radius = RebirthConfig.get().nearestRadius;
            Vec3d center = Vec3d.ofCenter(deathPos);
            List<VillagerEntityMCA> near = new ArrayList<>();
            for (Entity entity : world.iterateEntities()) {
                if (entity instanceof VillagerEntityMCA villager && villager.getAgeState() == AgeState.ADULT
                        && villager.squaredDistanceTo(center) < radius * radius
                        && eligible(player, tree, villager, taken, false)) {
                    near.add(villager);
                }
            }
            near.sort(Comparator.comparingDouble(v -> v.squaredDistanceTo(center)));
            List<VillagerEntityMCA> pool = new ArrayList<>(near.subList(0, Math.min(near.size(), MAX_CANDIDATES * 3)));
            java.util.Collections.shuffle(pool);
            for (VillagerEntityMCA villager : pool) {
                if (found.size() >= MAX_CANDIDATES) {
                    break;
                }
                found.add(new Candidate(villager, 0, null));
            }
        }
        return found.size() > MAX_CANDIDATES ? found.subList(0, MAX_CANDIDATES) : found;
    }

    /**
     * Sans descendant : les parents vivants les plus proches dans l'arbre (frères et sœurs, neveux, parents, cousins…),
     * par distance en liens parent-enfant ; 5 au hasard parmi les plus proches.
     */
    private static List<Candidate> relatives(ServerPlayerEntity player, FamilyTree tree, LifeRegistry life, Set<UUID> taken) {
        MinecraftServer server = player.getServer();
        Map<UUID, Integer> distance = new HashMap<>();
        java.util.ArrayDeque<UUID> queue = new java.util.ArrayDeque<>();
        distance.put(player.getUuid(), 0);
        queue.add(player.getUuid());
        List<Candidate> kin = new ArrayList<>();
        while (!queue.isEmpty()) {
            UUID id = queue.poll();
            int d = distance.get(id);
            if (d > 0) {
                VillagerEntityMCA villager = loaded(server, id);
                if (villager != null && eligible(player, tree, villager, taken, true)) {
                    kin.add(new Candidate(villager, -d, life.exactBirth(id)));
                }
            }
            if (d >= MAX_KIN_DISTANCE) {
                continue;
            }
            tree.getOrEmpty(id).ifPresent(node -> {
                List<UUID> next = new ArrayList<>(node.children());
                next.add(node.father());
                next.add(node.mother());
                for (UUID other : next) {
                    if (FamilyTreeNode.isValid(other) && !distance.containsKey(other)) {
                        distance.put(other, d + 1);
                        queue.add(other);
                    }
                }
            });
        }
        if (kin.size() <= MAX_CANDIDATES) {
            return kin;
        }
        // tous ceux du degré du 5e plus proche, puis tirage au sort
        int limit = kin.get(MAX_CANDIDATES - 1).generation();
        List<Candidate> pool = new ArrayList<>(kin.stream().filter(c -> c.generation() >= limit).toList());
        List<Candidate> closer = new ArrayList<>(kin.stream().filter(c -> c.generation() > limit).toList());
        pool.removeAll(closer);
        java.util.Collections.shuffle(pool);
        closer.addAll(pool.subList(0, MAX_CANDIDATES - closer.size()));
        closer.sort(Comparator.comparingInt(Candidate::generation).reversed());
        return closer;
    }

    @Nullable
    private static VillagerEntityMCA loaded(MinecraftServer server, UUID id) {
        for (ServerWorld world : server.getWorlds()) {
            if (world.getEntity(id) instanceof VillagerEntityMCA villager) {
                return villager;
            }
        }
        return null;
    }

    private static boolean eligible(ServerPlayerEntity player, FamilyTree tree, VillagerEntityMCA villager, Set<UUID> taken, boolean descendant) {
        if (!villager.isAlive() || villager.isRemoved() || villager.isHostile() || taken.contains(villager.getUuid())) {
            return false;
        }
        // descendants : tout âge sauf les bébés (option allowMinors) ; inconnus : adultes seulement
        AgeState age = villager.getAgeState();
        boolean young = descendant && RebirthConfig.get().allowMinors && age != AgeState.BABY && age != AgeState.UNASSIGNED;
        if (age != AgeState.ADULT && !young) {
            return false;
        }
        if (VillageJustice.isImprisoned(villager)) {
            return false;
        }
        // Pas le conjoint du joueur, ni le conjoint d'un autre joueur.
        UUID partner = tree.getOrEmpty(villager.getUuid()).map(FamilyTreeNode::partner).orElse(null);
        if (FamilyTreeNode.isValid(partner)) {
            if (partner.equals(player.getUuid())) {
                return false;
            }
            if (tree.getOrEmpty(partner).map(FamilyTreeNode::isPlayer).orElse(false)) {
                return false;
            }
        }
        return true;
    }

    private static void choose(ServerPlayerEntity player, @Nullable UUID choice) {
        if (!player.isDead()) {
            return;
        }
        Set<UUID> offered = OFFERED.getOrDefault(player.getUuid(), Set.of());
        if (choice == null || !offered.contains(choice)) {
            CHOSEN.remove(player.getUuid());
            return;
        }
        // multijoueur : un corps déjà choisi par un autre joueur mort est remplacé par le suivant de la liste
        CHOSEN.remove(player.getUuid());
        Set<UUID> taken = new HashSet<>(CHOSEN.values());
        if (taken.contains(choice)) {
            UUID replacement = candidates(player, player.getBlockPos()).stream()
                    .map(c -> c.villager().getUuid()).filter(id -> !taken.contains(id)).findFirst().orElse(null);
            player.sendMessage(Text.translatable("msg.mca_vie.rebirth.taken").formatted(Formatting.RED), false);
            if (replacement == null) {
                return;
            }
            choice = replacement;
        }
        CHOSEN.put(player.getUuid(), choice);
    }

    /**
     * Appelé à la copie du joueur mort vers le nouveau joueur : l'inventaire suit vers la renaissance,
     * sinon il tombe au lieu de mort comme d'habitude.
     */
    public static void onCopy(ServerPlayerEntity newPlayer, ServerPlayerEntity oldPlayer, boolean alive) {
        if (alive || !oldPlayer.getCommandTags().contains(TAG)) {
            return;
        }
        newPlayer.removeScoreboardTag(TAG);
        if (oldPlayer.getWorld().getGameRules().getBoolean(GameRules.KEEP_INVENTORY)) {
            return;
        }
        PlayerInventory old = oldPlayer.getInventory();
        for (int i = 0; i < old.size(); i++) {
            if (EnchantmentHelper.hasVanishingCurse(old.getStack(i))) {
                old.removeStack(i);
            }
        }
        if (CHOSEN.containsKey(newPlayer.getUuid())) {
            newPlayer.getInventory().clone(old);
            old.clear();
        } else {
            old.dropAll();
        }
    }

    private static void onRespawn(ServerPlayerEntity player) {
        UUID pid = player.getUuid();
        player.removeScoreboardTag(TAG);
        OFFERED.remove(pid);
        SEARCHING.remove(pid);
        UUID target = CHOSEN.remove(pid);
        if (target == null) {
            return;
        }
        MinecraftServer server = player.getServer();
        VillagerEntityMCA villager = loaded(server, target);
        if (villager == null) {
            // corps déchargé entre-temps : le joueur va à sa dernière position connue et on attend qu'il se charge
            GlobalPos pos = VillagerTrackerManager.get(server.getOverworld()).get(target);
            ServerWorld world = pos == null ? null : server.getWorld(pos.getDimension());
            BlockPos at = pos == null ? null : pos.getPos();
            VillageAt home = villageOf(server, target);
            if (world == null && home != null) {
                // position inconnue : au centre de son village
                world = home.world();
                at = world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, new BlockPos(home.village().getCenter()));
            }
            if (world != null) {
                Map<ServerWorld, Set<ChunkPos>> chunks = new HashMap<>();
                places(server, target, chunks);
                keepLoaded(chunks);
                player.teleport(world, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYaw(), 0);
                AWAITING.put(pid, target);
                AWAITING_TICKS.put(pid, BODY_WAIT_TICKS);
                return;
            }
        }
        rebirthNow(player, villager);
    }

    private static void rebirthNow(ServerPlayerEntity player, @Nullable VillagerEntityMCA villager) {
        FamilyTree tree = FamilyTree.get(player.getServer().getOverworld());
        if (villager == null || !eligible(player, tree, villager, Set.of(), true)) {
            player.sendMessage(Text.translatable("msg.mca_vie.rebirth.gone").formatted(Formatting.RED), false);
            return;
        }
        try {
            rebirth(player, villager, tree);
        } catch (RuntimeException e) {
            MCAVie.LOGGER.error("Renaissance impossible pour {}", player.getName().getString(), e);
        }
    }

    private static NbtCompound appearance(VillagerEntityMCA villager) {
        NbtCompound nbt = new NbtCompound();
        villager.writeCustomDataToNbt(nbt);
        nbt.remove("Inventory");
        return nbt;
    }

    private static void rebirth(ServerPlayerEntity player, VillagerEntityMCA villager, FamilyTree tree) {
        MinecraftServer server = player.getServer();
        UUID pid = player.getUuid();
        UUID did = villager.getUuid();
        ServerWorld bodyWorld = (ServerWorld) villager.getWorld();
        PlayerSaveData data = PlayerSaveData.get(player);
        SurnameRegistry surnames = SurnameRegistry.get(server);

        // 1. Le joueur prend la place du corps.
        player.teleport(bodyWorld, villager.getX(), villager.getY(), villager.getZ(), villager.getHeadYaw(), 0);
        for (int i = 0; i < villager.getInventory().size(); i++) {
            ItemStack stack = villager.getInventory().removeStack(i);
            if (!stack.isEmpty()) {
                player.getInventory().offerOrDrop(stack);
            }
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = villager.getEquippedStack(slot);
            if (!stack.isEmpty()) {
                villager.equipStack(slot, ItemStack.EMPTY);
                player.getInventory().offerOrDrop(stack);
            }
        }

        // 2. L'ancien personnage : deuil de la famille, fiche archivée, tombe.
        NbtCompound oldLook = data.isEntityDataSet() && data.getEntityData() != null ? data.getEntityData().copy() : null;
        FamilyTreeNode self = tree.getOrCreate(player);
        String oldName = self.getName();
        Gender oldGender = self.gender();
        String oldSurname = surnames.get(pid);
        Optional<GlobalPos> death = player.getLastDeathPos();
        ServerWorld deathWorld = death.map(g -> server.getWorld(g.getDimension())).orElse(bodyWorld);
        BlockPos deathPos = death.map(GlobalPos::getPos).orElse(villager.getBlockPos());
        if (deathWorld == null) {
            deathWorld = bodyWorld;
        }
        try {
            data.onTragedy(player.getDamageSources().generic(), deathPos, RelationshipType.SELF, player);
        } catch (RuntimeException e) {
            MCAVie.LOGGER.warn("Deuil de {} incomplet", oldName, e);
        }

        UUID aid = UUID.randomUUID();
        FamilyTreeNode archive = tree.getOrCreate(aid, oldName, oldGender, false);
        archive.setDeceased(true);
        Optional<FamilyTreeNode> father = tree.getOrEmpty(self.father());
        Optional<FamilyTreeNode> mother = tree.getOrEmpty(self.mother());
        self.removeFather();
        self.removeMother();
        father.ifPresent(archive::setFather);
        mother.ifPresent(archive::setMother);
        moveChildren(tree, self, archive);
        if (FamilyTreeNode.isValid(self.partner())) {
            // conjoint hors de portée : veuvage directement dans l'arbre
            tree.getOrEmpty(self.partner()).ifPresent(spouse -> spouse.updatePartner(null, RelationshipState.WIDOW));
            self.updatePartner(null, RelationshipState.SINGLE);
        }
        SpouseRegistry.flush(server);
        SpouseRegistry spouses = SpouseRegistry.get(server);
        spouses.replace(pid, aid);
        if (oldSurname != null) {
            surnames.set(aid, oldSurname);
        }
        // dates de l'ancienne vie : naissance du joueur (âge par défaut s'il n'en a jamais choisi), mort aujourd'hui
        PlayerAges.ensureBirth(player);
        PlayerAges.copyBirth(server, pid, aid);
        LifeRegistry.get(server).recordDeath(aid, com.maitreyoshi.mcavie.calendar.WorldCalendar.now(deathWorld).dayIndex(),
                com.maitreyoshi.mcavie.calendar.WorldCalendar.exactCalendarDay(deathWorld));
        bury(deathWorld, deathPos, aid, oldName, oldGender, oldLook);

        // 3. Le joueur reprend la fiche du corps : parents, enfants, conjoint.
        FamilyTreeNode body = tree.getOrCreate(villager);
        Optional<FamilyTreeNode> bodyFather = tree.getOrEmpty(body.father());
        Optional<FamilyTreeNode> bodyMother = tree.getOrEmpty(body.mother());
        body.removeFather();
        body.removeMother();
        bodyFather.ifPresent(self::setFather);
        bodyMother.ifPresent(self::setMother);
        moveChildren(tree, body, self);
        if (FamilyTreeNode.isValid(body.partner()) && body.getRelationshipState().isMarried()) {
            tree.getOrEmpty(body.partner()).ifPresent(spouse -> {
                spouse.updatePartner(self);
                self.updatePartner(spouse);
            });
        }
        spouses.replace(did, pid);
        self.setGender(body.gender());
        self.setDeceased(false);
        tree.remove(did);
        tree.markDirty();

        // 4. Apparence et nom du corps.
        NbtCompound look = appearance(villager);
        String bodyName = look.getString("villagerName");
        if (bodyName.isBlank()) {
            bodyName = villager.getName().getString();
        }
        self.setName(bodyName);
        data.setEntityData(look);
        data.setEntityDataSet(true);
        for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
            NetworkHandler.sendToPlayer(new PlayerDataMessage(pid, look), other);
        }
        String bodySurname = surnames.get(did);
        if (bodySurname != null && !bodySurname.isBlank()) {
            Surnames.setPlayerSurname(player, bodySurname, true);
        }
        String surname = surnames.get(pid);
        SurnameNetwork.sendOwnSurname(player, surname == null ? "" : surname);

        // le joueur a désormais l'âge du corps
        int bodyYears = Aging.years(villager);
        if (LifeRegistry.get(server).getBirthDay(did) != null) {
            PlayerAges.copyBirth(server, did, pid);
        } else if (bodyYears >= 0) {
            PlayerAges.setAge(player, bodyYears);
        }

        // 5. Le PNJ disparaît sans mourir.
        villager.getResidency().getHomeVillage().ifPresent(v -> v.removeResident(villager));
        BedClaims.release(server, did);
        VillagerTrackerManager.get(server.getOverworld()).remove(did);
        villager.discard();

        player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 200, 4, false, false));
        bodyWorld.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.6f, 0.7f);

        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(bodyName);
        buf.writeBoolean(RebirthConfig.get().wakeUpCinematic);
        buf.writeBoolean(body.gender() == Gender.FEMALE);
        // titre de chapitre : génération, nom complet, âge
        buf.writeVarInt(LifeRegistry.get(server).nextGeneration(pid));
        String shownSurname = bodySurname == null || bodySurname.isBlank() ? "" : SurnameText.display(bodySurname, body.gender());
        buf.writeString(SurnameText.withSurname(SurnameText.firstName(bodyName, shownSurname), shownSurname));
        buf.writeVarInt(PlayerAges.years(player));
        ServerPlayNetworking.send(player, WAKE, buf);
        MCAVie.LOGGER.info("{} renaît dans {} ({})", oldName, bodyName, did);
    }

    private static void moveChildren(FamilyTree tree, FamilyTreeNode from, FamilyTreeNode to) {
        for (UUID childId : new ArrayList<>(from.children())) {
            tree.getOrEmpty(childId).ifPresent(child -> {
                if (from.id().equals(child.father())) {
                    child.setFather(to);
                }
                if (from.id().equals(child.mother())) {
                    child.setMother(to);
                }
            });
        }
        from.children().clear();
        tree.markDirty();
    }

    /** Tombe de l'ancien personnage : un PNJ à son image, ressuscitable comme les autres. */
    private static void bury(ServerWorld world, BlockPos deathPos, UUID id, String name, Gender gender, @Nullable NbtCompound look) {
        VillagerEntityMCA body = (gender == Gender.FEMALE ? EntitiesMCA.FEMALE_VILLAGER : EntitiesMCA.MALE_VILLAGER).get().create(world);
        if (body == null) {
            return;
        }
        if (look != null) {
            NbtCompound copy = look.copy();
            copy.remove("Inventory");
            body.readCustomDataFromNbt(copy);
        }
        body.setUuid(id);
        body.setName(name);
        body.refreshPositionAndAngles(deathPos, 0, 0);
        Optional<BlockPos> spot = TombstonePlacement.findSpot(world, deathPos).or(() -> TombstonePlacement.surface(world, deathPos));
        if (spot.isEmpty()) {
            return;
        }
        BlockPos pos = spot.get();
        Block tomb = TombstoneBlocks.forTier(TombstoneDetails.tierOf(body, world));
        world.setBlockState(pos, tomb.getDefaultState());
        if (world.getBlockEntity(pos) instanceof TombstoneBlock.Data data) {
            data.setEntity(body);
        }
    }
}
