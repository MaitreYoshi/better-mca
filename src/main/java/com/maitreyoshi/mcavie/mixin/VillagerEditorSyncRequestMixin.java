package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.Surnames;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.network.c2s.VillagerEditorSyncRequest;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(value = VillagerEditorSyncRequest.class, remap = false)
public abstract class VillagerEditorSyncRequestMixin {
    @Shadow
    @Final
    private String command;
    @Shadow
    @Final
    private UUID uuid;

    @Inject(method = "handleServer", at = @At("TAIL"))
    private void mcavie$storeEditedSurname(ServerPlayer player, CallbackInfo ci) {
        if ("sync".equals(command) && player.serverLevel().getEntity(uuid) instanceof VillagerEntityMCA villager) {
            Surnames.onEditorRename(villager);
        }
        if (uuid.equals(player.getUUID())) {
            // l'éditeur MCA remet l'apparence adulte : on rétablit le stade d'âge du joueur
            com.maitreyoshi.mcavie.life.PlayerAges.apply(player);
        }
    }

    // Un nom complet tapé dans l'éditeur (« Prénom NOM ») retrouve la fiche existante, joueur compris,
    // même si l'arbre range le nom de famille à part : MCA créait sinon une nouvelle personne homonyme.
    @Inject(method = "getFamilyNode", at = @At("HEAD"), cancellable = true)
    private void mcavie$findByFullName(ServerPlayer player, net.conczin.mca.server.world.data.FamilyTree tree, String name,
                                       net.conczin.mca.entity.ai.relationship.Gender gender,
                                       org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<java.util.Optional<net.conczin.mca.server.world.data.FamilyTreeNode>> cir) {
        if (name == null || name.isBlank() || tree.getAllWithName(name).findAny().isPresent()) {
            return;
        }
        com.maitreyoshi.mcavie.tree.server.FamilyGraph graph = new com.maitreyoshi.mcavie.tree.server.FamilyGraph(player.level().getServer(), tree);
        String wanted = com.maitreyoshi.mcavie.tree.server.FamilyGraph.normalize(name).replaceAll("[ ]+", " ").trim();
        java.util.List<net.conczin.mca.server.world.data.FamilyTreeNode> found = new java.util.ArrayList<>();
        for (net.conczin.mca.server.world.data.FamilyTreeNode node : graph.all()) {
            String full = com.maitreyoshi.mcavie.tree.server.FamilyGraph.normalize(graph.fullName(node)).replaceAll("[ ]+", " ").trim();
            if (full.equals(wanted)) {
                found.add(node);
            }
        }
        if (found.isEmpty()) {
            return;
        }
        net.conczin.mca.server.world.data.FamilyTreeNode pick = found.stream().filter(n -> n.id().equals(player.getUUID())).findFirst()
                .or(() -> found.stream().filter(net.conczin.mca.server.world.data.FamilyTreeNode::isPlayer).findFirst())
                .orElse(found.get(0));
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.villager_editor.name_unique", name), true);
        cir.setReturnValue(java.util.Optional.of(pick));
    }
}
