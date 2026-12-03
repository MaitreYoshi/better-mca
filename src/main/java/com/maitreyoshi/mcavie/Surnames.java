package com.maitreyoshi.mcavie;

import com.maitreyoshi.mcavie.tree.server.mixin.FamilyTreeAccessor;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.VillagerLike;
import net.conczin.mca.network.s2c.PlayerDataMessage;
import net.conczin.mca.network.Network;
import net.conczin.mca.resources.Names;
import net.conczin.mca.server.world.data.FamilyTree;
import net.conczin.mca.server.world.data.FamilyTreeNode;
import net.conczin.mca.server.world.data.PlayerSaveData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public final class Surnames {
    private static final int MAX_DEPTH = 16;

    private Surnames() {
    }

    public static void update(VillagerEntityMCA villager) {
        if (!(villager.level() instanceof ServerLevel world)) {
            return;
        }

        String current = (villager.getCustomName() == null ? "" : villager.getCustomName().getString());
        if (current == null || current.isBlank()) {
            return;
        }

        SurnameRegistry registry = SurnameRegistry.get(world.getServer());
        String surname = registry.get(villager.getUUID());
        if (surname == null && (surname = existingSurname(current)) != null) {
            registry.set(villager.getUUID(), surname);
        }
        if (surname == null) {
            FamilyTree tree = FamilyTree.get(world);
            FamilyTreeNode node = villager.getRelationships().getFamilyEntry();
            surname = resolve(tree, registry, node, regionOf(villager), 0);
            if (surname == null) {
                return;
            }
        }

        String updated = SurnameText.withSurname(current, SurnameText.display(surname, villager.getGenetics().getGender()));
        if (!updated.equals(current)) {
            villager.setCustomName(net.minecraft.network.chat.Component.literal(updated));
        }
    }

    @Nullable
    private static String resolve(FamilyTree tree, SurnameRegistry registry, FamilyTreeNode node, String region, int depth) {
        String surname = registry.get(node.id());
        if (surname != null) {
            return surname;
        }
        if (node.isPlayer() || depth > MAX_DEPTH) {
            return null;
        }

        String existing = existingSurname(node.getName());
        if (existing != null) {
            registry.set(node.id(), existing);
            return existing;
        }

        String fatherSurname = tree.getOrEmpty(node.father())
                .map(father -> resolve(tree, registry, father, region, depth + 1))
                .orElse(null);
        String motherSurname = tree.getOrEmpty(node.mother())
                .map(mother -> resolve(tree, registry, mother, region, depth + 1))
                .orElse(null);

        if (fatherSurname != null) {
            surname = fatherSurname;
        } else if (motherSurname != null) {
            surname = motherSurname;
        } else {
            surname = SurnameLists.pick(region);
        }

        registry.set(node.id(), surname);
        node.setName(SurnameText.withSurname(node.getName(), SurnameText.display(surname, node.gender())));
        return surname;
    }

    @Nullable
    private static String existingSurname(String name) {
        String trimmed = name == null ? "" : name.trim();
        int space = trimmed.lastIndexOf(' ');
        if (space <= 0 || space == trimmed.length() - 1) {
            return null;
        }
        String surname = SurnameText.sanitize(trimmed.substring(space + 1));
        return surname.isEmpty() ? null : surname;
    }

    private static String regionOf(Entity entity) {
        try {
            return Names.getCitizenNation(entity);
        } catch (RuntimeException e) {
            return SurnameLists.DEFAULT_REGION;
        }
    }

    public static void onEditorRename(VillagerEntityMCA villager) {
        if (!(villager.level() instanceof ServerLevel world)) {
            return;
        }
        String surname = existingSurname((villager.getCustomName() == null ? "" : villager.getCustomName().getString()));
        if (surname == null) {
            return;
        }
        SurnameRegistry registry = SurnameRegistry.get(world.getServer());
        String current = registry.get(villager.getUUID());
        if (current == null || !surname.equals(SurnameText.display(current, villager.getGenetics().getGender()))) {
            registry.set(villager.getUUID(), surname);
        }
    }

    public static int fillMissing(ServerLevel world) {
        FamilyTree tree = FamilyTree.get(world);
        SurnameRegistry registry = SurnameRegistry.get(world.getServer());
        List<FamilyTreeNode> missing = ((FamilyTreeAccessor) tree).mcavie$getEntries().values().stream()
                .filter(node -> !node.isPlayer() && registry.get(node.id()) == null)
                .toList();
        int filled = 0;
        for (FamilyTreeNode node : missing) {
            if (registry.get(node.id()) != null || resolve(tree, registry, node, SurnameLists.DEFAULT_REGION, 0) != null) {
                filled++;
            }
        }
        return filled;
    }

    /** Met en majuscules le nom de famille déjà présent dans les fiches de l'arbre (anciens mondes). */
    public static void uppercaseTree(ServerLevel world) {
        FamilyTree tree = FamilyTree.get(world);
        SurnameRegistry registry = SurnameRegistry.get(world.getServer());
        for (FamilyTreeNode node : ((FamilyTreeAccessor) tree).mcavie$getEntries().values()) {
            String surname = registry.get(node.id());
            if (surname == null || node.getName() == null) {
                continue;
            }
            String display = SurnameText.display(surname, node.gender());
            String first = SurnameText.firstName(node.getName(), display);
            if (first.equals(node.getName().trim())) {
                continue;
            }
            String updated = SurnameText.withSurname(first, display);
            if (!updated.equals(node.getName())) {
                node.setName(updated);
            }
        }
    }

    /** Joueur dont le nom MCA garde un nom de famille en minuscules. */
    public static void uppercasePlayer(ServerPlayer player) {
        String surname = SurnameRegistry.get(player.level().getServer()).get(player.getUUID());
        if (surname == null) {
            return;
        }
        PlayerSaveData data = PlayerSaveData.get(player);
        CompoundTag entityData = data.getEntityData();
        String name = entityData != null && entityData.contains("villagerName") ? com.maitreyoshi.mcavie.util.Nbt.getString(entityData, "villagerName", "") : null;
        if (name == null) {
            name = FamilyTree.get(player.serverLevel()).getOrEmpty(player.getUUID()).map(FamilyTreeNode::getName).orElse(null);
        }
        if (name != null && !SurnameText.withSurname(SurnameText.firstName(name, surname), surname).equals(name.trim())) {
            setPlayerSurname(player, surname, true);
        }
    }

    public static void nameParents(ServerLevel world, VillagerEntityMCA villager, String surname) {
        FamilyTree tree = FamilyTree.get(world);
        SurnameRegistry registry = SurnameRegistry.get(world.getServer());
        FamilyTreeNode node = villager.getRelationships().getFamilyEntry();
        tree.getOrEmpty(node.father()).ifPresent(father -> nameNode(registry, father, surname));
        tree.getOrEmpty(node.mother()).ifPresent(mother -> {
            String maiden = SurnameLists.pick(regionOf(villager));
            for (int i = 0; i < 5 && maiden.equalsIgnoreCase(surname); i++) {
                maiden = SurnameLists.pick(regionOf(villager));
            }
            nameNode(registry, mother, maiden);
        });
    }

    private static void nameNode(SurnameRegistry registry, FamilyTreeNode node, String surname) {
        if (node.isPlayer() || registry.get(node.id()) != null || existingSurname(node.getName()) != null) {
            return;
        }
        registry.set(node.id(), surname);
        node.setName(SurnameText.withSurname(node.getName(), SurnameText.display(surname, node.gender())));
    }

    public static void assign(ServerLevel world, FamilyTreeNode node) {
        resolve(FamilyTree.get(world), SurnameRegistry.get(world.getServer()), node, SurnameLists.DEFAULT_REGION, 0);
    }

    @Nullable
    public static String babySurname(ServerLevel world, Entity near, UUID father, UUID mother) {
        FamilyTree tree = FamilyTree.get(world);
        SurnameRegistry registry = SurnameRegistry.get(world.getServer());
        for (UUID parent : new UUID[]{father, mother}) {
            if (!FamilyTreeNode.isValid(parent)) {
                continue;
            }
            String surname = registry.get(parent);
            if (surname == null) {
                surname = tree.getOrEmpty(parent)
                        .map(node -> resolve(tree, registry, node, regionOf(near), 0))
                        .orElse(null);
            }
            if (surname != null) {
                return surname;
            }
        }
        return null;
    }

    public static String randomSurnameFor(Entity entity) {
        return SurnameLists.pick(regionOf(entity));
    }

    public static void setPlayerSurname(ServerPlayer player, String surname, boolean renameNow) {
        ServerLevel world = player.serverLevel();
        SurnameRegistry registry = SurnameRegistry.get(world.getServer());
        String previous = registry.get(player.getUUID());
        registry.set(player.getUUID(), surname);

        if (renameNow) {
            FamilyTreeNode node = FamilyTree.get(world).getOrCreate(player);
            PlayerSaveData data = PlayerSaveData.get(player);
            CompoundTag entityData = data.getEntityData();
            String oldName = entityData != null && entityData.contains("villagerName")
                    ? com.maitreyoshi.mcavie.util.Nbt.getString(entityData, "villagerName", "")
                    : node.getName();
            String first = SurnameText.firstName(oldName, previous);
            if (first.isBlank()) {
                first = player.getGameProfile().getName();
            }
            String fullName = SurnameText.withSurname(first, surname);

            node.setName(fullName);
            if (data.isEntityDataSet() && entityData != null) {
                CompoundTag copy = entityData.copy();
                copy.putString("villagerName", fullName);
                data.setEntityData(copy);
                world.players().forEach(p -> Network.sendToPlayer(new PlayerDataMessage(player.getUUID(), copy), p));
            }
        }

        SurnameNetwork.sendOwnSurname(player, surname);
    }
}
