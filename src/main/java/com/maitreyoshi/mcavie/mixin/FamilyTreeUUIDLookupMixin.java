package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.tree.server.mixin.FamilyTreeAccessor;
import net.conczin.mca.network.c2s.FamilyTreeUUIDLookup;
import net.conczin.mca.server.world.data.FamilyTree;
import net.conczin.mca.server.world.data.FamilyTreeNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Mixin(value = FamilyTreeUUIDLookup.class, remap = false)
public abstract class FamilyTreeUUIDLookupMixin {
    @Redirect(method = "handleServer", at = @At(value = "INVOKE", target = "Lnet/conczin/mca/server/world/data/FamilyTree;getAllWithNameContaining(Ljava/lang/String;I)Ljava/util/List;"))
    private List<FamilyTreeNode> mcavie$looseSearch(FamilyTree tree, String search, int limit) {
        String query = mcavie$normalize(search);
        if (query.isEmpty() || limit <= 0) {
            return List.of();
        }
        return ((FamilyTreeAccessor) tree).mcavie$getEntries().values().stream()
                .filter(node -> mcavie$matches(mcavie$normalize(node.getName()), query))
                .sorted(Comparator.comparing((FamilyTreeNode node) -> !mcavie$normalize(node.getName()).equals(query))
                        .thenComparing(FamilyTreeNode::isDeceased)
                        .thenComparing(FamilyTreeNode::getName))
                .limit(limit)
                .toList();
    }

    @Unique
    private static boolean mcavie$matches(String name, String query) {
        if (name.startsWith(query)) {
            return true;
        }
        for (String word : name.split(" ")) {
            if (word.startsWith(query)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private static String mcavie$normalize(String text) {
        if (text == null) {
            return "";
        }
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }
}
