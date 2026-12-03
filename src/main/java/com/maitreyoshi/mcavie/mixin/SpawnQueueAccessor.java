package com.maitreyoshi.mcavie.mixin;

import net.conczin.mca.server.SpawnQueue;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.mob.ZombieVillagerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.ConcurrentLinkedQueue;

@Mixin(value = SpawnQueue.class, remap = false)
public interface SpawnQueueAccessor {
    @Accessor("villagerSpawnQueue")
    ConcurrentLinkedQueue<VillagerEntity> mcavie$villagers();

    @Accessor("zombieVillagerSpawnQueue")
    ConcurrentLinkedQueue<ZombieVillagerEntity> mcavie$zombieVillagers();

    @Accessor("zombieSpawnList")
    ConcurrentLinkedQueue<ZombieEntity> mcavie$zombies();
}
