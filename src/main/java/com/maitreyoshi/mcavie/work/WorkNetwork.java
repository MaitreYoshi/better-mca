package com.maitreyoshi.mcavie.work;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.ServerLifecycleEvents;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.InteractionEvent;
import com.maitreyoshi.mcavie.compat.ServerPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.EntityTrackingEvents;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.PlayerLookup;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import com.maitreyoshi.mcavie.village.VillageRights;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.server.world.data.Village;
import net.conczin.mca.server.world.data.VillageManager;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class WorkNetwork {
    public static final Identifier SET_JOB = MCAVie.id("set_job");
    public static final Identifier PICK_DEPOT = MCAVie.id("pick_depot");
    public static final Identifier ZONE_HERE = MCAVie.id("zone_here");
    public static final Identifier JOB_INFO = MCAVie.id("job_info");
    public static final Identifier SHOW_WORKSTATION = MCAVie.id("show_workstation");
    public static final Identifier JOB_REFUSED = MCAVie.id("job_refused");

    private static final double MAX_DISTANCE_SQ = 16 * 16;
    private static final Map<UUID, PendingDepot> PENDING_DEPOTS = new ConcurrentHashMap<>();

    private record PendingDepot(UUID villager, Text name, long expiresAt) {
    }

    private WorkNetwork() {
    }

    private static void depotCountdown(net.minecraft.server.MinecraftServer server) {
        if (server.getTicks() % 20 != 0 || PENDING_DEPOTS.isEmpty()) {
            return;
        }
        PENDING_DEPOTS.entrySet().removeIf(entry -> {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null) {
                return true;
            }
            long left = entry.getValue().expiresAt() - player.getWorld().getTime();
            if (left <= 0) {
                player.sendMessage(Text.translatable("msg.mca_vie.pick_expired").formatted(Formatting.GRAY), true);
                return true;
            }
            player.sendMessage(Text.translatable("job.mca_vie.pick_depot_left", entry.getValue().name(), (left + 19) / 20).formatted(Formatting.YELLOW), true);
            return false;
        });
    }

    public static void register() {
        WorkManager.register();
        PlacedLogs.register();

        ServerPlayNetworking.registerGlobalReceiver(SET_JOB, (server, player, handler, buf, responseSender) -> {
            UUID uuid = buf.readUuid();
            Job job = Job.byId(buf.readVarInt());
            if (!job.isSelectable()) {
                return;
            }
            server.execute(() -> findManaged(player, uuid).ifPresent(villager -> {
                String refusal = job == Job.NONE ? null : WorkManager.jobRefusal(villager);
                if (refusal != null) {
                    // métier refusé (trop jeune ou trop vieux) : ni métier, ni employeur
                    PacketByteBuf refused = PacketByteBufs.create();
                    refused.writeText(Text.translatable(refusal, villager.getName()).formatted(Formatting.RED));
                    ServerPlayNetworking.send(player, JOB_REFUSED, refused);
                    return;
                }
                WorkManager.setJob(villager, job);
                if (job != Job.NONE) {
                    com.maitreyoshi.mcavie.Achievements.grant(player, "first_job");
                }
                WorkRegistry.Record record = WorkManager.getRecord(villager);
                if (job == Job.NONE) {
                    record.employer = null;
                } else if (record.employer == null) {
                    record.employer = player.getUuid();
                }
                WorkRegistry.get(server).markDirty();
                player.sendMessage(job == Job.NONE
                        ? Text.translatable("job.mca_vie.fired", villager.getName())
                        : Text.translatable("job.mca_vie.hired", villager.getName(), job.getName()), true);
            }));
        });

        ServerPlayNetworking.registerGlobalReceiver(PICK_DEPOT, (server, player, handler, buf, responseSender) -> {
            UUID uuid = buf.readUuid();
            server.execute(() -> findManaged(player, uuid).ifPresent(villager -> {
                PENDING_DEPOTS.put(player.getUuid(), new PendingDepot(uuid, villager.getName(), player.getWorld().getTime() + 600));
                player.sendMessage(Text.translatable("job.mca_vie.pick_depot", villager.getName()).formatted(Formatting.YELLOW), true);
            }));
        });

        ServerPlayNetworking.registerGlobalReceiver(ZONE_HERE, (server, player, handler, buf, responseSender) -> {
            UUID uuid = buf.readUuid();
            server.execute(() -> findManaged(player, uuid).ifPresent(villager -> {
                WorkRegistry.Record record = WorkManager.getRecord(villager);
                record.center = player.getBlockPos();
                WorkManager.dropDepotOutsideZone(record);
                WorkRegistry.get(server).markDirty();
                sendJobInfo(villager);
                player.sendMessage(Text.translatable("job.mca_vie.zone_set", villager.getName()), true);
            }));
        });

        ServerPlayNetworking.registerGlobalReceiver(SHOW_WORKSTATION, (server, player, handler, buf, responseSender) -> {
            UUID uuid = buf.readUuid();
            server.execute(() -> findVillager(player, uuid).ifPresent(villager -> showWorkstation(player, villager)));
        });

        InteractionEvent.RIGHT_CLICK_BLOCK.register((player, hand, pos, face) -> {
            World world = player.getWorld();
            if (world.isClient || !(player instanceof ServerPlayerEntity serverPlayer)) {
                return EventResult.pass();
            }
            PendingDepot pending = PENDING_DEPOTS.get(player.getUuid());
            if (pending == null) {
                return EventResult.pass();
            }
            boolean workstation = world.getBlockState(pos).getBlock() instanceof com.maitreyoshi.mcavie.work.block.WorkstationBlock;
            if (!workstation || world.getTime() > pending.expiresAt()) {
                return EventResult.pass();
            }
            PENDING_DEPOTS.remove(player.getUuid());
            if (((ServerWorld) world).getEntity(pending.villager()) instanceof VillagerEntityMCA villager && canManage(serverPlayer, villager)) {
                WorkRegistry.Record record = WorkManager.getRecord(villager);
                Job stationJob = ((com.maitreyoshi.mcavie.work.block.WorkstationBlock) world.getBlockState(pos).getBlock()).job();
                if (stationJob != record.job) {
                    serverPlayer.sendMessage(Text.translatable("job.mca_vie.wrong_workstation", villager.getName(), record.job.getName()).formatted(Formatting.RED), true);
                    return EventResult.interruptTrue();
                }
                Identifier dimension = world.getRegistryKey().getValue();
                if (WorkRegistry.get(serverPlayer.getServer()).isClaimed(dimension, pos, villager.getUuid())) {
                    serverPlayer.sendMessage(Text.translatable("job.mca_vie.workstation_taken").formatted(Formatting.RED), true);
                    return EventResult.interruptTrue();
                }
                record.depot = pos.toImmutable();
                record.depotDimension = dimension;
                record.center = record.depot;
                WorkRegistry.get(serverPlayer.getServer()).markDirty();
                sendJobInfo(villager);
                serverPlayer.sendMessage(Text.translatable("job.mca_vie.depot_set", villager.getName()).formatted(Formatting.GREEN), true);
            }
            return EventResult.interruptTrue();
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> server.execute(() -> PENDING_DEPOTS.remove(handler.player.getUuid())));
        com.maitreyoshi.mcavie.compat.ServerTickEvents.END_SERVER_TICK.register(WorkNetwork::depotCountdown);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING_DEPOTS.clear());

        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (entity instanceof VillagerEntityMCA villager) {
                sendJobInfoTo(player, villager);
            }
        });
    }

    private static java.util.Optional<VillagerEntityMCA> findVillager(ServerPlayerEntity player, UUID uuid) {
        if (player.getServerWorld().getEntity(uuid) instanceof VillagerEntityMCA villager && villager.squaredDistanceTo(player) <= MAX_DISTANCE_SQ) {
            return java.util.Optional.of(villager);
        }
        return java.util.Optional.empty();
    }

    private static java.util.Optional<VillagerEntityMCA> findManaged(ServerPlayerEntity player, UUID uuid) {
        java.util.Optional<VillagerEntityMCA> villager = findVillager(player, uuid);
        if (villager.isPresent() && !canManage(player, villager.get())) {
            player.sendMessage(Text.translatable("job.mca_vie.denied", villager.get().getName()).formatted(Formatting.RED), true);
            return java.util.Optional.empty();
        }
        return villager;
    }

    private static void showWorkstation(ServerPlayerEntity player, VillagerEntityMCA villager) {
        WorkRegistry.Record record = WorkManager.findRecord(villager);
        if (record == null || record.depot == null) {
            player.sendMessage(Text.translatable("job.mca_vie.show_none", villager.getName()).formatted(Formatting.GOLD), true);
            return;
        }
        ServerWorld world = player.getServerWorld();
        BlockPos depot = record.depot;
        for (int i = 0; i < 12; i++) {
            world.spawnParticles(player, net.minecraft.particle.ParticleTypes.END_ROD, true,
                    depot.getX() + 0.5, depot.getY() + 1.0 + i * 0.4, depot.getZ() + 0.5, 2, 0.1, 0.1, 0.1, 0.0);
        }
        BlockPos center = record.center != null ? record.center : depot;
        int radius = record.radius;
        int points = Math.max(48, radius * 8);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            double x = center.getX() + 0.5 + Math.cos(angle) * radius;
            double z = center.getZ() + 0.5 + Math.sin(angle) * radius;
            int y = world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
            world.spawnParticles(player, net.minecraft.particle.ParticleTypes.HAPPY_VILLAGER, true, x, y + 0.2, z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        player.sendMessage(Text.translatable("job.mca_vie.shown", villager.getName(),
                depot.getX(), depot.getY(), depot.getZ()).formatted(Formatting.GREEN), false);
    }

    public static boolean canManage(ServerPlayerEntity player, VillagerEntityMCA villager) {
        WorkRegistry.Record record = WorkManager.findRecord(villager);
        if (record == null || record.employer == null || record.employer.equals(player.getUuid()) || player.hasPermissionLevel(2)) {
            return true;
        }
        java.util.Optional<Village> home = villager.getResidency().getHomeVillage();
        java.util.Optional<Village> village = home.isPresent() ? home : VillageManager.get(player.getServerWorld()).findNearestVillage(villager);
        return village.isPresent() && VillageRights.personalRank(village.get(), player).isAtLeast(VillageRights.MANAGE_WORK);
    }

    public static void sendJobInfo(VillagerEntityMCA villager) {
        for (ServerPlayerEntity player : PlayerLookup.tracking(villager)) {
            sendJobInfoTo(player, villager);
        }
    }

    public static void sendJobInfoTo(ServerPlayerEntity player, VillagerEntityMCA villager) {
        if (!(villager.getWorld() instanceof ServerWorld world)) {
            return;
        }
        WorkRegistry.Record record = WorkRegistry.get(world.getServer()).get(villager.getUuid());
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(villager.getId());
        buf.writeVarInt(record == null ? 0 : record.job.ordinal());
        buf.writeBoolean(WorkManager.isWorking(villager));
        buf.writeVarInt(record == null ? 1 : record.level);
        buf.writeBoolean(record != null && record.depot != null);
        buf.writeVarInt(WorkManager.getStatus(villager).ordinal());
        buf.writeVarInt(record == null ? 0 : record.experience);
        buf.writeVarInt(WorkManager.getGesture(villager).ordinal());
        ServerPlayNetworking.send(player, JOB_INFO, buf);
    }
}
