package com.maitreyoshi.mcavie.life;

import net.minecraft.server.permissions.Permissions;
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
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;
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
            LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("devchild").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
            root.executes(ctx -> children(ctx, 1, 20, false))
                    .then(Commands.argument("count", IntegerArgumentType.integer(1, 10))
                            .executes(ctx -> children(ctx, IntegerArgumentType.getInteger(ctx, "count"), 20, false))
                            .then(Commands.argument("age", IntegerArgumentType.integer(0, 90))
                                    .executes(ctx -> children(ctx, IntegerArgumentType.getInteger(ctx, "count"), IntegerArgumentType.getInteger(ctx, "age"), false))))
                    .then(Commands.literal("grand")
                            .executes(ctx -> children(ctx, 1, 20, true))
                            .then(Commands.argument("count", IntegerArgumentType.integer(1, 10))
                                    .executes(ctx -> children(ctx, IntegerArgumentType.getInteger(ctx, "count"), 20, true))
                                    .then(Commands.argument("age", IntegerArgumentType.integer(0, 90))
                                            .executes(ctx -> children(ctx, IntegerArgumentType.getInteger(ctx, "count"), IntegerArgumentType.getInteger(ctx, "age"), true)))));
            dispatcher.register(root);
        });
    }

    private static int children(CommandContext<CommandSourceStack> ctx, int count, int age, boolean grand) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ServerLevel world = player.level();
        FamilyTree tree = FamilyTree.get(world);
        FamilyTreeNode parent = tree.getOrCreate(player);
        if (grand) {
            VillagerEntityMCA adult = adultChild(world, tree, parent);
            if (adult == null) {
                adult = spawnChild(world, player.position(), parent, Math.max(age + 20, 25));
            }
            parent = tree.getOrCreate(adult);
        }
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Vec3 pos = player.position().add(world.getRandom().nextDouble() * 4 - 2, 0, world.getRandom().nextDouble() * 4 - 2);
            VillagerEntityMCA child = spawnChild(world, pos, parent, age);
            names.add(child.getName().getString());
        }
        ctx.getSource().sendSuccess(() -> Component.literal((grand ? "Petits-enfants : " : "Enfants : ") + String.join(", ", names)), false);
        return count;
    }

    @Nullable
    private static VillagerEntityMCA adultChild(ServerLevel world, FamilyTree tree, FamilyTreeNode parent) {
        for (UUID id : parent.children()) {
            if (world.getEntity(id) instanceof VillagerEntityMCA villager && villager.getAgeState() == net.conczin.mca.entity.ai.relationship.AgeState.ADULT) {
                return villager;
            }
        }
        return null;
    }

    private static VillagerEntityMCA spawnChild(ServerLevel world, Vec3 pos, FamilyTreeNode parent, int age) {
        Gender gender = world.getRandom().nextBoolean() ? Gender.MALE : Gender.FEMALE;
        VillagerEntityMCA child = VillagerFactory.newVillager(world).withGender(gender).withPosition(pos).build();
        FamilyTree tree = FamilyTree.get(world);
        FamilyTreeNode node = tree.getOrCreate(child);
        node.assignParent(parent);
        tree.getOrEmpty(parent.partner()).ifPresent(node::assignParent);
        String surname = Surnames.babySurname(world, child, node.father(), node.mother());
        if (surname != null) {
            SurnameRegistry.get(world.getServer()).set(child.getUUID(), surname);
        }
        WorldUtils.spawnEntity(world, child, EntitySpawnReason.BREEDING);
        Surnames.update(child);
        LifeCycle.setAge(child, world, age);
        tree.setDirty();
        return child;
    }
}
