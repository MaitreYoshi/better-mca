package com.maitreyoshi.mcavie.aging.client;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.aging.AgingConfig;
import net.conczin.mca.client.model.CommonVillagerModel;
import net.conczin.mca.client.model.PlayerEntityExtendedModel;
import net.conczin.mca.client.model.VillagerEntityModelMCA;
import net.conczin.mca.client.render.layer.VillagerLayer;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/** Rides et barbe grise des joueurs âgés (apparence MCA), comme AgingLayer pour les villageois. */
public class PlayerAgingLayer extends VillagerLayer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    private static final Identifier LIGHT_MALE = texture("wrinkles_light_male");
    private static final Identifier STRONG_MALE = texture("wrinkles_strong_male");
    private static final Identifier LIGHT_FEMALE = texture("wrinkles_light_female");
    private static final Identifier STRONG_FEMALE = texture("wrinkles_strong_female");
    private static final Identifier BEARD_FULL = texture("beard_full");
    private static final Identifier BEARD_STUBBLE = texture("beard_stubble");

    public PlayerAgingLayer(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> renderer) {
        super(renderer, new PlayerEntityExtendedModel<>(
                TexturedModelData.of(VillagerEntityModelMCA.bodyData(new Dilation(0.03F)), 64, 64).createModel()));
    }

    private static Identifier texture(String name) {
        return MCAVie.id("textures/entity/aging/" + name + ".png");
    }

    @Nullable
    private static VillagerEntityMCA look(AbstractClientPlayerEntity player) {
        return CommonVillagerModel.getVillager(player) instanceof VillagerEntityMCA villager && Aging.years(villager) >= 0 ? villager : null;
    }

    @Override
    public void render(MatrixStack transform, VertexConsumerProvider provider, int light, AbstractClientPlayerEntity player, float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        if (!(getContextModel() instanceof PlayerEntityExtendedModel<?>) || (getSkin(player) == null && getOverlay(player) == null)) {
            return;
        }
        model.setVisible(false);
        model.head.visible = true;
        super.render(transform, provider, light, player, limbAngle, limbDistance, tickDelta, animationProgress, headYaw, headPitch);
    }

    @Override
    protected boolean isTranslucent() {
        return true;
    }

    @Nullable
    @Override
    public Identifier getSkin(AbstractClientPlayerEntity player) {
        VillagerEntityMCA villager = look(player);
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
    protected Identifier getOverlay(AbstractClientPlayerEntity player) {
        VillagerEntityMCA villager = look(player);
        AgingConfig config = AgingConfig.get();
        if (villager == null || villager.getGenetics().getGender() != Gender.MALE || Aging.years(villager) < config.greyBeardAge
                || AgingClient.hash(player.getUuid(), 1) >= config.greyBeardChance) {
            return null;
        }
        return AgingClient.hash(player.getUuid(), 2) < 0.5f ? BEARD_FULL : BEARD_STUBBLE;
    }
}
