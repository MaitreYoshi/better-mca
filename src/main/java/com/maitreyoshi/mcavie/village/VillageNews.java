package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import net.conczin.mca.Config;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.conczin.mca.server.world.data.FamilyTree;
import net.conczin.mca.server.world.data.FamilyTreeNode;
import net.conczin.mca.server.world.data.PlayerSaveData;
import net.conczin.mca.server.world.data.Village;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class VillageNews {
    public static final ResourceLocation PACKET = MCAVie.id("village_news");
    public static final int BIRTH_BOY = 0;
    public static final int BIRTH_GIRL = 1;
    public static final int MARRIAGE = 2;
    public static final int DEATH = 3;
    public static final int ZOMBIE = 4;
    private static final double NEAR = 128 * 128;
    private static int muted;

    private VillageNews() {
    }

    public static void silently(Runnable action) {
        muted++;
        try {
            action.run();
        } finally {
            muted--;
        }
    }

    public static void birth(VillagerEntityMCA child) {
        if (muted > 0 || !(child.level() instanceof ServerLevel world)) {
            return;
        }
        FamilyTree tree = FamilyTree.get(world);
        FamilyTreeNode node = tree.getOrEmpty(child.getUUID()).orElse(null);
        List<Object> parents = new ArrayList<>();
        List<Entity> subjects = new ArrayList<>();
        subjects.add(child);
        if (node != null) {
            for (UUID parent : new UUID[]{node.mother(), node.father()}) {
                if (!FamilyTreeNode.isValid(parent)) {
                    continue;
                }
                FamilyTreeNode parentNode = tree.getOrEmpty(parent).orElse(null);
                if (parentNode != null && parentNode.isPlayer()) {
                    return;
                }
                Entity entity = world.getEntity(parent);
                if (entity != null) {
                    subjects.add(entity);
                    parents.add(entity.getName());
                } else if (parentNode != null && !parentNode.getName().isEmpty()) {
                    parents.add(parentNode.getName());
                }
            }
        }
        String key = "toast.better_mca.birth." + (child.getGenetics().getGender() == Gender.FEMALE ? "girl" : "boy")
                + (parents.size() >= 2 ? "" : parents.size() == 1 ? ".one" : ".none");
        Object[] args = new Object[parents.size() + 1];
        args[0] = child.getName();
        for (int i = 0; i < parents.size(); i++) {
            args[i + 1] = parents.get(i);
        }
        send(world, child.getGenetics().getGender() == Gender.FEMALE ? BIRTH_GIRL : BIRTH_BOY,
                Component.translatable(key, args), subjects.toArray(new Entity[0]));
    }

    public static void marriage(ServerLevel world, VillagerEntityMCA a, VillagerEntityMCA b) {
        if (muted > 0) {
            return;
        }
        send(world, MARRIAGE, Component.translatable("toast.better_mca.marriage" + (female(a) && female(b) ? ".female" : ""), a.getName(), b.getName()), a, b);
    }

    public static void death(VillagerEntityMCA villager) {
        if (muted > 0 || !(villager.level() instanceof ServerLevel world)) {
            return;
        }
        send(world, DEATH, villager.getCombatTracker().getDeathMessage(), villager);
    }

    public static void zombie(VillagerEntityMCA villager) {
        if (muted > 0 || !(villager.level() instanceof ServerLevel world)) {
            return;
        }
        send(world, ZOMBIE, Component.translatable("toast.better_mca.zombie" + (female(villager) ? ".female" : ""), villager.getName()), villager);
    }

    private static boolean female(VillagerEntityMCA villager) {
        return villager.getGenetics().getGender() == Gender.FEMALE;
    }

    private static void send(ServerLevel world, int kind, Component text, Entity... subjects) {
        int villageId = -1;
        for (Entity subject : subjects) {
            if (subject instanceof VillagerEntityMCA villager) {
                villageId = villager.getResidency().getHomeVillage().map(Village::getId).orElse(-1);
                if (villageId != -1) {
                    break;
                }
            }
        }
        for (ServerPlayer player : world.players()) {
            if (concerned(player, villageId, subjects)) {
                FriendlyByteBuf buf = PacketByteBufs.create();
                buf.writeVarInt(kind);
                com.maitreyoshi.mcavie.compat.Nbt.writeText(buf, text);
                ServerPlayNetworking.send(player, PACKET, buf);
            }
        }
    }

    private static boolean concerned(ServerPlayer player, int villageId, Entity... subjects) {
        if (villageId != -1 && PlayerSaveData.get(player).getLastSeenVillage(net.conczin.mca.server.world.data.VillageManager.get(player.serverLevel())).map(net.conczin.mca.server.world.data.Village::getId).orElse(-2) == villageId) {
            return true;
        }
        for (Entity subject : subjects) {
            if (subject.distanceToSqr(player) < NEAR) {
                return true;
            }
            if (subject instanceof VillagerEntityMCA villager
                    && villager.getVillagerBrain().getMemoriesForPlayer(player).getHearts() > Config.getInstance().heartsToBeConsideredAsFriend) {
                return true;
            }
        }
        return false;
    }
}
