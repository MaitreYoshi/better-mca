package com.maitreyoshi.mcavie.path;

import com.maitreyoshi.mcavie.compat.ServerLifecycleEvents;
import com.maitreyoshi.mcavie.compat.ServerTickEvents;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.server.world.data.Building;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

public final class HomeEntrance {
    private static final int INTERVAL = 20;
    private static final int STUCK_TICKS = 60;
    private static final int COOLDOWN = 200;
    private static final int RANGE = 300;
    private static final int PLAYER_RANGE = 96;
    private static final int BUDGET = 25000;
    private static final int SLICE = 500;
    private static final java.util.ArrayDeque<Job> JOBS = new java.util.ArrayDeque<>();
    private static final Set<UUID> QUEUED = new HashSet<>();
    private static final int MAX_POINTS = 40;
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("better_mca-path");
    private static boolean DEBUG = Boolean.getBoolean("bettermca.debugPath");
    private static final Map<UUID, Recording> WAKING = new HashMap<>();
    private static final Set<UUID> SLEPT = new HashSet<>();
    private static final Map<ServerLevel, Map<UUID, State>> STATES = new WeakHashMap<>();

    private static final class State {
        double best = Double.MAX_VALUE;
        long progressAt;
        long lastAction;
        long seen;
        long forcedUntil;
        Plan plan;
        long backoff = COOLDOWN;
        final List<BlockPos> arrive = new ArrayList<>();
    }

    private static final class Recording {
        final List<BlockPos> points = new ArrayList<>();
        final long start;
        long seen;
        BlockPos exit;

        Recording(long start, BlockPos bed) {
            this.start = start;
            points.add(bed);
        }
    }

    public static void setDebug(boolean on) {
        DEBUG = on;
    }

    private static void dbg(String message) {
        if (DEBUG) {
            LOGGER.info("[better_mca-path] {}", message);
        }
    }

    private HomeEntrance() {
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(HomeEntrance::tick);
        DoorKeeper.register();
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            JOBS.clear();
            QUEUED.clear();
            WAKING.clear();
            SLEPT.clear();
            STATES.clear();
        });
    }

    private static final class Plan {
        final List<BlockPos> points;
        final boolean route;
        int index;
        long since;
        int skips;

        Plan(List<BlockPos> points, boolean route, long since) {
            this.points = points;
            this.route = route;
            this.since = since;
        }
    }

    private record Job(ServerLevel world, UUID id, PathSearch search, BlockPos bed, String name, java.util.function.Consumer<List<BlockPos>> done) {
    }

    private static void tick(ServerLevel world) {
        runJob(world);
        long time = world.getGameTime();
        if (time % INTERVAL != 0) {
            return;
        }
        Map<UUID, State> states = STATES.computeIfAbsent(world, w -> new HashMap<>());
        RouteStore store = RouteStore.get(world);
        for (Entity entity : world.getAllEntities()) {
            if (entity instanceof VillagerEntityMCA villager && villager.isAlive()) {
                check(world, villager, states, store, time);
            }
        }
        states.values().removeIf(s -> time - s.seen > 200);
        WAKING.values().removeIf(r -> time - r.seen > 200);
    }

    public static boolean search(ServerLevel world, VillagerEntityMCA villager, BlockPos target, java.util.function.Consumer<List<BlockPos>> done) {
        BlockPos pos = villager.blockPosition();
        if (!pos.closerThan(target, RANGE) || !world.hasChunkAt(target) || !QUEUED.add(villager.getUUID())) {
            return false;
        }
        JOBS.add(new Job(world, villager.getUUID(), new PathSearch(world, pos, target, BUDGET, true), target, villager.getName().getString(), done));
        return true;
    }

    private static void runJob(ServerLevel world) {
        Job job = JOBS.peek();
        if (job == null || job.world() != world) {
            return;
        }
        long start = System.nanoTime();
        boolean done = job.search().step(SLICE);
        if (!done) {
            return;
        }
        JOBS.poll();
        QUEUED.remove(job.id());
        State state = STATES.computeIfAbsent(world, w -> new HashMap<>()).get(job.id());
        List<BlockPos> points = job.search().result();
        dbg(job.name() + " A* " + (points == null ? "échec" : points.size() + " points") + " nœuds=" + job.search().expanded()
                + " dernière tranche=" + (System.nanoTime() - start) / 1000 + "µs" + (points == null ? " " + job.search().diagnostic() : ""));
        if (job.done() != null) {
            job.done().accept(points);
            return;
        }
        if (state == null) {
            return;
        }
        if (points == null || points.isEmpty()) {
            state.backoff = Math.min(state.backoff * 2, 2400);
            return;
        }
        state.backoff = COOLDOWN + 40;
        state.plan = new Plan(points, false, world.getGameTime());
        RouteStore store = RouteStore.get(world);
        if (store.get(job.id(), job.bed()) == null) {
            List<BlockPos> route = new ArrayList<>();
            route.add(job.bed());
            for (int i = points.size() - 1; i >= 0; i--) {
                route.add(points.get(i));
            }
            if (complete(route, job.bed())) {
                store.put(job.id(), job.bed(), route);
            }
        }
    }

    private static void check(ServerLevel world, VillagerEntityMCA villager, Map<UUID, State> states, RouteStore store, long time) {
        Brain<Villager> brain = villager.getBrain();
        GlobalPos home = brain.getMemoryInternal(MemoryModuleType.HOME).orElse(null);
        UUID id = villager.getUUID();
        if (villager.isSleeping()) {
            SLEPT.add(id);
            WAKING.remove(id);
            State done = states.remove(id);
            if (done != null && home != null && done.arrive.size() >= 3 && !complete(store.get(id, home.pos()), home.pos())) {
                List<BlockPos> route = new ArrayList<>();
                route.add(home.pos());
                for (int i = done.arrive.size() - 1; i >= 0; i--) {
                    route.add(done.arrive.get(i));
                }
                if (complete(route, home.pos())) {
                    store.put(id, home.pos(), route);
                }
            }
            return;
        }
        if (SLEPT.remove(id) && home != null && home.dimension() == world.dimension()
                && !complete(store.get(id, home.pos()), home.pos())) {
            WAKING.put(id, new Recording(time, home.pos()));
        }
        Recording waking = WAKING.get(id);
        if (waking != null) {
            waking.seen = time;
            if (home == null || !record(villager, waking, home.pos(), store, time)) {
                WAKING.remove(id);
            }
        }
        if (villager.isPassenger() || home == null || home.dimension() != world.dimension()) {
            states.remove(id);
            return;
        }
        BlockPos bed = home.pos();
        State known = states.get(id);
        boolean ordered = brain.getMemoryInternal(MemoryModuleType.WALK_TARGET)
                .map(t -> t.getTarget().currentBlockPosition().distSqr(bed) <= 4).orElse(false);
        if (!brain.isActive(Activity.REST)) {
            if (ordered) {
                known = states.computeIfAbsent(id, u -> new State());
                known.forcedUntil = time + 1200;
            }
            if (known == null || time >= known.forcedUntil) {
                states.remove(id);
                return;
            }
        }
        WAKING.remove(id);
        BlockPos pos = villager.blockPosition();
        double dist = Math.sqrt(pos.distSqr(bed));
        State state = states.computeIfAbsent(id, u -> new State());
        state.seen = time;
        List<BlockPos> route = store.get(id, bed);
        if (route == null && dist <= 48 && (state.arrive.isEmpty() || pos.distSqr(state.arrive.get(state.arrive.size() - 1)) >= 12)) {
            state.arrive.add(pos);
            if (state.arrive.size() > MAX_POINTS) {
                state.arrive.remove(0);
            }
        }
        if (world.getNearestPlayer(villager, PLAYER_RANGE) == null) {
            state.plan = null;
            return;
        }
        if (state.plan != null) {
            if (!follow(villager, state, store, bed, time)) {
                state.plan = null;
                state.progressAt = time;
                state.best = dist;
            }
            return;
        }
        if (state.progressAt == 0 || dist < state.best - 1.5) {
            state.best = dist;
            state.progressAt = time;
            return;
        }
        if (dist <= 2.5) {
            return;
        }
        long stuck = time - state.progressAt;
        Optional<Long> cantReach = brain.getMemoryInternal(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        if (cantReach != null && cantReach.isPresent()) {
            stuck = Math.max(stuck, time - cantReach.get() + STUCK_TICKS / 2);
        }
        if (stuck < STUCK_TICKS || dist > RANGE || time - state.lastAction < state.backoff || QUEUED.contains(id) || !world.hasChunkAt(bed)) {
            return;
        }
        state.lastAction = time;
        List<BlockPos> near = route == null ? null : fromRoute(route, pos);
        dbg(villager.getName().getString() + " bloquée pos=" + pos + " lit=" + bed + " dist=" + (int) dist + " stuck=" + stuck
                + " trajet=" + (route == null ? "non" : near != null ? "suivi" : "trop loin"));
        if (near != null) {
            state.plan = new Plan(near, true, time);
            return;
        }
        QUEUED.add(id);
        JOBS.add(new Job(world, id, new PathSearch(world, pos, bed, BUDGET), bed, villager.getName().getString(), null));
    }

    private static List<BlockPos> fromRoute(List<BlockPos> route, BlockPos pos) {
        int nearest = -1;
        double best = 64;
        for (int i = 0; i < route.size(); i++) {
            BlockPos p = route.get(i);
            double d = (p.getX() - pos.getX()) * (double) (p.getX() - pos.getX()) + (p.getZ() - pos.getZ()) * (double) (p.getZ() - pos.getZ());
            if (d <= best && Math.abs(p.getY() - pos.getY()) <= 3) {
                best = d;
                nearest = i;
            }
        }
        if (nearest < 0) {
            return null;
        }
        List<BlockPos> points = new ArrayList<>();
        for (int i = nearest; i >= 0; i--) {
            points.add(route.get(i));
        }
        return points;
    }

    private static boolean follow(VillagerEntityMCA villager, State state, RouteStore store, BlockPos bed, long time) {
        Plan plan = state.plan;
        BlockPos pos = villager.blockPosition();
        while (plan.index < plan.points.size()) {
            BlockPos target = plan.points.get(plan.index);
            double dx = target.getX() - pos.getX();
            double dz = target.getZ() - pos.getZ();
            if (dx * dx + dz * dz <= 4 && Math.abs(target.getY() - pos.getY()) <= 2) {
                plan.index++;
                plan.since = time;
                plan.skips = 0;
            } else {
                break;
            }
        }
        if (plan.index >= plan.points.size()) {
            return false;
        }
        if (time - plan.since > 200) {
            if (plan.route) {
                store.remove(villager.getUUID());
                return false;
            }
            plan.index++;
            plan.since = time;
            if (++plan.skips >= 3 || plan.index >= plan.points.size()) {
                if (plan.route) {
                    store.remove(villager.getUUID());
                }
                return false;
            }
        }
        go(villager.getBrain(), plan.points.get(plan.index));
        return true;
    }

    private static boolean complete(List<BlockPos> route, BlockPos bed) {
        return route != null && route.size() >= 3 && route.get(route.size() - 1).distSqr(bed) >= 100;
    }

    private static boolean record(VillagerEntityMCA villager, Recording rec, BlockPos bed, RouteStore store, long time) {
        BlockPos pos = villager.blockPosition();
        if (rec.points.size() == 1 || pos.distSqr(rec.points.get(rec.points.size() - 1)) >= 12) {
            rec.points.add(pos);
        }
        Building building = villager.getResidency().getHomeVillage().flatMap(v -> v.getBuildingAt(bed)).orElse(null);
        boolean outside = building != null ? !building.containsPos(pos) : pos.distSqr(bed) >= 144;
        if (outside && rec.exit == null) {
            rec.exit = pos;
        }
        boolean full = rec.points.size() >= MAX_POINTS;
        boolean done = full || (rec.exit != null && pos.distSqr(rec.exit) >= 64);
        if (done) {
            if (complete(rec.points, bed)) {
                store.put(villager.getUUID(), bed, rec.points);
            }
            return false;
        }
        return time - rec.start <= 1200;
    }

    private static void go(Brain<Villager> brain, BlockPos target) {
        brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 0.5f, 1));
    }
}
