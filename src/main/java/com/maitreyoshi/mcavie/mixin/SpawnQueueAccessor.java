package com.maitreyoshi.mcavie.mixin;

import net.conczin.mca.server.SpawnQueue;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.ConcurrentLinkedQueue;

@Mixin(value = SpawnQueue.class, remap = false)
public interface SpawnQueueAccessor {
    @Accessor("villagerSpawnQueue")
    ConcurrentLinkedQueue<Villager> mcavie$villagers();

    @Accessor("zombieVillagerSpawnQueue")
    ConcurrentLinkedQueue<ZombieVillager> mcavie$zombieVillagers();

    @Accessor("zombieSpawnList")
    ConcurrentLinkedQueue<Zombie> mcavie$zombies();
}
