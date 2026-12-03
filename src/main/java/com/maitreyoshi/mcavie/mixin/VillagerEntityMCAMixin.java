package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.Surnames;
import com.maitreyoshi.mcavie.aging.AgeHolder;
import com.maitreyoshi.mcavie.aging.Aging;
import com.maitreyoshi.mcavie.life.LifeCycle;
import com.maitreyoshi.mcavie.life.Orientation;
import com.maitreyoshi.mcavie.life.Wellbeing;
import com.maitreyoshi.mcavie.social.Social;
import com.maitreyoshi.mcavie.social.SocialChat;
import com.maitreyoshi.mcavie.work.WorkManager;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VillagerEntityMCA.class)
public abstract class VillagerEntityMCAMixin implements AgeHolder {
    @Unique
    private int mcavie$ageYears = -1;
    @Unique
    private int mcavie$cooldown;
    @Unique
    private int mcavie$checks;
    @Unique
    private boolean mcavie$started;

    @Inject(method = "tick", at = @At("HEAD"))
    private void mcavie$tickHandSwing(CallbackInfo ci) {
        ((LivingEntityInvoker) this).mcavie$tickHandSwing();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void mcavie$checkSurname(CallbackInfo ci) {
        VillagerEntityMCA self = (VillagerEntityMCA) (Object) this;
        if (self.getWorld().isClient || self.isDead()) {
            return;
        }
        WorkManager.keepWorking(self);
        SocialChat.hold(self);
        if (!mcavie$started) {
            mcavie$started = true;
            mcavie$checks = Math.floorMod(self.getId(), 5);
        }
        if (mcavie$cooldown-- > 0) {
            return;
        }
        mcavie$cooldown = 20;
        Orientation.update(self);
        Surnames.update(self);
        LifeCycle.update(self);
        Wellbeing.update(self, mcavie$checks++ % 5 == 0);
        com.maitreyoshi.mcavie.life.SickCare.update(self, mcavie$checks);
        Social.update(self);
        WorkManager.update(self);
        com.maitreyoshi.mcavie.work.RepairErrands.update(self);
    }

    @Inject(method = "convertTo", at = @At("HEAD"))
    private void mcavie$zombified(net.minecraft.entity.EntityType<?> type, boolean keepInventory, CallbackInfoReturnable<?> cir) {
        VillagerEntityMCA self = (VillagerEntityMCA) (Object) this;
        if (type == net.minecraft.entity.EntityType.ZOMBIE_VILLAGER && self.getWorld() instanceof ServerWorld world) {
            com.maitreyoshi.mcavie.village.CivilRegistry.zombified(self, world);
            com.maitreyoshi.mcavie.life.LifeRegistry.get(world.getServer()).setZombified(self.getUuid(),
                    com.maitreyoshi.mcavie.calendar.WorldCalendar.now(world).dayIndex());
            WorkManager.forget(self.getUuid());
        }
    }

    @Inject(method = "onDeath", at = @At("HEAD"), cancellable = true)
    private void mcavie$riseAsZombie(DamageSource source, CallbackInfo ci) {
        VillagerEntityMCA self = (VillagerEntityMCA) (Object) this;
        if (!(self.getWorld() instanceof ServerWorld world) || self.isRemoved()
                || !(source.getAttacker() instanceof net.minecraft.entity.mob.ZombieEntity)
                || !com.maitreyoshi.mcavie.village.VillageConfig.get().zombieKillConverts) {
            return;
        }
        net.minecraft.world.Difficulty difficulty = world.getDifficulty();
        if (difficulty != net.minecraft.world.Difficulty.HARD
                && (difficulty != net.minecraft.world.Difficulty.NORMAL || self.getRandom().nextBoolean())) {
            return;
        }
        if (self.convertTo(net.minecraft.entity.EntityType.ZOMBIE_VILLAGER, false) == null) {
            return;
        }
        if (!self.isSilent()) {
            world.syncWorldEvent(null, net.minecraft.world.WorldEvents.ZOMBIE_INFECTS_VILLAGER, self.getBlockPos(), 0);
        }
        com.maitreyoshi.mcavie.village.VillageNews.zombie(self);
        self.discard();
        ci.cancel();
    }

    @Inject(method = "onDeath", at = @At("HEAD"))
    private void mcavie$announceDeath(DamageSource source, CallbackInfo ci) {
        com.maitreyoshi.mcavie.village.VillageNews.death((VillagerEntityMCA) (Object) this);
    }

    @Inject(method = "initialize(Lnet/minecraft/world/ServerWorldAccess;Lnet/minecraft/world/LocalDifficulty;Lnet/minecraft/entity/SpawnReason;Lnet/minecraft/entity/EntityData;Lnet/minecraft/nbt/NbtCompound;)Lnet/minecraft/entity/EntityData;",
            at = @At("RETURN"), remap = true)
    private void mcavie$announceBirth(net.minecraft.world.ServerWorldAccess world, net.minecraft.world.LocalDifficulty difficulty,
                                      net.minecraft.entity.SpawnReason reason, net.minecraft.entity.EntityData data,
                                      net.minecraft.nbt.NbtCompound nbt, CallbackInfoReturnable<net.minecraft.entity.EntityData> cir) {
        if (reason == net.minecraft.entity.SpawnReason.BREEDING) {
            com.maitreyoshi.mcavie.village.VillageNews.birth((VillagerEntityMCA) (Object) this);
        }
    }

    @Inject(method = "damage", at = @At("RETURN"))
    private void mcavie$hurtFeelings(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        VillagerEntityMCA self = (VillagerEntityMCA) (Object) this;
        if (cir.getReturnValueZ() && amount > 0 && source.getAttacker() != null && self.isAlive()
                && self.getWorld() instanceof ServerWorld world) {
            Wellbeing.addHappiness(world, self.getUuid(), source.getAttacker() instanceof PlayerEntity ? Wellbeing.HIT_BY_PLAYER : Wellbeing.HIT);
            if (source.getAttacker() instanceof VillagerEntityMCA attacker) {
                Social.hit(world, self.getUuid(), attacker.getUuid());
            }
        }
    }

    @Inject(method = "getSoundPitch", at = @At("RETURN"), cancellable = true)
    private void mcavie$olderVoice(CallbackInfoReturnable<Float> cir) {
        float drop = Aging.voicePitchDrop((VillagerEntityMCA) (Object) this);
        if (drop > 0) {
            cir.setReturnValue(Math.max(0.5f, cir.getReturnValueF() - drop));
        }
    }

    // apparence MCA d'un joueur : son âge voyage dans les données (cheveux blancs, canne)
    @Inject(method = "readCustomDataFromNbt", at = @At("TAIL"))
    private void mcavie$readPlayerAge(net.minecraft.nbt.NbtCompound nbt, CallbackInfo ci) {
        if (nbt.contains(com.maitreyoshi.mcavie.life.PlayerAges.YEARS_KEY)) {
            mcavie$ageYears = nbt.getInt(com.maitreyoshi.mcavie.life.PlayerAges.YEARS_KEY);
        }
    }

    // position connue de chaque villageois à l'enregistrement (déchargement du chunk compris) :
    // MCA ne la note que pour ceux avec qui on a parlé ; le mode génération en a besoin pour la famille éloignée
    @Inject(method = "writeCustomDataToNbt", at = @At("TAIL"))
    private void mcavie$trackPosition(net.minecraft.nbt.NbtCompound nbt, CallbackInfo ci) {
        VillagerEntityMCA self = (VillagerEntityMCA) (Object) this;
        if (self.isAlive() && self.getWorld() instanceof ServerWorld world) {
            net.conczin.mca.server.world.data.VillagerTrackerManager tracker = net.conczin.mca.server.world.data.VillagerTrackerManager.get(world);
            tracker.set(self);
            tracker.markDirty();
        }
    }

    @Override
    public int mcavie$getAgeYears() {
        return mcavie$ageYears;
    }

    @Override
    public void mcavie$setAgeYears(int years) {
        mcavie$ageYears = years;
    }
}
