package com.maitreyoshi.mcavie.aging.client;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.aging.AgingConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.conczin.mca.client.model.MCAModelGeometry;
import net.conczin.mca.client.model.VillagerOverlayModel;
import net.conczin.mca.client.render.layer.VillagerLayer;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.VillagerLike;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

public class AgingLayer<T extends LivingEntity> extends VillagerLayer<T> {
    private static final ResourceLocation LIGHT_MALE = texture("wrinkles_light_male");
    private static final ResourceLocation STRONG_MALE = texture("wrinkles_strong_male");
    private static final ResourceLocation LIGHT_FEMALE = texture("wrinkles_light_female");
    private static final ResourceLocation STRONG_FEMALE = texture("wrinkles_strong_female");
    private static final ResourceLocation BEARD_FULL = texture("beard_full");
    private static final ResourceLocation BEARD_STUBBLE = texture("beard_stubble");

    public AgingLayer(RenderLayerParent<T, PlayerModel<T>> renderer) {
        super(renderer, new VillagerOverlayModel<T>(
                LayerDefinition.create(MCAModelGeometry.overlayData(new CubeDeformation(0.03F), false), 64, 64).bakeRoot(), false).hideWears());
    }

    private static ResourceLocation texture(String name) {
        return MCAVie.id("textures/entity/aging/" + name + ".png");
    }

    @Nullable
    static VillagerEntityMCA source(LivingEntity entity) {
        if (entity instanceof VillagerEntityMCA villager) {
            return villager;
        }
        return entity instanceof Player player ? AgingClient.look(player) : null;
    }

    @Override
    protected boolean isTranslucent() {
        return true;
    }

    @Override
    protected void renderLayer(PoseStack transform, MultiBufferSource provider, int light, T entity, VillagerLike<?> appearance, float tickDelta, VillagerLayer.Visibility visibility) {
        VillagerEntityMCA villager = source(entity);
        if (villager == null || !getParentModel().head.visible) {
            return;
        }
        ResourceLocation skin = skin(villager);
        ResourceLocation overlay = overlay(villager, entity);
        if (skin == null && overlay == null) {
            return;
        }
        model.setAllVisible(false);
        model.head.visible = true;
        int coords = LivingEntityRenderer.getOverlayCoords(entity, 0.0F);
        if (skin != null) {
            renderModel(transform, provider, light, -1, skin, coords, visibility);
        }
        if (overlay != null) {
            renderModel(transform, provider, light, -1, overlay, coords, visibility);
        }
    }

    @Nullable
    private static ResourceLocation skin(VillagerEntityMCA villager) {
        AgingConfig config = AgingConfig.get();
        int years = Aging.years(villager);
        if (!config.wrinkles || years < config.lightWrinklesAge) {
            return null;
        }
        boolean strong = years >= config.strongWrinklesAge;
        if (villager.getGenetics().getGender() == Gender.FEMALE) {
            return strong ? STRONG_FEMALE : LIGHT_FEMALE;
        }
        return strong ? STRONG_MALE : LIGHT_MALE;
    }

    @Nullable
    private static ResourceLocation overlay(VillagerEntityMCA villager, LivingEntity entity) {
        AgingConfig config = AgingConfig.get();
        if (villager.getGenetics().getGender() != Gender.MALE || Aging.years(villager) < config.greyBeardAge
                || AgingClient.hash(entity.getUUID(), 1) >= config.greyBeardChance) {
            return null;
        }
        return AgingClient.hash(entity.getUUID(), 2) < 0.5f ? BEARD_FULL : BEARD_STUBBLE;
    }
}
