package com.maitreyoshi.mcavie;

import com.maitreyoshi.mcavie.work.Job;
import com.maitreyoshi.mcavie.work.WorkManager;
import net.conczin.mca.block.TombstoneBlock;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.VillagerFactory;
import net.conczin.mca.entity.ai.ActivitiesMCA;
import net.conczin.mca.entity.ai.MemoryModuleTypeMCA;
import net.conczin.mca.entity.ai.Mourning;
import net.conczin.mca.registry.BlocksMCA;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

public final class MournTest {
    private static java.util.UUID last;

    private MournTest() {
    }

    private static void say(CommandSourceStack src, String text) {
        MCAVie.LOGGER.info("[mourntest] {}", text);
        src.sendSuccess(() -> Component.literal(text), false);
    }

    private static VillagerEntityMCA nearest(ServerLevel world, Vec3 pos) {
        return world.getEntitiesOfClass(VillagerEntityMCA.class, new AABB(BlockPos.containing(pos)).inflate(16), v -> v.getAge() >= 0).stream()
                .min(Comparator.comparingDouble(v -> v.distanceToSqr(pos))).orElse(null);
    }

    static int start(CommandSourceStack src, boolean working) {
        return start(src, working, null);
    }

    static int start(CommandSourceStack src, boolean working, String styled) {
        ServerPlayer player = src.getPlayer();
        if (player == null) {
            return 0;
        }
        ServerLevel world = player.level();
        VillagerEntityMCA villager = VillagerFactory.newVillager(world).withPosition(player.position().add(2, 0, 0)).spawn(EntitySpawnReason.COMMAND);
        if (working) {
            WorkManager.setJob(villager, Job.FARMER);
        }
        BlockPos grave = player.blockPosition().offset(6, 0, 3);
        world.setBlockAndUpdate(grave, (styled != null ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(com.maitreyoshi.mcavie.MCAVie.id(styled)) : BlocksMCA.UPRIGHT_HEADSTONE).defaultBlockState());
        VillagerEntityMCA dead = VillagerFactory.newVillager(world).withPosition(Vec3.atBottomCenterOf(grave.above(3))).spawn(EntitySpawnReason.COMMAND);
        TombstoneBlock.Data.of(world.getBlockEntity(grave)).ifPresent(data -> data.setEntity(dead));
        dead.discard();
        Mourning.start(villager, grave);
        last = villager.getUUID();
        say(src, "deuil lancé pour " + villager.getName().getString() + (working ? " (fermier)" : "") + ", tombe " + grave.toShortString());
        return status(src);
    }

    static int status(CommandSourceStack src) {
        ServerLevel world = src.getLevel();
        VillagerEntityMCA villager = last != null && world.getEntity(last) instanceof VillagerEntityMCA v ? v : nearest(world, src.getPosition());
        if (villager == null) {
            say(src, "aucun villageois");
            return 0;
        }
        say(src, villager.getName().getString() + " : activité " + villager.getBrain().getActiveNonCoreActivity().map(Object::toString).orElse("?")
                + ", deuil " + villager.getBrain().isActive(ActivitiesMCA.GRIEVE)
                + ", tombe " + villager.getBrain().getMemoryInternal(MemoryModuleTypeMCA.MOURNING_SITE).map(g -> g.pos().toShortString()).orElse("-")
                + ", métier " + WorkManager.getJob(villager) + ", au travail " + WorkManager.isWorking(villager)
                + ", heure " + world.getOverworldClockTime() % 24000);
        return 1;
    }
}
