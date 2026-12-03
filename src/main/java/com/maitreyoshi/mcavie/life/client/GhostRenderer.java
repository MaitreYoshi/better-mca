package com.maitreyoshi.mcavie.life.client;

import com.maitreyoshi.mcavie.life.GhostEntity;
import com.maitreyoshi.mcavie.mixin.client.LimbAnimatorAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/** Dessine le fantôme avec le rendu MCA du défunt, blanchâtre et translucide. */
public class GhostRenderer extends EntityRenderer<GhostEntity> {
    /** Lus par le mixin de VillagerLayer : les couches MCA passent en translucide et pâlissent. */
    public static boolean active;
    public static float alpha = 0.45f;
    private static final float ALPHA = 0.45f;
    private static boolean warned;

    public GhostRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0;
    }

    @Override
    public ResourceLocation getTextureLocation(GhostEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    private static LivingEntity body(GhostEntity ghost) {
        CompoundTag look = ghost.look();
        if (look.isEmpty()) {
            com.maitreyoshi.mcavie.life.Ghosts.debug("client : apparence vide (données synchronisées trop grosses ou illisibles)");
            return null;
        }
        if (ghost.clientBody instanceof LivingEntity body && look == ghost.clientLook) {
            return body;
        }
        ghost.clientLook = look;
        ghost.clientBody = null;
        CompoundTag nbt = look.copy();
        nbt.remove("isPanicking"); // mort en panique : le fantôme revient apaisé
        Entity entity = EntityType.create(nbt, ghost.level()).orElse(null);
        if (entity instanceof LivingEntity body) {
            body.setId(com.maitreyoshi.mcavie.compat.client.GuiEntity.fakeId());
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                body.setItemSlot(slot, ItemStack.EMPTY);
            }
            body.setCustomName(null);
            ghost.clientBody = body;
            return body;
        }
        com.maitreyoshi.mcavie.life.Ghosts.debug("client : corps non recréé depuis l'apparence (id " + com.maitreyoshi.mcavie.util.Nbt.getString(look, "id", "?") + ")");
        return null;
    }

    private static void sync(GhostEntity ghost, LivingEntity body) {
        body.setPosRaw(ghost.getX(), ghost.getY(), ghost.getZ());
        body.xo = ghost.xo;
        body.yo = ghost.yo;
        body.zo = ghost.zo;
        body.xOld = ghost.xOld;
        body.yOld = ghost.yOld;
        body.zOld = ghost.zOld;
        body.setYRot(ghost.getYRot());
        body.yRotO = ghost.yRotO;
        body.setXRot(ghost.getXRot());
        body.xRotO = ghost.xRotO;
        body.yBodyRot = ghost.yBodyRot;
        body.yBodyRotO = ghost.yBodyRotO;
        body.yHeadRot = ghost.yHeadRot;
        body.yHeadRotO = ghost.yHeadRotO;
        body.tickCount = ghost.tickCount;
        body.setOnGround(ghost.onGround());
        LimbAnimatorAccessor from = (LimbAnimatorAccessor) ghost.walkAnimation;
        LimbAnimatorAccessor to = (LimbAnimatorAccessor) body.walkAnimation;
        to.mcavie$setPrevSpeed(from.mcavie$getPrevSpeed());
        to.mcavie$setSpeed(from.mcavie$getSpeed());
        to.mcavie$setPos(from.mcavie$getPos());
    }

    @Override
    @SuppressWarnings("unchecked")
    public void render(GhostEntity ghost, float yaw, float tickDelta, PoseStack matrices, MultiBufferSource consumers, int light) {
        LivingEntity body = body(ghost);
        if (body == null) {
            return;
        }
        sync(ghost, body);
        alpha = ALPHA * Math.min(1f, (ghost.tickCount + tickDelta) / 30f);
        active = true;
        PoseStack isolated = new PoseStack();
        isolated.last().pose().set(matrices.last().pose());
        isolated.last().normal().set(matrices.last().normal());
        try {
            ((EntityRenderer<LivingEntity>) (EntityRenderer<?>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(body))
                    .render(body, yaw, tickDelta, isolated, consumers, LightTexture.FULL_BRIGHT);
        } catch (RuntimeException e) {
            if (!warned) {
                warned = true;
                com.maitreyoshi.mcavie.MCAVie.LOGGER.warn("Ghost render failed", e);
            }
            ghost.clientBody = null;
        } finally {
            active = false;
        }
    }

    /** Couleur ARVB tirée vers un blanc bleuté, avec l'alpha du fantôme. */
    public static int pale(int color) {
        int r = color >> 16 & 0xFF;
        int g = color >> 8 & 0xFF;
        int b = color & 0xFF;
        int a = (int) (255 * alpha);
        return a << 24 | pale(r, 0) << 16 | pale(g, 5) << 8 | pale(b, 20);
    }

    private static int pale(int c, int extra) {
        return Math.min(255, 140 + c * 115 / 255 + extra);
    }
}
