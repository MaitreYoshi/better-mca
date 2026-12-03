package com.maitreyoshi.mcavie.aging.client;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.aging.AgingConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.conczin.mca.client.model.VillagerEntityModelMCA;
import net.conczin.mca.client.model.PlayerEntityExtendedModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.conczin.mca.client.render.layer.VillagerLayer;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/** Rides et barbe grise des joueurs âgés (apparence MCA), comme AgingLayer pour les villageois. */
public class PlayerAgingLayer extends VillagerLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier LIGHT_MALE = texture("wrinkles_light_male");
    private static final Identifier STRONG_MALE = texture("wrinkles_strong_male");
    private static final Identifier LIGHT_FEMALE = texture("wrinkles_light_female");
    private static final Identifier STRONG_FEMALE = texture("wrinkles_strong_female");
    private static final Identifier BEARD_FULL = texture("beard_full");
    private static final Identifier BEARD_STUBBLE = texture("beard_stubble");

    public PlayerAgingLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
        super(renderer, model());
    }

    private static PlayerModel model() {
        return new PlayerEntityExtendedModel<>(
                LayerDefinition.create(VillagerEntityModelMCA.bodyData(new CubeDeformation(0.03F)), 64, 64).bakeRoot())
                .receiveDeferredAnimationPose().hideWears();
    }

    private static Identifier texture(String name) {
        return MCAVie.id("textures/entity/aging/" + name + ".png");
    }

    @Override
    protected void prepareModel(AvatarRenderState state) {
        setAllVisible(model, false);
        model.head.visible = true;
    }

    // MCA trace la surcouche (barbe) avec un alpha nul : on la rend opaque
    @Override
    protected void renderModel(PoseStack pose, SubmitNodeCollector collector, int light, PlayerModel model, int color, Identifier texture, int overlay, boolean visible, boolean glowing, AvatarRenderState state) {
        super.renderModel(pose, collector, light, model, color | 0xFF000000, texture, overlay, visible, glowing, state);
    }

    @Override
    protected boolean isTranslucent() {
        return true;
    }

    @Nullable
    @Override
    public Identifier getSkin(AvatarRenderState state) {
        VillagerEntityMCA villager = AgingClient.look(AgingClient.player(state));
        AgingConfig config = AgingConfig.get();
        if (villager == null || !config.wrinkles) {
            return null;
        }
        int years = Aging.years(villager);
        if (years < config.lightWrinklesAge) {
            return null;
        }
        boolean strong = years >= config.strongWrinklesAge;
        if (villager.getGenetics().getGender() == Gender.FEMALE) {
            return strong ? STRONG_FEMALE : LIGHT_FEMALE;
        }
        return strong ? STRONG_MALE : LIGHT_MALE;
    }

    @Nullable
    @Override
    protected Identifier getOverlay(AvatarRenderState state) {
        VillagerEntityMCA villager = AgingClient.look(AgingClient.player(state));
        AgingConfig config = AgingConfig.get();
        if (villager == null || villager.getGenetics().getGender() != Gender.MALE || Aging.years(villager) < config.greyBeardAge
                || AgingClient.hash(AgingClient.player(state).getUUID(), 1) >= config.greyBeardChance) {
            return null;
        }
        return AgingClient.hash(AgingClient.player(state).getUUID(), 2) < 0.5f ? BEARD_FULL : BEARD_STUBBLE;
    }
}
