package com.maitreyoshi.mcavie.life;

import com.maitreyoshi.mcavie.SurnameRegistry;
import com.maitreyoshi.mcavie.Surnames;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.VillagerFactory;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.conczin.mca.server.world.data.FamilyTree;
import net.conczin.mca.server.world.data.FamilyTreeNode;
import net.conczin.mca.util.WorldUtils;
import net.minecraft.entity.SpawnReason;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Commandes de dev (client de dev seulement) pour tester les familles sans attendre les grossesses :
 * /devchild [nombre] [âge] : enfants du joueur (et de son conjoint s'il en a un)
 * /devchild grand [nombre] [âge] : petits-enfants, via un enfant adulte du joueur (créé si besoin)
 */
public final class DevChildCommand {
    private DevChildCommand() {
    }

    public static void register() {
        CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) -> {
            LiteralArgumentBuilder<ServerCommandSource> root = CommandManager.literal("devchild").requires(s -> s.hasPermissionLevel(2));
            root.executes(ctx -> children(ctx, 1, 20, false))
                    .then(CommandManager.argument("count", IntegerArgumentType.integer(1, 10))
                            .executes(ctx -> children(ctx, IntegerArgumentType.getInteger(ctx, "count"), 20, false))
                            .then(CommandManager.argument("age", IntegerArgumentType.integer(0, 90))
                                    .executes(ctx -> children(ctx, IntegerArgumentType.getInteger(ctx, "count"), IntegerArgumentType.getInteger(ctx, "age"), false))))
                    .then(CommandManager.literal("grand")
                            .executes(ctx -> children(ctx, 1, 20, true))
                            .then(CommandManager.argument("count", IntegerArgumentType.integer(1, 10))
                                    .executes(ctx -> children(ctx, IntegerArgumentType.getInteger(ctx, "count"), 20, true))
                                    .then(CommandManager.argument("age", IntegerArgumentType.integer(0, 90))
                                            .executes(ctx -> children(ctx, IntegerArgumentType.getInteger(ctx, "count"), IntegerArgumentType.getInteger(ctx, "age"), true)))));
            dispatcher.register(root);
        });
    }

    private static int children(CommandContext<ServerCommandSource> ctx, int count, int age, boolean grand) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        ServerWorld world = player.getServerWorld();
        FamilyTree tree = FamilyTree.get(world);
        FamilyTreeNode parent = tree.getOrCreate(player);
        if (grand) {
            VillagerEntityMCA adult = adultChild(world, tree, parent);
            if (adult == null) {
                adult = spawnChild(world, player.getPos(), parent, Math.max(age + 20, 25));
            }
            parent = tree.getOrCreate(adult);
        }
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Vec3d pos = player.getPos().add(world.random.nextDouble() * 4 - 2, 0, world.random.nextDouble() * 4 - 2);
            VillagerEntityMCA child = spawnChild(world, pos, parent, age);
            names.add(child.getName().getString());
        }
        ctx.getSource().sendFeedback(() -> Text.literal((grand ? "Petits-enfants : " : "Enfants : ") + String.join(", ", names)), false);
        return count;
    }

    @Nullable
    private static VillagerEntityMCA adultChild(ServerWorld world, FamilyTree tree, FamilyTreeNode parent) {
        for (UUID id : parent.children()) {
            if (world.getEntity(id) instanceof VillagerEntityMCA villager && villager.getAgeState() == net.conczin.mca.entity.ai.relationship.AgeState.ADULT) {
                return villager;
            }
        }
        return null;
    }

    private static VillagerEntityMCA spawnChild(ServerWorld world, Vec3d pos, FamilyTreeNode parent, int age) {
        Gender gender = world.random.nextBoolean() ? Gender.MALE : Gender.FEMALE;
        VillagerEntityMCA child = VillagerFactory.newVillager(world).withGender(gender).withPosition(pos).build();
        FamilyTree tree = FamilyTree.get(world);
        FamilyTreeNode node = tree.getOrCreate(child);
        node.assignParent(parent);
        tree.getOrEmpty(parent.partner()).ifPresent(node::assignParent);
        String surname = Surnames.babySurname(world, child, node.father(), node.mother());
        if (surname != null) {
            SurnameRegistry.get(world.getServer()).set(child.getUuid(), surname);
        }
        WorldUtils.spawnEntity(world, child, SpawnReason.BREEDING);
        Surnames.update(child);
        LifeCycle.setAge(child, world, age);
        tree.markDirty();
        return child;
    }
}
