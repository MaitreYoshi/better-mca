package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.life.LifeCycle;
import com.maitreyoshi.mcavie.life.Wellbeing;
import com.maitreyoshi.mcavie.work.Job;
import com.maitreyoshi.mcavie.work.WorkManager;
import com.maitreyoshi.mcavie.work.WorkRegistry;
import com.maitreyoshi.mcavie.work.block.Chairs;
import com.maitreyoshi.mcavie.work.block.SeatEntity;
import com.maitreyoshi.mcavie.work.block.WorkstationBlock;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.ActivitiesMCA;
import net.conczin.mca.entity.ai.Chore;
import net.conczin.mca.entity.ai.MoveState;
import net.conczin.mca.entity.ai.relationship.AgeState;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.time.DayOfWeek;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class School {
    public static final String TYPE = "school";
    public static final int PRESENCE_TICKS = 600;
    private static final float HAPPINESS = 2F;
    private static final long ROOM_TICKS = 600;
    private static final int MAX_CELLS = 1024;
    private static final int GRACE_TICKS = 200;
    private static final int RETRY_TICKS = 1200;
    private static final int BORDER = 32;
    private static final int MAX_SEAT_DISTANCE_SQ = 12 * 12;

    public record Seat(BlockPos stand, @Nullable BlockPos chair) {
        private BlockPos key() {
            return chair != null ? chair : stand;
        }
    }

    public record Room(BlockPos teacher, List<Seat> seats, List<BlockPos> cells) {
    }

    private record Lesson(int village, Room room) {
    }

    public static final class Attendance {
        public final UUID teacher;
        public final Seat seat;
        public final BlockPos board;
        public boolean arrived;
        public int presentTicks;
        private long openAt;

        Attendance(UUID teacher, Seat seat, BlockPos board) {
            this.teacher = teacher;
            this.seat = seat;
            this.board = board;
        }
    }

    private record RoomKey(ResourceKey<Level> world, BlockPos desk) {
    }

    private record CachedRoom(@Nullable Room room, long until) {
    }

    private static final Map<UUID, Lesson> TEACHING = new ConcurrentHashMap<>();
    private static final Map<UUID, Attendance> PUPILS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> GAVE_UP = new ConcurrentHashMap<>();
    private static final Map<RoomKey, CachedRoom> ROOMS = new ConcurrentHashMap<>();

    private School() {
    }

    public static boolean isClassTime(Level world) {
        return VillageConfig.get().schoolEnabled && WorkManager.isWorkTime(world)
                && WorldCalendar.rhythmDay(WorldCalendar.now(world)) != DayOfWeek.SATURDAY;
    }

    public static boolean inRoom(UUID teacher, BlockPos pos) {
        Lesson lesson = TEACHING.get(teacher);
        return lesson != null && lesson.room().cells().contains(pos);
    }

    @Nullable
    public static Room lesson(VillagerEntityMCA villager) {
        Lesson lesson = TEACHING.get(villager.getUUID());
        return lesson == null ? null : lesson.room();
    }

    public static boolean isTeaching(VillagerEntityMCA villager) {
        return TEACHING.containsKey(villager.getUUID());
    }

    @Nullable
    public static Attendance attendance(VillagerEntityMCA villager) {
        return PUPILS.get(villager.getUUID());
    }

    public static void update(VillagerEntityMCA villager) {
        if (!(villager.level() instanceof ServerLevel world)) {
            return;
        }
        UUID uuid = villager.getUUID();
        if (WorkManager.getJob(villager) == Job.TEACHER) {
            release(villager);
            Lesson lesson = !VillageConfig.get().schoolEnabled || !WorkManager.isWorkTime(world) || gaveUp(world, uuid) ? null : findLesson(villager, world);
            if (lesson == null) {
                TEACHING.remove(uuid);
            } else {
                TEACHING.put(uuid, lesson);
            }
            return;
        }
        TEACHING.remove(uuid);

        if (!isClassTime(world) || !canAttend(villager, world)) {
            release(villager);
            return;
        }
        Attendance current = PUPILS.get(uuid);
        if (current != null) {
            Lesson lesson = TEACHING.get(current.teacher);
            boolean open = lesson != null && isOpen(world, current.teacher);
            if (open) {
                current.openAt = world.getGameTime();
            }
            if (open ? lesson.room().seats().stream().anyMatch(s -> s.key().equals(current.seat.key())) : world.getGameTime() - current.openAt < GRACE_TICKS) {
                return;
            }
            SeatEntity.standUp(villager);
        }
        Attendance next = enroll(villager, world);
        if (next == null) {
            release(villager);
            return;
        }
        if (current != null) {
            next.presentTicks = current.presentTicks;
        }
        next.openAt = world.getGameTime();
        PUPILS.put(uuid, next);
        if (current == null) {
            villager.getBrain().setActiveActivityIfPossible(ActivitiesMCA.CHORE);
        }
    }

    private static void release(VillagerEntityMCA villager) {
        if (PUPILS.remove(villager.getUUID()) != null) {
            SeatEntity.standUp(villager);
            villager.getBrain().setActiveActivityIfPossible(Activity.IDLE);
        }
    }

    @Nullable
    private static Lesson findLesson(VillagerEntityMCA villager, ServerLevel world) {
        WorkRegistry.Record record = WorkManager.findRecord(villager);
        if (record == null || record.depot == null
                || record.depotDimension != null && !record.depotDimension.equals(world.dimension().identifier())) {
            return null;
        }
        BlockPos desk = record.depot;
        return VillageManager.get(world).findVillages(v -> v.isWithinBorder(desk, BORDER))
                .flatMap(v -> v.getBuildingsOfType(TYPE).filter(b -> b.containsPos(desk))
                        .map(b -> new Lesson(v.getId(), room(world, b, desk))))
                .filter(lesson -> lesson.room() != null).findFirst().orElse(null);
    }

    private static boolean canAttend(VillagerEntityMCA villager, ServerLevel world) {
        VillageConfig config = VillageConfig.get();
        Integer age = LifeCycle.bodyAge(world, villager.getUUID());
        return age != null && age >= config.schoolMinAge && age <= config.schoolMaxAge
                && AgeState.byCurrentAge(villager.getAge()) != AgeState.ADULT
                && !gaveUp(world, villager.getUUID())
                && !villager.isSleeping()
                && (!villager.isPassenger() || villager.getVehicle() instanceof SeatEntity)
                && villager.getVillagerBrain().getMoveState() == MoveState.MOVE
                && villager.getVillagerBrain().getCurrentJob() == Chore.NONE
                && !villager.getVillagerBrain().isPanicking()
                && !Wellbeing.isSick(world, villager.getUUID())
                && !VillageJustice.isImprisoned(villager);
    }

    private static boolean isOpen(ServerLevel world, UUID teacher) {
        return TEACHING.containsKey(teacher) && world.getEntity(teacher) instanceof VillagerEntityMCA villager
                && villager.isAlive() && WorkManager.isWorking(villager);
    }

    @Nullable
    private static Attendance enroll(VillagerEntityMCA villager, ServerLevel world) {
        Village village = VillageDecrees.residentVillage(villager).orElse(null);
        if (village == null) {
            return null;
        }
        Set<BlockPos> taken = new HashSet<>();
        Map<UUID, Integer> counts = new HashMap<>();
        PUPILS.forEach((uuid, a) -> {
            if (!uuid.equals(villager.getUUID())) {
                taken.add(a.seat.key());
                counts.merge(a.teacher, 1, Integer::sum);
            }
        });
        Attendance best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Map.Entry<UUID, Lesson> entry : TEACHING.entrySet()) {
            UUID teacher = entry.getKey();
            Room room = entry.getValue().room();
            double distance = room.teacher().distToCenterSqr(villager.position());
            if (entry.getValue().village() != village.getId() || distance >= bestDistance
                    || counts.getOrDefault(teacher, 0) >= VillageConfig.get().schoolPupils || !isOpen(world, teacher)) {
                continue;
            }
            Seat seat = room.seats().stream().filter(s -> !taken.contains(s.key())).findFirst().orElse(null);
            if (seat != null) {
                best = new Attendance(teacher, seat, room.teacher());
                bestDistance = distance;
            }
        }
        return best;
    }

    public static List<VillagerEntityMCA> pupils(ServerLevel world, UUID teacher) {
        List<VillagerEntityMCA> list = new ArrayList<>();
        PUPILS.forEach((uuid, a) -> {
            if (a.arrived && a.teacher.equals(teacher) && world.getEntity(uuid) instanceof VillagerEntityMCA pupil && pupil.isAlive()) {
                list.add(pupil);
            }
        });
        return list;
    }

    public static void giveUp(VillagerEntityMCA villager) {
        GAVE_UP.put(villager.getUUID(), villager.level().getGameTime() + RETRY_TICKS);
    }

    private static boolean gaveUp(ServerLevel world, UUID uuid) {
        Long until = GAVE_UP.get(uuid);
        return until != null && world.getGameTime() < until;
    }

    public static void attend(ServerLevel world, VillagerEntityMCA teacher, VillagerEntityMCA pupil, int ticks) {
        Attendance attendance = attendance(pupil);
        if (attendance == null) {
            return;
        }
        attendance.presentTicks += ticks;
        if (attendance.presentTicks < PRESENCE_TICKS) {
            return;
        }
        long today = WorldCalendar.now(world).dayIndex();
        WorkRegistry registry = WorkRegistry.get(world.getServer());
        WorkRegistry.Record record = registry.getOrCreate(pupil.getUUID());
        if (record.lessonDay == today) {
            return;
        }
        record.lessonDay = today;
        record.schooling = Math.min(1, record.schooling + lessonValue(today));
        registry.setDirty();
        Wellbeing.addHappiness(world, pupil.getUUID(), HAPPINESS);
        world.sendParticles(ParticleTypes.ENCHANT, pupil.getX(), pupil.getY(1.2), pupil.getZ(), 15, 0.4, 0.4, 0.4, 0.5);
        WorkManager.addExperience(teacher, 1);
        ItemStack bottle = new ItemStack(Items.EXPERIENCE_BOTTLE);
        if (teacher.getInventory().canAddItem(bottle)) {
            teacher.getInventory().addItem(bottle);
        }
    }

    private static double lessonValue(long gameDay) {
        VillageConfig config = VillageConfig.get();
        double years = config.schoolMaxAge - config.schoolMinAge + 1;
        return WorldCalendar.calendarDaysPerGameDay(gameDay) / (WorldCalendar.DAYS_PER_YEAR * years * 5 / 7);
    }

    public static int startExperience(WorkRegistry.Record record) {
        return (int) Math.round(Math.min(1, record.schooling) * VillageConfig.get().schoolStartExperience);
    }

    @Nullable
    private static Room room(ServerLevel world, Building building, BlockPos desk) {
        RoomKey key = new RoomKey(world.dimension(), desk);
        CachedRoom cached = ROOMS.get(key);
        long now = world.getGameTime();
        if (cached == null || now >= cached.until()) {
            cached = new CachedRoom(findRoom(world, building, desk), now + ROOM_TICKS);
            ROOMS.put(key, cached);
        }
        return cached.room();
    }

    @Nullable
    public static Room findRoom(ServerLevel world, Building building, BlockPos desk) {
        if (!isLoaded(world, desk) || !(world.getBlockState(desk).getBlock() instanceof WorkstationBlock)) {
            return null;
        }
        List<Direction> sides = new ArrayList<>(List.of(world.getBlockState(desk).getValue(WorkstationBlock.FACING)));
        Direction.Plane.HORIZONTAL.forEach(sides::add);
        for (Direction side : sides) {
            for (int dy = 0; dy >= -1; dy--) {
                BlockPos start = desk.relative(side).above(dy);
                if (building.containsPos(start) && isStandable(world, start)) {
                    Room room = explore(world, building, start);
                    if (room != null) {
                        return room;
                    }
                }
            }
        }
        return null;
    }

    @Nullable
    private static Room explore(ServerLevel world, Building building, BlockPos teacher) {
        Set<BlockPos> seen = new HashSet<>(Set.of(teacher));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(seen);
        List<BlockPos> cells = new ArrayList<>();
        Map<BlockPos, BlockPos> chairs = new HashMap<>();
        while (!queue.isEmpty() && seen.size() < MAX_CELLS) {
            BlockPos cell = queue.poll();
            boolean doorway = false;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos side = cell.relative(direction);
                if (!isLoaded(world, side)) {
                    continue;
                }
                doorway |= world.getBlockState(side).getBlock() instanceof DoorBlock;
                if (!chairs.containsKey(side) && building.containsPos(side) && Chairs.isChair(world, side)) {
                    chairs.put(side, cell);
                }
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = side.above(dy);
                    if (!seen.contains(next) && building.containsPos(next) && isStandable(world, next) && !Chairs.isChair(world, next)) {
                        seen.add(next);
                        queue.add(next);
                    }
                }
            }
            if (!doorway) {
                cells.add(cell);
            }
        }
        cells.removeIf(c -> c.getY() > teacher.getY());
        List<BlockPos> walk = List.copyOf(cells);
        int max = VillageConfig.get().schoolPupils;
        Comparator<BlockPos> nearest = Comparator.comparingDouble((BlockPos c) -> c.distSqr(teacher)).thenComparingLong(BlockPos::asLong);
        List<Seat> seats = new ArrayList<>();
        chairs.keySet().stream().filter(c -> inRange(c, teacher)).sorted(nearest).limit(max).forEach(c -> seats.add(new Seat(chairs.get(c), c)));

        cells.removeIf(c -> !inRange(c, teacher));
        cells.sort(nearest);
        Set<BlockPos> access = new HashSet<>(chairs.values());
        List<BlockPos> standing = new ArrayList<>();
        for (int spacing : new int[]{4, 2, 1, 0}) {
            for (BlockPos cell : cells) {
                if (seats.size() + standing.size() < max && !standing.contains(cell) && (spacing == 0 || !access.contains(cell)) && standing.stream().allMatch(s -> s.distSqr(cell) >= spacing)) {
                    standing.add(cell);
                }
            }
        }
        standing.forEach(c -> seats.add(new Seat(c, null)));
        return seats.isEmpty() ? null : new Room(teacher, List.copyOf(seats), walk);
    }

    private static boolean inRange(BlockPos pos, BlockPos teacher) {
        double distance = pos.distSqr(teacher);
        return distance >= 4 && distance <= MAX_SEAT_DISTANCE_SQ;
    }

    private static boolean isStandable(ServerLevel world, BlockPos pos) {
        if (!isLoaded(world, pos)) {
            return false;
        }
        BlockState state = world.getBlockState(pos);
        if (!state.getFluidState().isEmpty() || state.is(Blocks.FIRE) || state.getBlock() instanceof CampfireBlock
                || !world.getBlockState(pos.above()).getCollisionShape(world, pos.above()).isEmpty()) {
            return false;
        }
        VoxelShape shape = state.getCollisionShape(world, pos);
        if (!shape.isEmpty()) {
            return shape.max(Direction.Axis.Y) <= 0.5;
        }
        VoxelShape floor = world.getBlockState(pos.below()).getCollisionShape(world, pos.below());
        return !floor.isEmpty() && floor.max(Direction.Axis.Y) >= 0.9 && floor.max(Direction.Axis.Y) <= 1.0;
    }

    private static boolean isLoaded(ServerLevel world, BlockPos pos) {
        return world.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }

    public static void forget(UUID uuid) {
        TEACHING.remove(uuid);
        PUPILS.remove(uuid);
        GAVE_UP.remove(uuid);
    }

    public static void standAll(net.minecraft.server.MinecraftServer server) {
        for (ServerLevel world : server.getAllLevels()) {
            for (UUID uuid : PUPILS.keySet()) {
                if (world.getEntity(uuid) instanceof VillagerEntityMCA villager) {
                    SeatEntity.standUp(villager);
                }
            }
        }
    }

    public static void clear() {
        TEACHING.clear();
        PUPILS.clear();
        GAVE_UP.clear();
        ROOMS.clear();
    }
}
