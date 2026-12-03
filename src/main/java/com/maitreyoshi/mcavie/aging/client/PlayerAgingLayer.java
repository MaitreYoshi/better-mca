package com.maitreyoshi.mcavie.aging.client;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.aging.AgingConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.conczin.mca.client.model.PlayerEntityExtendedModel;
import net.conczin.mca.client.model.VillagerEntityModelMCA;
import net.conczin.mca.client.render.layer.VillagerLayer;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Rides et barbe grise des joueurs âgés (apparence MCA), comme AgingLayer pour les villageois. */
public class PlayerAgingLayer extends VillagerLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation LIGHT_MALE = texture("wrinkles_light_male");
    private static final ResourceLocation STRONG_MALE = texture("wrinkles_strong_male");
    private static final ResourceLocation LIGHT_FEMALE = texture("wrinkles_light_female");
    private static final ResourceLocation STRONG_FEMALE = texture("wrinkles_strong_female");
    private static final ResourceLocation BEARD_FULL = texture("beard_full");
    private static final ResourceLocation BEARD_STUBBLE = texture("beard_stubble");

    public PlayerAgingLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer, new PlayerEntityExtendedModel<>(
                LayerDefinition.create(VillagerEntityModelMCA.bodyData(new CubeDeformation(0.03F)), 64, 64).bakeRoot()));
    }

    private static ResourceLocation texture(String name) {
        return MCAVie.id("textures/entity/aging/" + name + ".png");
    }

    @Override
    public void render(PoseStack transform, MultiBufferSource provider, int light, AbstractClientPlayer player, float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        if (!(getParentModel() instanceof PlayerEntityExtendedModel<?>) || (getSkin(player) == null && getOverlay(player) == null)) {
            return;
        }
        model.setAllVisible(false);
        model.head.visible = true;
        super.render(transform, provider, light, player, limbAngle, limbDistance, tickDelta, animationProgress, headYaw, headPitch);
    }

    // MCA trace la surcouche (barbe) avec un alpha nul : on la rend opaque
    @Override
    protected void renderModel(PoseStack pose, MultiBufferSource provider, int light, PlayerModel<AbstractClientPlayer> model, int color, ResourceLocation texture, int overlay, boolean visible, boolean glowing) {
        super.renderModel(pose, provider, light, model, color | 0xFF000000, texture, overlay, visible, glowing);
    }

    @Override
    protected boolean isTranslucent() {
        return true;
    }

    @Nullable
    @Override
    public ResourceLocation getSkin(AbstractClientPlayer player) {
        VillagerEntityMCA villager = AgingClient.look(player);
        AgingConfig config = AgingConfig.get();
        if (villager == null || !config.wrinkles || Aging.years(villager) < config.lightWrinklesAge) {
            return null;
        }
        boolean strong = Aging.years(villager) >= config.strongWrinklesAge;
        if (villager.getGenetics().getGender() == Gender.FEMALE) {
            return strong ? STRONG_FEMALE : LIGHT_FEMALE;
        }
        return strong ? STRONG_MALE : LIGHT_MALE;
    }

    @Nullable
    @Override
    protected ResourceLocation getOverlay(AbstractClientPlayer player) {
        VillagerEntityMCA villager = AgingClient.look(player);
        AgingConfig config = AgingConfig.get();
        if (villager == null || villager.getGenetics().getGender() != Gender.MALE || Aging.years(villager) < config.greyBeardAge
                || AgingClient.hash(player.getUUID(), 1) >= config.greyBeardChance) {
            return null;
        }
        return AgingClient.hash(player.getUUID(), 2) < 0.5f ? BEARD_FULL : BEARD_STUBBLE;
    }
}
