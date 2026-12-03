package com.maitreyoshi.mcavie.life;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import net.conczin.mca.server.world.data.VillageManager;

/** Fantôme d'un défunt : se promène la nuit autour de son autel, intouchable, et s'efface à l'aube. */
public class GhostEntity extends PathAwareEntity {
    private static final TrackedData<NbtCompound> LOOK = DataTracker.registerData(GhostEntity.class, TrackedDataHandlerRegistry.NBT_COMPOUND);
    public static final int RANGE = 48;
    private static final int TALKS = 18;
    private static final int ALONE = 18;
    private static final int PLACE_LINES = 4;
    private static final int PLAYER_LINES = 5;
    private static final int FEAR_LINES = 8;
    private static final int FAMILY_LINES = 6;
    private static final String[] PLACES = {"home", "work", "center"};
    private static final int[] PLACE_WEIGHTS = {3, 2, 2};
    private static final int AROUND = 12;
    private static final int SEEN_RANGE = 10;
    private static final long SEEN_GAP = 3600L;
    private static final java.util.Map<UUID, Long> SEEN = new java.util.HashMap<>();
    private static final SoundEvent[] WHISPERS = {SoundEvents.ENTITY_VILLAGER_AMBIENT, SoundEvents.ENTITY_ALLAY_AMBIENT_WITHOUT_ITEM,
            SoundEvents.ENTITY_WANDERING_TRADER_AMBIENT, SoundEvents.PARTICLE_SOUL_ESCAPE};

    @Nullable
    private Vec3d drift;
    @Nullable
    private Vec3d lastSpot;
    @Nullable
    private String reply;
    private int replyAt;
    private int talkCooldown = 400;
    @Nullable
    private BlockPos[] anchors;
    private int place = -1;
    private final java.util.Set<UUID> greeted = new java.util.HashSet<>();
    @Nullable
    private java.util.Set<UUID> family;

    @Nullable
    private UUID person;
    @Nullable
    private BlockPos altar;
    /** Corps MCA utilisé pour le rendu côté client. */
    @Nullable
    public Object clientBody;
    @Nullable
    public NbtCompound clientLook;

    public GhostEntity(EntityType<? extends GhostEntity> type, World world) {
        super(type, world);
        setInvulnerable(true);
        setSilent(true);
        setStepHeight(1.0f); // franchit les marches du terrain sur le chemin du village
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.5).add(EntityAttributes.GENERIC_MAX_HEALTH, 20);
    }

    void setup(NbtCompound look, UUID person, BlockPos altar) {
        this.person = person;
        this.altar = altar;
        dataTracker.set(LOOK, look);
        setPositionTarget(altar, RANGE);
    }

    public NbtCompound look() {
        return dataTracker.get(LOOK);
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        dataTracker.startTracking(LOOK, new NbtCompound());
    }

    @Override
    protected void initGoals() {
        goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 6));
        goalSelector.add(4, new LookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        World world = getWorld();
        if (world.isClient) {
            if (random.nextInt(12) == 0) {
                world.addParticle(ParticleTypes.WHITE_ASH, getParticleX(0.6), getRandomBodyY(), getParticleZ(0.6), 0, 0.02, 0);
            }
            return;
        }
        ServerWorld server = (ServerWorld) world;
        if (age == 1) {
            server.spawnParticles(ParticleTypes.SOUL, getX(), getBodyY(0.5), getZ(), 12, 0.3, 0.6, 0.3, 0.02);
        }
        if (isBabyGhost()) {
            // bébé : reste assis au sol, ne parle pas, fait ses petits bruits de bébé MCA
            if (random.nextInt(300) == 0) {
                server.playSound(null, getX(), getEyeY(), getZ(), net.conczin.mca.SoundsMCA.VILLAGER_BABY_LAUGH.get(), SoundCategory.NEUTRAL,
                        0.4f, 0.8f + random.nextFloat() * 0.2f);
            }
        } else {
            hover();
            tickVoice(server);
        }
        if (age % 40 == 0) {
            frighten(server);
        }
        if (age % 20 != 0) {
            return;
        }
        boolean altarGone = altar == null || person == null || world.isChunkLoaded(altar)
                && !(world.getBlockEntity(altar) instanceof GhostAltarBlockEntity be && person.equals(be.person()));
        if (altarGone || !Ghosts.isNight(world)) {
            ((ServerWorld) world).spawnParticles(ParticleTypes.SOUL, getX(), getBodyY(0.5), getZ(), 12, 0.3, 0.6, 0.3, 0.02);
            discard();
        }
    }

    /** Défunt mort au stade bébé MCA (d'après l'âge gardé dans son apparence). */
    public boolean isBabyGhost() {
        NbtCompound look = look();
        return look.contains("Age") && net.conczin.mca.entity.ai.relationship.AgeState.byCurrentAge(look.getInt("Age"))
                == net.conczin.mca.entity.ai.relationship.AgeState.BABY;
    }

    private void tickVoice(ServerWorld server) {
        if (random.nextInt(240) == 0) {
            server.playSound(null, getX(), getEyeY(), getZ(), WHISPERS[random.nextInt(WHISPERS.length)], SoundCategory.NEUTRAL,
                    0.35f, 0.45f + random.nextFloat() * 0.2f);
        }
        if (reply != null && age >= replyAt) {
            say(server, reply);
            reply = null;
        }
        if (age % 20 == 0 && reply == null) {
            PlayerEntity near = server.getClosestPlayer(this, 5);
            if (near != null && !near.isSpectator() && greeted.add(near.getUuid())) {
                say(server, "mca_vie.ghost.player." + random.nextInt(PLAYER_LINES));
                talkCooldown = Math.max(talkCooldown, 300);
                return;
            }
        }
        if (talkCooldown > 0) {
            talkCooldown--;
        } else if (random.nextInt(200) == 0) {
            talk(server);
        }
    }

    private void hover() {
        if (altar == null) {
            return;
        }
        // bloqué (mur plein, falaise) : on change de destination
        if (age % 40 == 0) {
            if (drift != null && lastSpot != null && lastSpot.squaredDistanceTo(getPos()) < 0.1) {
                drift = null;
            }
            lastSpot = getPos();
        }
        if (drift == null || drift.squaredDistanceTo(getX(), drift.y, getZ()) < 1.5 || random.nextInt(600) == 0) {
            drift = random.nextInt(3) == 0 ? null : destination();
            if (drift == null) {
                getMoveControl().moveTo(getX(), getY(), getZ(), 0);
                return;
            }
        }
        if (age % 20 == 0 || !getMoveControl().isMoving()) {
            getMoveControl().moveTo(drift.x, drift.y, drift.z, 0.6);
        }
    }

    private Text name() {
        String json = look().getString("CustomName");
        Text name = json.isEmpty() ? null : Text.Serializer.fromJson(json);
        return name == null ? Text.translatable("entity.mca_vie.ghost") : name;
    }

    private void say(ServerWorld world, String key) {
        Text line = Text.empty().append(Text.literal("   ").styled(st -> st.withInsertion(com.maitreyoshi.mcavie.social.SocialConversation.HEAD_MARKER + getId() + ":" + getUuid())))
                .append(Text.translatable("mca_vie.ghost.line", name(), Text.translatable(key)).formatted(Formatting.GRAY, Formatting.ITALIC));
        world.getPlayers(p -> p.squaredDistanceTo(this) < 16 * 16).forEach(p -> p.sendMessage(line));
        world.playSound(null, getX(), getEyeY(), getZ(), WHISPERS[random.nextInt(WHISPERS.length)], SoundCategory.NEUTRAL, 0.3f, 0.5f);
    }

    private void talk(ServerWorld world) {
        talkCooldown = 600 + random.nextInt(900);
        if (world.getPlayers(p -> p.squaredDistanceTo(this) < 16 * 16).isEmpty()) {
            return;
        }
        GhostEntity other = world.getEntitiesByClass(GhostEntity.class, getBoundingBox().expand(10), g -> g != this && g.reply == null && !g.isBabyGhost())
                .stream().findAny().orElse(null);
        if (other == null) {
            BlockPos spot = place >= 0 && anchors != null ? anchors[place] : null;
            if (spot != null && spot.getSquaredDistance(getPos()) < 14 * 14 && random.nextBoolean()) {
                say(world, "mca_vie.ghost.place." + PLACES[place] + "." + random.nextInt(PLACE_LINES));
                return;
            }
            say(world, "mca_vie.ghost.alone." + random.nextInt(ALONE));
            return;
        }
        int n = random.nextInt(TALKS);
        say(world, "mca_vie.ghost.talk." + n + ".a");
        getLookControl().lookAt(other);
        other.getLookControl().lookAt(this);
        other.reply = "mca_vie.ghost.talk." + n + ".b";
        other.replyAt = other.age + 50 + random.nextInt(30);
        other.talkCooldown = Math.max(other.talkCooldown, 400);
    }

    public static boolean natural(net.minecraft.block.BlockState state) {
        return state.isIn(net.minecraft.registry.tag.BlockTags.BASE_STONE_OVERWORLD) || state.isIn(net.minecraft.registry.tag.BlockTags.DIRT)
                || state.isIn(net.minecraft.registry.tag.BlockTags.SAND) || state.isIn(net.minecraft.registry.tag.BlockTags.BASE_STONE_NETHER)
                || state.isIn(net.minecraft.registry.tag.BlockTags.NYLIUM) || state.isIn(net.minecraft.registry.tag.BlockTags.SNOW)
                || state.isIn(net.minecraft.registry.tag.BlockTags.ICE) || state.isIn(net.minecraft.registry.tag.BlockTags.TERRACOTTA)
                || state.isOf(net.minecraft.block.Blocks.GRAVEL) || state.isOf(net.minecraft.block.Blocks.CLAY) || state.isOf(net.minecraft.block.Blocks.BEDROCK)
                || state.isOf(net.minecraft.block.Blocks.SANDSTONE) || state.isOf(net.minecraft.block.Blocks.RED_SANDSTONE)
                || state.isIn(net.minecraft.registry.tag.BlockTags.COAL_ORES) || state.isIn(net.minecraft.registry.tag.BlockTags.IRON_ORES)
                || state.isIn(net.minecraft.registry.tag.BlockTags.COPPER_ORES);
    }

    /** Les lieux de sa vie : sa maison, son travail, le centre du village. */
    private BlockPos[] anchors(ServerWorld server) {
        if (anchors == null) {
            net.conczin.mca.server.world.data.Village village = VillageManager.get(server).findNearestVillage(altar, 0).orElse(null);
            BlockPos home = spot(Ghosts.HOME);
            if (home == null || home.getSquaredDistance(altar) > 64 * 64) {
                home = altar;
            }
            BlockPos work = spot(Ghosts.WORK);
            if (work != null && work.getSquaredDistance(home) > 128 * 128) {
                work = null;
            }
            BlockPos center = village == null ? null : new BlockPos(village.getCenter());
            anchors = new BlockPos[]{home, work, center};
        }
        return anchors;
    }

    @Nullable
    private BlockPos spot(String key) {
        int[] pos = look().getIntArray(key);
        return pos.length == 3 ? new BlockPos(pos[0], pos[1], pos[2]) : null;
    }

    /** Un point où il peut se tenir, autour d'un des lieux de sa vie ; null si rien trouvé. */
    @Nullable
    private Vec3d destination() {
        if (!(getWorld() instanceof ServerWorld server)) {
            return null;
        }
        BlockPos[] spots = anchors(server);
        int total = 0;
        for (int i = 0; i < spots.length; i++) {
            total += spots[i] == null ? 0 : PLACE_WEIGHTS[i];
        }
        int roll = random.nextInt(total);
        int pick = 0;
        for (int i = 0; i < spots.length; i++) {
            if (spots[i] == null) {
                continue;
            }
            pick = i;
            roll -= PLACE_WEIGHTS[i];
            if (roll < 0) {
                break;
            }
        }
        place = pick;
        BlockPos anchor = spots[pick];
        int feet = net.minecraft.util.math.MathHelper.floor(getY() + 0.01);
        for (int tries = 0; tries < 10; tries++) {
            int x = anchor.getX() - AROUND + random.nextInt(AROUND * 2 + 1);
            int z = anchor.getZ() - AROUND + random.nextInt(AROUND * 2 + 1);
            if (!getWorld().isChunkLoaded(new BlockPos(x, feet, z))) {
                continue;
            }
            // d'abord à la hauteur du lieu (étages, rues), puis à la sienne, sinon à la surface
            for (int base : new int[]{anchor.getY(), feet}) {
                for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3}) {
                    BlockPos p = new BlockPos(x, base + dy, z);
                    if (standable(p)) {
                        return Vec3d.ofBottomCenter(p);
                    }
                }
            }
            BlockPos top = getWorld().getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (standable(top)) {
                return Vec3d.ofBottomCenter(top);
            }
        }
        return null;
    }

    /** Les vivants réveillés qui le voient : peur et fuite, ou émotion pour ses proches. */
    private void frighten(ServerWorld server) {
        if (person == null) {
            return;
        }
        long now = server.getTime();
        for (net.conczin.mca.entity.VillagerEntityMCA villager : server.getEntitiesByClass(net.conczin.mca.entity.VillagerEntityMCA.class,
                getBoundingBox().expand(SEEN_RANGE), v -> v.isAlive() && !v.isSleeping() && !v.isBaby() && v.canSee(this))) {
            Long last = SEEN.get(villager.getUuid());
            if (last != null && now - last < SEEN_GAP) {
                continue;
            }
            SEEN.put(villager.getUuid(), now);
            villager.getLookControl().lookAt(this);
            if (family(server).contains(villager.getUuid())) {
                com.maitreyoshi.mcavie.social.SocialConversation.remark(server, villager,
                        Text.translatable("chat.mca_vie.ghost_seen.family." + random.nextInt(FAMILY_LINES), name()));
            } else {
                com.maitreyoshi.mcavie.social.SocialConversation.remark(server, villager,
                        Text.translatable("chat.mca_vie.ghost_seen.fear." + random.nextInt(FEAR_LINES), name()));
                Vec3d away = net.minecraft.entity.ai.NoPenaltyTargeting.findFrom(villager, 12, 5, getPos());
                if (away != null) {
                    villager.getBrain().remember(net.minecraft.entity.ai.brain.MemoryModuleType.WALK_TARGET,
                            new net.minecraft.entity.ai.brain.WalkTarget(away, 0.9f, 1));
                }
            }
            break;
        }
        if (SEEN.size() > 512) {
            SEEN.values().removeIf(time -> now - time > SEEN_GAP);
        }
    }

    private java.util.Set<UUID> family(ServerWorld server) {
        if (family == null) {
            java.util.Set<UUID> close = new java.util.HashSet<>();
            net.conczin.mca.server.world.data.FamilyTree.get(server.getServer().getOverworld()).getOrEmpty(person).ifPresent(node -> {
                close.addAll(node.children());
                close.addAll(node.siblings());
                node.getParents().forEach(parent -> close.add(parent.id()));
                if (net.conczin.mca.server.world.data.FamilyTreeNode.isValid(node.partner())) {
                    close.add(node.partner());
                }
            });
            family = close;
        }
        return family;
    }

    private boolean empty(BlockPos pos) {
        World world = getWorld();
        return world.getBlockState(pos).getCollisionShape(world, pos).isEmpty();
    }

    /** Pieds et tête libres, sol juste dessous (ou une marche plus bas). */
    private boolean standable(BlockPos feet) {
        return empty(feet) && empty(feet.up()) && (!empty(feet.down()) || !empty(feet.down(2)));
    }

    private boolean openWithin(BlockPos column, net.minecraft.util.math.Direction dir) {
        for (int k = 1; k <= 3; k++) {
            if (standable(column.offset(dir, k))) {
                return true;
            }
        }
        return false;
    }

    private final java.util.Map<Long, Boolean> wallCache = new java.util.HashMap<>();
    private int wallCacheAge = -1;

    /**
     * Murs des bâtiments traversables seulement s'ils sont minces (2 blocs max) avec un espace libre de chaque côté ;
     * le sol sous ses pieds, le décor naturel et les masses pleines restent solides.
     */
    public boolean passesThrough(net.minecraft.block.BlockState state, BlockPos pos) {
        if (pos.getY() + 0.5 <= getY() || natural(state)) {
            return false;
        }
        if (wallCacheAge != age) {
            wallCache.clear();
            wallCacheAge = age;
        }
        return wallCache.computeIfAbsent(pos.asLong(), key -> {
            BlockPos column = new BlockPos(pos.getX(), net.minecraft.util.math.MathHelper.floor(getY() + 0.01), pos.getZ());
            for (net.minecraft.util.math.Direction dir : new net.minecraft.util.math.Direction[]{net.minecraft.util.math.Direction.EAST, net.minecraft.util.math.Direction.SOUTH}) {
                if (openWithin(column, dir) && openWithin(column, dir.getOpposite())) {
                    return true;
                }
            }
            return false;
        });
    }

    @Override
    public boolean isInsideWall() {
        return false;
    }

    // Intouchable : on le traverse, on ne peut ni le frapper ni lui parler.
    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushAway(Entity entity) {
    }

    @Override
    protected void tickCramming() {
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return source.isOf(net.minecraft.entity.damage.DamageTypes.OUT_OF_WORLD) && super.damage(source, amount);
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        return ActionResult.PASS;
    }

    @Override
    public boolean canBeLeashedBy(PlayerEntity player) {
        return false;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource source) {
        return false;
    }

    // Jamais sauvegardé : l'autel le fait revenir chaque nuit.
    @Override
    public boolean saveNbt(NbtCompound nbt) {
        return false;
    }

    @Override
    public boolean saveSelfNbt(NbtCompound nbt) {
        return false;
    }
}
