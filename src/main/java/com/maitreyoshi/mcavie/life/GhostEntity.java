package com.maitreyoshi.mcavie.life;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Fantôme d'un défunt : se promène la nuit autour de son autel, intouchable, et s'efface à l'aube. */
public class GhostEntity extends PathfinderMob {
    private static final EntityDataAccessor<String> LOOK = SynchedEntityData.defineId(GhostEntity.class, EntityDataSerializers.STRING);
    @Nullable
    private CompoundTag lookCache;
    private String lookCacheKey = "";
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
    private static final SoundEvent[] WHISPERS = {SoundEvents.VILLAGER_AMBIENT, SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM,
            SoundEvents.WANDERING_TRADER_AMBIENT, SoundEvents.SOUL_ESCAPE.value()};

    @Nullable
    private Vec3 drift;
    @Nullable
    private Vec3 lastSpot;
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
    public CompoundTag clientLook;

    public GhostEntity(EntityType<? extends GhostEntity> type, Level world) {
        super(type, world);
        setInvulnerable(true);
        setSilent(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.MAX_HEALTH, 20).add(Attributes.STEP_HEIGHT, 1.0);
    }

    void setup(CompoundTag look, UUID person, BlockPos altar) {
        this.person = person;
        this.altar = altar;
        entityData.set(LOOK, look.toString());
        restrictTo(altar, RANGE);
    }

    public CompoundTag look() {
        String snbt = entityData.get(LOOK);
        if (lookCache == null || !snbt.equals(lookCacheKey)) {
            try {
                lookCache = snbt.isEmpty() ? new CompoundTag() : net.minecraft.nbt.TagParser.parseTag(snbt);
            } catch (Exception e) {
                lookCache = new CompoundTag();
            }
            lookCacheKey = snbt;
        }
        return lookCache;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOOK, "");
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new net.minecraft.world.entity.ai.goal.FloatGoal(this));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 6));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        Level world = level();
        if (world.isClientSide()) {
            if (random.nextInt(12) == 0) {
                world.addParticle(ParticleTypes.WHITE_ASH, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.02, 0);
            }
            return;
        }
        ServerLevel server = (ServerLevel) world;
        if (tickCount == 1) {
            server.sendParticles(ParticleTypes.SOUL, getX(), getY(0.5), getZ(), 12, 0.3, 0.6, 0.3, 0.02);
        }
        if (isBabyGhost()) {
            if (random.nextInt(300) == 0) {
                server.playSound(null, getX(), getEyeY(), getZ(), net.conczin.mca.registry.SoundsMCA.VILLAGER_BABY_LAUGH, SoundSource.NEUTRAL,
                        0.4f, 0.8f + random.nextFloat() * 0.2f);
            }
        } else {
            hover();
            tickVoice(server);
        }
        if (tickCount % 40 == 0) {
            frighten(server);
        }
        if (tickCount % 20 != 0) {
            return;
        }
        boolean altarGone = altar == null || person == null || world.hasChunkAt(altar)
                && !(world.getBlockEntity(altar) instanceof GhostAltarBlockEntity be && person.equals(be.person()));
        if (altarGone || !Ghosts.isNight(world)) {
            ((ServerLevel) world).sendParticles(ParticleTypes.SOUL, getX(), getY(0.5), getZ(), 12, 0.3, 0.6, 0.3, 0.02);
            discard();
        }
    }

    /** Défunt mort au stade bébé MCA (d'après l'âge gardé dans son apparence). */
    public boolean isBabyGhost() {
        CompoundTag look = look();
        return look.contains("Age") && net.conczin.mca.entity.ai.relationship.AgeState.byCurrentAge(com.maitreyoshi.mcavie.util.Nbt.getInt(look, "Age", 0))
                == net.conczin.mca.entity.ai.relationship.AgeState.BABY;
    }

    private void tickVoice(ServerLevel server) {
        if (random.nextInt(240) == 0) {
            server.playSound(null, getX(), getEyeY(), getZ(), WHISPERS[random.nextInt(WHISPERS.length)], SoundSource.NEUTRAL,
                    0.35f, 0.45f + random.nextFloat() * 0.2f);
        }
        if (reply != null && tickCount >= replyAt) {
            say(server, reply);
            reply = null;
        }
        if (tickCount % 20 == 0 && reply == null) {
            Player near = server.getNearestPlayer(this, 5);
            if (near != null && !near.isSpectator() && greeted.add(near.getUUID())) {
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
        if (tickCount % 40 == 0) {
            if (drift != null && lastSpot != null && lastSpot.distanceToSqr(position()) < 0.1) {
                drift = null;
            }
            lastSpot = position();
        }
        if (drift == null || drift.distanceToSqr(getX(), drift.y, getZ()) < 1.5 || random.nextInt(600) == 0) {
            drift = random.nextInt(3) == 0 ? null : destination();
            if (drift == null) {
                getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
                return;
            }
        }
        if (tickCount % 20 == 0 || !getMoveControl().hasWanted()) {
            getMoveControl().setWantedPosition(drift.x, drift.y, drift.z, 0.6);
        }
    }

    private Component name() {
        String json = com.maitreyoshi.mcavie.util.Nbt.getString(look(), "CustomName", "");
        Component name = null;
        if (!json.isEmpty()) {
            try {
                name = Component.Serializer.fromJson(json, net.minecraft.core.RegistryAccess.EMPTY);
            } catch (RuntimeException e) {
                name = null;
            }
        }
        return name == null ? Component.translatable("entity.mca_vie.ghost") : name;
    }

    private void say(ServerLevel world, String key) {
        Component line = Component.empty().append(Component.literal("   ").withStyle(st -> st.withInsertion(com.maitreyoshi.mcavie.social.SocialConversation.HEAD_MARKER + getId() + ":" + getUUID())))
                .append(Component.translatable("mca_vie.ghost.line", name(), Component.translatable(key)).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        world.getPlayers(p -> p.distanceToSqr(this) < 16 * 16).forEach(p -> p.sendSystemMessage(line));
        world.playSound(null, getX(), getEyeY(), getZ(), WHISPERS[random.nextInt(WHISPERS.length)], SoundSource.NEUTRAL, 0.3f, 0.5f);
    }

    private void talk(ServerLevel world) {
        talkCooldown = 600 + random.nextInt(900);
        if (world.getPlayers(p -> p.distanceToSqr(this) < 16 * 16).isEmpty()) {
            return;
        }
        GhostEntity other = world.getEntitiesOfClass(GhostEntity.class, getBoundingBox().inflate(10), g -> g != this && g.reply == null && !g.isBabyGhost())
                .stream().findAny().orElse(null);
        if (other == null) {
            BlockPos spot = place >= 0 && anchors != null ? anchors[place] : null;
            if (spot != null && spot.distToCenterSqr(position()) < 14 * 14 && random.nextBoolean()) {
                say(world, "mca_vie.ghost.place." + PLACES[place] + "." + random.nextInt(PLACE_LINES));
                return;
            }
            say(world, "mca_vie.ghost.alone." + random.nextInt(ALONE));
            return;
        }
        int n = random.nextInt(TALKS);
        say(world, "mca_vie.ghost.talk." + n + ".a");
        getLookControl().setLookAt(other);
        other.getLookControl().setLookAt(this);
        other.reply = "mca_vie.ghost.talk." + n + ".b";
        other.replyAt = other.tickCount + 50 + random.nextInt(30);
        other.talkCooldown = Math.max(other.talkCooldown, 400);
    }

    public static boolean natural(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || state.is(net.minecraft.tags.BlockTags.DIRT)
                || state.is(net.minecraft.tags.BlockTags.SAND) || state.is(net.minecraft.tags.BlockTags.BASE_STONE_NETHER)
                || state.is(net.minecraft.tags.BlockTags.NYLIUM) || state.is(net.minecraft.tags.BlockTags.SNOW)
                || state.is(net.minecraft.tags.BlockTags.ICE) || state.is(net.minecraft.tags.BlockTags.TERRACOTTA)
                || state.is(net.minecraft.world.level.block.Blocks.GRAVEL) || state.is(net.minecraft.world.level.block.Blocks.CLAY) || state.is(net.minecraft.world.level.block.Blocks.BEDROCK)
                || state.is(net.minecraft.world.level.block.Blocks.SANDSTONE) || state.is(net.minecraft.world.level.block.Blocks.RED_SANDSTONE)
                || state.is(net.minecraft.tags.BlockTags.COAL_ORES) || state.is(net.minecraft.tags.BlockTags.IRON_ORES)
                || state.is(net.minecraft.tags.BlockTags.COPPER_ORES);
    }

    /** Les lieux de sa vie : sa maison, son travail, le centre du village. */
    private BlockPos[] anchors(ServerLevel server) {
        if (anchors == null) {
            net.conczin.mca.server.world.data.Village village = VillageManager.get(server).findNearestVillage(altar, 0).orElse(null);
            BlockPos home = spot(Ghosts.HOME);
            if (home == null || home.distSqr(altar) > 64 * 64) {
                home = altar;
            }
            BlockPos work = spot(Ghosts.WORK);
            if (work != null && work.distSqr(home) > 128 * 128) {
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
    private Vec3 destination() {
        if (!(level() instanceof ServerLevel server)) {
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
        int feet = net.minecraft.util.Mth.floor(getY() + 0.01);
        for (int tries = 0; tries < 10; tries++) {
            int x = anchor.getX() - AROUND + random.nextInt(AROUND * 2 + 1);
            int z = anchor.getZ() - AROUND + random.nextInt(AROUND * 2 + 1);
            if (!level().hasChunkAt(new BlockPos(x, feet, z))) {
                continue;
            }
            // d'abord à la hauteur du lieu (étages, rues), puis à la sienne, sinon à la surface
            for (int base : new int[]{anchor.getY(), feet}) {
                for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3}) {
                    BlockPos p = new BlockPos(x, base + dy, z);
                    if (standable(p)) {
                        return Vec3.atBottomCenterOf(p);
                    }
                }
            }
            BlockPos top = level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (standable(top)) {
                return Vec3.atBottomCenterOf(top);
            }
        }
        return null;
    }

    /** Les vivants réveillés qui le voient : peur et fuite, ou émotion pour ses proches. */
    private void frighten(ServerLevel server) {
        if (person == null) {
            return;
        }
        long now = server.getGameTime();
        for (net.conczin.mca.entity.VillagerEntityMCA villager : server.getEntitiesOfClass(net.conczin.mca.entity.VillagerEntityMCA.class,
                getBoundingBox().inflate(SEEN_RANGE), v -> v.isAlive() && !v.isSleeping() && !v.isBaby() && v.hasLineOfSight(this))) {
            Long last = SEEN.get(villager.getUUID());
            if (last != null && now - last < SEEN_GAP) {
                continue;
            }
            SEEN.put(villager.getUUID(), now);
            villager.getLookControl().setLookAt(this);
            if (family(server).contains(villager.getUUID())) {
                com.maitreyoshi.mcavie.social.SocialConversation.remark(server, villager,
                        Component.translatable("chat.mca_vie.ghost_seen.family." + random.nextInt(FAMILY_LINES), name()));
            } else {
                com.maitreyoshi.mcavie.social.SocialConversation.remark(server, villager,
                        Component.translatable("chat.mca_vie.ghost_seen.fear." + random.nextInt(FEAR_LINES), name()));
                Vec3 away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(villager, 12, 5, position());
                if (away != null) {
                    villager.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET,
                            new net.minecraft.world.entity.ai.memory.WalkTarget(away, 0.9f, 1));
                }
            }
            break;
        }
        if (SEEN.size() > 512) {
            SEEN.values().removeIf(time -> now - time > SEEN_GAP);
        }
    }

    private java.util.Set<UUID> family(ServerLevel server) {
        if (family == null) {
            java.util.Set<UUID> close = new java.util.HashSet<>();
            net.conczin.mca.server.world.data.FamilyTree.get(server.getServer().overworld()).getOrEmpty(person).ifPresent(node -> {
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
        Level world = level();
        return world.getBlockState(pos).getCollisionShape(world, pos).isEmpty();
    }

    /** Pieds et tête libres, sol juste dessous (ou une marche plus bas). */
    private boolean standable(BlockPos feet) {
        return empty(feet) && empty(feet.above()) && (!empty(feet.below()) || !empty(feet.below(2)));
    }

    private boolean openWithin(BlockPos column, net.minecraft.core.Direction dir) {
        for (int k = 1; k <= 3; k++) {
            if (standable(column.relative(dir, k))) {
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
    public boolean passesThrough(net.minecraft.world.level.block.state.BlockState state, BlockPos pos) {
        if (pos.getY() + 0.5 <= getY() || natural(state)) {
            return false;
        }
        if (wallCacheAge != tickCount) {
            wallCache.clear();
            wallCacheAge = tickCount;
        }
        return wallCache.computeIfAbsent(pos.asLong(), key -> {
            BlockPos column = new BlockPos(pos.getX(), net.minecraft.util.Mth.floor(getY() + 0.01), pos.getZ());
            for (net.minecraft.core.Direction dir : new net.minecraft.core.Direction[]{net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.SOUTH}) {
                if (openWithin(column, dir) && openWithin(column, dir.getOpposite())) {
                    return true;
                }
            }
            return false;
        });
    }

    @Override
    public boolean isInWall() {
        return false;
    }

    // Intouchable : on le traverse, on ne peut ni le frapper ni lui parler.
    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD) && super.hurt(source, amount);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float damageMultiplier, DamageSource source) {
        return false;
    }

    // Jamais sauvegardé : l'autel le fait revenir chaque nuit.
    @Override
    public boolean save(CompoundTag output) {
        return false;
    }

    @Override
    public boolean saveAsPassenger(CompoundTag output) {
        return false;
    }
}
