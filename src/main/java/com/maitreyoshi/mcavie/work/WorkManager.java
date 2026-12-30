package com.maitreyoshi.mcavie.work;

import com.maitreyoshi.mcavie.compat.Nbt;
import com.maitreyoshi.mcavie.aging.AgingConfig;
import com.maitreyoshi.mcavie.phone.PhoneEmployees;
import com.maitreyoshi.mcavie.village.School;
import com.maitreyoshi.mcavie.village.VillageDecrees;
import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.life.Wellbeing;
import com.maitreyoshi.mcavie.village.VillageJustice;
import com.maitreyoshi.mcavie.village.VillageMarket;
import com.maitreyoshi.mcavie.work.block.WorkBlocks;
import com.maitreyoshi.mcavie.work.block.WorkstationBlock;
import com.maitreyoshi.mcavie.work.block.WorkstationBlockEntity;
import com.maitreyoshi.mcavie.work.tasks.DepositTask;
import com.maitreyoshi.mcavie.compat.ServerEntityEvents;
import com.maitreyoshi.mcavie.compat.ServerLifecycleEvents;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.ActivitiesMCA;
import net.conczin.mca.entity.ai.Chore;
import net.conczin.mca.entity.ai.MoveState;
import net.conczin.mca.entity.ai.relationship.AgeState;
import net.conczin.mca.server.world.data.FamilyTreeNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import com.maitreyoshi.mcavie.life.LifeCycle;
import com.maitreyoshi.mcavie.life.LifeRegistry;
import net.conczin.mca.registry.ProfessionsMCA;
import java.time.DayOfWeek;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class WorkManager {
    public static final int START_HOUR = 8;
    public static final int END_HOUR = 18;
    public static final int APPRENTICE_AGE = 14;
    private static final int ADULT_AGE = 18;
    private static final int[] LEVEL_THRESHOLDS = {0, 50, 150, 350, 700};
    private static final String TOOL_KEY = "better_mca_tool";

    private static final Map<UUID, Boolean> WORKING = new ConcurrentHashMap<>();
    private static final Map<UUID, WorkStatus> STATUS = new ConcurrentHashMap<>();
    private static final Map<UUID, WorkGesture> GESTURE = new ConcurrentHashMap<>();
    private static UUID cachedUuid;
    private static long cachedTime;
    private static WorkRegistry.Record cachedRecord;

    private WorkManager() {
    }

    public static boolean isWorkTime(Level world) {
        WorldCalendar.CalendarDate date = WorldCalendar.now(world);
        return WorldCalendar.rhythmDay(date) != DayOfWeek.SUNDAY && date.hour() >= START_HOUR && date.hour() < END_HOUR;
    }

    public static boolean isWorking(VillagerEntityMCA villager) {
        return WORKING.getOrDefault(villager.getUUID(), false);
    }

    public static WorkStatus getStatus(VillagerEntityMCA villager) {
        return STATUS.getOrDefault(villager.getUUID(), WorkStatus.SEARCHING);
    }

    public static void setStatus(VillagerEntityMCA villager, WorkStatus status) {
        if (STATUS.put(villager.getUUID(), status) != status) {
            WorkNetwork.sendJobInfo(villager);
        }
    }

    public static WorkGesture getGesture(VillagerEntityMCA villager) {
        return GESTURE.getOrDefault(villager.getUUID(), WorkGesture.NONE);
    }

    public static void setGesture(VillagerEntityMCA villager, WorkGesture gesture) {
        if (GESTURE.getOrDefault(villager.getUUID(), WorkGesture.NONE) != gesture) {
            GESTURE.put(villager.getUUID(), gesture);
            WorkNetwork.sendJobInfo(villager);
        }
    }

    public static Job getJob(VillagerEntityMCA villager) {
        if (villager.level() instanceof ServerLevel world) {
            return WorkRegistry.get(world.getServer()).getJob(villager.getUUID());
        }
        return Job.NONE;
    }

    public static WorkRegistry.Record getRecord(VillagerEntityMCA villager) {
        return WorkRegistry.get(((ServerLevel) villager.level()).getServer()).getOrCreate(villager.getUUID());
    }

    @Nullable
    public static WorkRegistry.Record findRecord(VillagerEntityMCA villager) {
        if (villager.level() instanceof ServerLevel world) {
            long time = world.getGameTime();
            if (cachedRecord != null && time == cachedTime && villager.getUUID().equals(cachedUuid)) {
                return cachedRecord;
            }
            WorkRegistry.Record record = WorkRegistry.get(world.getServer()).get(villager.getUUID());
            if (record != null) {
                cachedUuid = villager.getUUID();
                cachedTime = time;
                cachedRecord = record;
            }
            return record;
        }
        return null;
    }

    public static void markDirty(VillagerEntityMCA villager) {
        if (villager.level() instanceof ServerLevel world) {
            WorkRegistry.get(world.getServer()).setDirty();
        }
    }

    public record Zone(BlockPos center, int radius) {
        public boolean contains(BlockPos pos) {
            return center.distSqr(pos) <= (double) radius * radius;
        }
    }

    public static void dropDepotOutsideZone(WorkRegistry.Record record) {
        if (record.depot != null && record.center != null && !new Zone(record.center, record.radius).contains(record.depot)) {
            record.depot = null;
            record.depotDimension = null;
        }
    }

    public static Zone getZone(VillagerEntityMCA villager) {
        WorkRegistry.Record record = findRecord(villager);
        BlockPos center = record != null && record.center != null ? record.center : villager.blockPosition();
        return new Zone(center, record != null ? record.radius : WorkRegistry.DEFAULT_RADIUS);
    }

    public static BlockPos getCenter(VillagerEntityMCA villager) {
        return getZone(villager).center();
    }

    public static boolean isInZone(VillagerEntityMCA villager, BlockPos pos) {
        return getZone(villager).contains(pos);
    }

    public static void update(VillagerEntityMCA villager) {
        if (!(villager.level() instanceof ServerLevel world)) {
            return;
        }
        int age = ageInYears(villager, world);
        updateCareer(villager, world, age);

        WorkRegistry.Record employee = findRecord(villager);
        if (employee != null) {
            PhoneEmployees.update(villager, world, employee);
        }
        Job job = WorkRegistry.get(world.getServer()).getJob(villager.getUUID());
        syncProfession(villager, job);
        WorkRegistry.Record work = findRecord(villager);
        boolean hasWorkstation = work != null && work.depot != null;
        if (job.isCraft() && !hasWorkstation && (world.getGameTime() / 20 + villager.getId()) % 5 == 0) {
            hasWorkstation = linkNearestWorkstation(villager, world, getRecord(villager));
        }
        boolean teaching = School.isTeaching(villager);
        boolean shouldWork = job.isCraft()
                && hasWorkstation
                && (AgeState.byCurrentAge(villager.getAge()) == AgeState.ADULT || age >= APPRENTICE_AGE)
                && isWorkTime(world)
                && !VillageMarket.isMarketDayFor(villager, world)
                && !VillageJustice.isImprisoned(villager)
                && !villager.isSleeping()
                && !Wellbeing.isSick(world, villager.getUUID())
                && villager.getVillagerBrain().getCurrentJob() == Chore.NONE
                && villager.getVillagerBrain().getMoveState() == MoveState.MOVE
                && !villager.getVillagerBrain().isPanicking()
                && (!DepositTask.isBlocked(world, villager) || teaching);

        if (!shouldWork && job.isCraft()) {
            setStatus(villager, !hasWorkstation ? WorkStatus.NO_WORKSTATION
                    : DepositTask.isBlocked(world, villager) ? WorkStatus.INVENTORY_FULL : WorkStatus.SEARCHING);
        }
        boolean wasWorking = isWorking(villager);
        if (shouldWork == wasWorking) {
            if (!shouldWork && isMarkedTool(villager.getMainHandItem())) {
                putToolAway(villager);
            }
            return;
        }
        WORKING.put(villager.getUUID(), shouldWork);
        if (shouldWork) {
            STATUS.put(villager.getUUID(), WorkStatus.SEARCHING);
        }
        WorkNetwork.sendJobInfo(villager);

        if (shouldWork) {
            if (!villager.getBrain().isActive(ActivitiesMCA.GRIEVE)) {
                villager.getBrain().setActiveActivityIfPossible(ActivitiesMCA.CHORE);
            }
            giveTool(villager, job);
        } else {
            villager.getBrain().setActiveActivityIfPossible(Activity.IDLE);
            putToolAway(villager);
        }
    }

    public static void giveTool(VillagerEntityMCA villager, Job job) {
        ItemStack hand = villager.getMainHandItem();
        if (job == Job.MINER && isMarkedTool(hand) && hand.is(ItemTags.PICKAXES)) {
            return;
        }
        giveTool(villager, job.tool());
    }

    public static void giveTool(VillagerEntityMCA villager, ItemStack tool) {
        ItemStack hand = villager.getMainHandItem();
        if (tool.isEmpty() || (hand.is(tool.getItem())
                && java.util.Objects.equals(hand.getEnchantments(), tool.getEnchantments()))) {
            return;
        }
        ItemStack original = ItemStack.EMPTY;
        if (isMarkedTool(hand)) {
            original = originalOf(villager, hand);
        } else if (!hand.isEmpty()) {
            ItemStack rest = villager.getInventory().addItem(hand.copy());
            if (!rest.isEmpty()) {
                villager.setItemInHand(InteractionHand.MAIN_HAND, rest);
                return;
            }
            original = hand.copy();
        }
        CompoundTag mark = new CompoundTag();
        if (!original.isEmpty()) {
            mark.put("held", Nbt.saveStack(original, villager.registryAccess()));
        }
        Nbt.update(tool, tag -> tag.put(TOOL_KEY, mark));
        villager.setItemInHand(InteractionHand.MAIN_HAND, tool);
    }

    public static void putToolAway(VillagerEntityMCA villager) {
        SimpleContainer inventory = villager.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (isMarkedTool(inventory.getItem(i))) {
                inventory.setItem(i, ItemStack.EMPTY);
            }
        }
        ItemStack hand = villager.getMainHandItem();
        if (!isMarkedTool(hand)) {
            return;
        }
        ItemStack original = originalOf(villager, hand);
        ItemStack back = ItemStack.EMPTY;
        for (int i = 0; i < inventory.getContainerSize() && !original.isEmpty(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, original)) {
                back = stack.split(original.getCount());
                break;
            }
        }
        villager.setItemInHand(InteractionHand.MAIN_HAND, back);
    }

    private static boolean isMarkedTool(ItemStack stack) {
        return !stack.isEmpty() && Nbt.hasTag(stack) && Nbt.tag(stack).contains(TOOL_KEY);
    }

    public static boolean isWorkTool(ItemStack stack) {
        return isMarkedTool(stack);
    }

    public static ItemStack heldOriginal(VillagerEntityMCA villager) {
        ItemStack hand = villager.getMainHandItem();
        return isMarkedTool(hand) ? originalOf(villager, hand) : ItemStack.EMPTY;
    }

    private static ItemStack originalOf(VillagerEntityMCA villager, ItemStack tool) {
        CompoundTag mark = Nbt.tag(tool) == null ? null : Nbt.tag(tool).getCompoundOrEmpty(TOOL_KEY);
        return mark == null || !mark.contains("held") ? ItemStack.EMPTY : Nbt.loadStack(mark.getCompoundOrEmpty("held"), villager.registryAccess());
    }

    private static int ageInYears(VillagerEntityMCA villager, ServerLevel world) {
        Long birth = LifeRegistry.get(world.getServer()).getBodyBirthDay(villager.getUUID());
        return birth == null ? -1 : LifeCycle.ageInYears(birth, WorldCalendar.now(world).dayIndex());
    }

    public static String jobRefusal(VillagerEntityMCA villager) {
        if (!(villager.level() instanceof ServerLevel world)) {
            return null;
        }
        int age = ageInYears(villager, world);
        if (age >= AgingConfig.get().retirementAge) {
            return "job.better_mca.refused_old";
        }
        boolean adult = AgeState.byCurrentAge(villager.getAge()) == AgeState.ADULT;
        if (age >= 0 ? age < APPRENTICE_AGE : !adult) {
            return "job.better_mca.refused_young";
        }
        return null;
    }

    private static void updateCareer(VillagerEntityMCA villager, ServerLevel world, int age) {
        if (age < 0) {
            return;
        }
        WorkRegistry registry = WorkRegistry.get(world.getServer());
        WorkRegistry.Record record = registry.get(villager.getUUID());
        Job job = record == null ? Job.NONE : record.job;

        if (age >= AgingConfig.get().retirementAge) {
            if (job != Job.RETIRED && !villager.getBrain().isActive(ActivitiesMCA.GRIEVE)
                    && villager.getBrain().getMemoryInternal(net.conczin.mca.entity.ai.MemoryModuleTypeMCA.MOURNING_SITE).isEmpty()) {
                String profession = villager.getProfessionName();
                String former = job != Job.NONE ? "job.better_mca." + job.id()
                        : profession.equals("mca.none") ? null : "entity.minecraft.villager." + profession;
                if (villager.isGuard() || isSyncedProfession(villager, job)) {
                    villager.setVillagerData(villager.getVillagerData().withProfession(villager.registryAccess(), VillagerProfession.NONE));
                }
                record = registry.getOrCreate(villager.getUUID());
                record.job = Job.RETIRED;
                record.formerJob = former;
                record.employer = null;
                registry.setDirty();
                WorkNetwork.sendJobInfo(villager);
            }
            return;
        }

        if (job == Job.RETIRED) {
            record.job = Job.NONE;
            record.formerJob = null;
            registry.setDirty();
            WorkNetwork.sendJobInfo(villager);
            job = Job.NONE;
        }

        if (age >= APPRENTICE_AGE && age < ADULT_AGE && job == Job.NONE && (record == null || !record.apprenticeChosen)) {
            record = registry.getOrCreate(villager.getUUID());
            record.apprenticeChosen = true;
            record.job = chooseApprenticeship(villager, world);
            record.experience = School.startExperience(record);
            record.level = levelFor(record.experience);
            record.center = villager.blockPosition();
            registry.setDirty();
            WorkNetwork.sendJobInfo(villager);
        }
    }

    private static Job chooseApprenticeship(VillagerEntityMCA villager, ServerLevel world) {
        WorkRegistry registry = WorkRegistry.get(world.getServer());
        FamilyTreeNode node = villager.getRelationships().getFamilyEntry();
        List<Job> parentJobs = new ArrayList<>();
        for (UUID parent : new UUID[]{node.father(), node.mother()}) {
            Job parentJob = registry.getJob(parent);
            if (parentJob.isCraft()) {
                parentJobs.add(parentJob);
            }
        }
        RandomSource random = world.getRandom();
        if (!parentJobs.isEmpty() && random.nextFloat() < 0.6f) {
            return parentJobs.get(random.nextInt(parentJobs.size()));
        }
        Job[] crafts = Arrays.stream(Job.values()).filter(Job::isCraft).toArray(Job[]::new);
        return crafts[random.nextInt(crafts.length)];
    }

    public static int nextLevelExperience(int level) {
        return level >= 1 && level < LEVEL_THRESHOLDS.length ? LEVEL_THRESHOLDS[level] : -1;
    }

    public static int levelExperience(int level) {
        return LEVEL_THRESHOLDS[Math.max(0, Math.min(LEVEL_THRESHOLDS.length - 1, level - 1))];
    }

    public static int levelFor(int experience) {
        int level = 1;
        for (int i = 1; i < LEVEL_THRESHOLDS.length; i++) {
            if (experience >= LEVEL_THRESHOLDS[i]) {
                level = i + 1;
            }
        }
        return level;
    }

    public static void keepWorking(VillagerEntityMCA villager) {
        if ((isWorking(villager) || School.attendance(villager) != null) && !isInDanger(villager)) {
            villager.getBrain().getActiveNonCoreActivity().ifPresent(activity -> {
                if (!activity.equals(ActivitiesMCA.CHORE) && !activity.equals(ActivitiesMCA.GRIEVE)) {
                    villager.getBrain().setActiveActivityIfPossible(ActivitiesMCA.CHORE);
                }
            });
        }
    }

    private static boolean isInDanger(VillagerEntityMCA villager) {
        Brain<?> brain = villager.getBrain();
        return brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE)
                || brain.isActive(Activity.RAID) || brain.isActive(Activity.PRE_RAID);
    }

    @Nullable
    private static VillagerProfession professionFor(Job job) {
        return JobProfessions.of(job);
    }

    private static boolean isSyncedProfession(VillagerEntityMCA villager, Job job) {
        VillagerProfession profession = professionFor(job);
        return profession != null && villager.getProfession() == profession;
    }

    private static void syncProfession(VillagerEntityMCA villager, Job job) {
        VillagerProfession profession = professionFor(job);
        if (profession == null || AgeState.byCurrentAge(villager.getAge()) != AgeState.ADULT) {
            return;
        }
        if (villager.getProfession() != profession) {
            villager.setProfession(profession);
            villager.setVillagerData(villager.getVillagerData().withLevel(1));
            villager.setVillagerXp(0);
        }
        if (villager.getVillagerXp() == 0) {
            villager.setVillagerXp(1);
        }
        WorkRegistry.Record tradeRecord = findRecord(villager);
        if (tradeRecord != null) {
            JobProfessions.syncTradeLevel(villager, job, tradeRecord.level);
        }
    }

    public static final int WORKSTATION_SEARCH_RADIUS = 32;

    public static boolean linkNearestWorkstation(VillagerEntityMCA villager, ServerLevel world, WorkRegistry.Record record) {
        WorkstationBlock wanted = WorkBlocks.forJob(record.job);
        if (wanted == null) {
            return false;
        }
        WorkRegistry registry = WorkRegistry.get(world.getServer());
        Identifier dimension = world.dimension().identifier();
        BlockPos origin = villager.blockPosition();
        int chunkRadius = (WORKSTATION_SEARCH_RADIUS >> 4) + 1;
        int cx = origin.getX() >> 4;
        int cz = origin.getZ() >> 4;
        BlockPos best = null;
        double bestDistance = (double) WORKSTATION_SEARCH_RADIUS * WORKSTATION_SEARCH_RADIUS;
        for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
            for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                if (!world.hasChunk(cx + dx, cz + dz)) {
                    continue;
                }
                for (BlockEntity entity : world.getChunk(cx + dx, cz + dz).getBlockEntities().values()) {
                    BlockPos pos = entity.getBlockPos();
                    double distance = pos.distSqr(origin);
                    if (entity instanceof WorkstationBlockEntity && distance <= bestDistance
                            && entity.getBlockState().is(wanted) && !registry.isClaimed(dimension, pos, villager.getUUID())) {
                        bestDistance = distance;
                        best = pos;
                    }
                }
            }
        }
        if (best == null) {
            return false;
        }
        record.depot = best.immutable();
        record.depotDimension = dimension;
        record.center = record.depot;
        registry.setDirty();
        WorkNetwork.sendJobInfo(villager);
        return true;
    }

    public static void setJob(VillagerEntityMCA villager, Job job) {
        WorkRegistry.Record record = getRecord(villager);
        Job previous = record.job;
        if (record.job != job) {
            record.experience = job.isCraft() ? School.startExperience(record) : 0;
            record.level = levelFor(record.experience);
        }
        record.job = job;
        if (previous != job) {
            record.depot = null;
            record.depotDimension = null;
            record.center = villager.blockPosition();
        }
        record.apprenticeChosen = true;
        if (job.isCraft() && record.depot == null && villager.level() instanceof ServerLevel world) {
            linkNearestWorkstation(villager, world, record);
        }
        markDirty(villager);
        if (job == Job.GUARD) {
            villager.setProfession(ProfessionsMCA.GUARD);
        } else if (job == Job.ARCHER) {
            villager.setProfession(ProfessionsMCA.ARCHER);
        } else if (professionFor(job) != null) {
            syncProfession(villager, job);
        } else if (villager.isGuard() || isSyncedProfession(villager, previous)) {
            villager.setVillagerData(villager.getVillagerData().withProfession(villager.registryAccess(), VillagerProfession.NONE));
        }
        if (isWorking(villager)) {
            WORKING.put(villager.getUUID(), false);
            villager.getBrain().setActiveActivityIfPossible(Activity.IDLE);
            putToolAway(villager);
        }
        WorkNetwork.sendJobInfo(villager);
    }

    public static void addExperience(VillagerEntityMCA villager, int amount) {
        WorkRegistry.Record record = getRecord(villager);
        record.experience += VillageDecrees.apprenticeXp(villager, amount);
        markDirty(villager);
        int level = levelFor(record.experience);
        if (level > record.level) {
            record.level = level;
            if (villager.level() instanceof ServerLevel world) {
                world.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getEyeY() + 0.3, villager.getZ(), 12, 0.4, 0.4, 0.4, 0.05);
                world.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 0.8f, 1.0f);
            }
            WorkNetwork.sendJobInfo(villager);
        }
    }

    public static void forget(UUID uuid) {
        WORKING.remove(uuid);
        STATUS.remove(uuid);
        GESTURE.remove(uuid);
        School.forget(uuid);
        DepositTask.forget(uuid);
        RepairErrands.forget(uuid);
    }

    public static void register() {
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof VillagerEntityMCA) {
                forget(entity.getUUID());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(School::standAll);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            WORKING.clear();
            STATUS.clear();
            GESTURE.clear();
            School.clear();
            cachedRecord = null;
            cachedUuid = null;
            DepositTask.clear();
        });
    }
}
