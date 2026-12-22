package com.maitreyoshi.mcavie.aging.client;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.aging.AgingConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.conczin.mca.client.model.MCAModelGeometry;
import net.conczin.mca.client.model.VillagerOverlayModel;
import net.conczin.mca.client.render.VillagerVisuals;
import net.conczin.mca.client.render.layer.VillagerLayer;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

public class AgingLayer extends VillagerLayer {
    private static final Identifier LIGHT_MALE = texture("wrinkles_light_male");
    private static final Identifier STRONG_MALE = texture("wrinkles_strong_male");
    private static final Identifier LIGHT_FEMALE = texture("wrinkles_light_female");
    private static final Identifier STRONG_FEMALE = texture("wrinkles_strong_female");
    private static final Identifier BEARD_FULL = texture("beard_full");
    private static final Identifier BEARD_STUBBLE = texture("beard_stubble");

    public AgingLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
        super(renderer, new VillagerOverlayModel(
                LayerDefinition.create(MCAModelGeometry.overlayData(new CubeDeformation(0.03F), false), 64, 64).bakeRoot(), false).hideWears());
    }

    private static Identifier texture(String name) {
        return MCAVie.id("textures/entity/aging/" + name + ".png");
    }

    @Override
    protected boolean isTranslucent() {
        return true;
    }

    @Override
    protected void renderFinal(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, VillagerVisuals visuals, float tickDelta, VillagerLayer.Visibility visibility) {
        Entity entity = AgingClient.entity(state);
        VillagerEntityMCA villager = AgingClient.villager(state);
        if (entity == null || villager == null || !getParentModel().head.visible) {
            return;
        }
        Identifier skin = skin(villager);
        Identifier overlay = overlay(villager, entity);
        if (skin == null && overlay == null) {
            return;
        }
        AvatarRenderState modelState = model.capture(getParentModel(), state, visuals, false, false, true);
        int coords = LivingEntityRenderer.getOverlayCoords(state, 0.0F);
        if (skin != null) {
            renderModel(pose, collector, light, state, modelState, -1, skin, coords, visibility);
        }
        if (overlay != null) {
            renderModel(pose, collector, light, state, modelState, -1, overlay, coords, visibility);
        }
    }

    @Nullable
    private static Identifier skin(VillagerEntityMCA villager) {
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
    private static Identifier overlay(VillagerEntityMCA villager, Entity entity) {
        AgingConfig config = AgingConfig.get();
        if (villager.getGenetics().getGender() != Gender.MALE || Aging.years(villager) < config.greyBeardAge
                || AgingClient.hash(entity.getUUID(), 1) >= config.greyBeardChance) {
            return null;
        }
        return AgingClient.hash(entity.getUUID(), 2) < 0.5f ? BEARD_FULL : BEARD_STUBBLE;
    }
}
