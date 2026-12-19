package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.size.ExtraSizeHolder;
import com.maitreyoshi.mcavie.size.ExtraordinarySize;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.VillagerLike;
import net.conczin.mca.entity.ZombieVillagerEntityMCA;
import net.conczin.mca.entity.ai.Genetics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({VillagerEntityMCA.class, ZombieVillagerEntityMCA.class})
public abstract class VillagerSizeMixin implements ExtraSizeHolder {
    @Unique
    private static final String MCAVIE_KEY = "better_mca_extra_size";
    @Unique
    private static final String MCAVIE_NORMAL = "better_mca_size_normal";
    @Unique
    private static final String MCAVIE_EXTRA = "better_mca_size_extra";

    @Unique
    private boolean mcavie$extraSized;
    @Unique
    private float[] mcavie$normalGenes;
    @Unique
    private float[] mcavie$extraGenes;

    @Override
    public void mcavie$markBornExtraSized() {
        mcavie$extraSized = true;
        mcavie$normalGenes = null;
        mcavie$extraGenes = null;
    }

    @Override
    public boolean mcavie$syncExtraSize(boolean on, RandomSource random) {
        if (on == mcavie$extraSized) {
            return false;
        }
        Genetics genetics = ((VillagerLike<?>) this).getGenetics();
        float[] current = {genetics.getGene(Genetics.SIZE), genetics.getGene(Genetics.WIDTH)};
        float[] next;
        if (on) {
            mcavie$normalGenes = current;
            next = mcavie$extraGenes != null ? mcavie$extraGenes : new float[]{random.nextFloat(), random.nextFloat()};
        } else {
            mcavie$extraGenes = current;
            next = mcavie$normalGenes != null ? mcavie$normalGenes
                    : new float[]{0.5f + (current[0] - 0.5f) * 0.5f, 0.5f + (current[1] - 0.5f) * 0.5f};
        }
        genetics.setGene(Genetics.SIZE, next[0]);
        genetics.setGene(Genetics.WIDTH, next[1]);
        mcavie$extraSized = on;
        return true;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void mcavie$writeExtraSize(CompoundTag nbt, CallbackInfo ci) {
        if (mcavie$extraSized) {
            nbt.putBoolean(MCAVIE_KEY, true);
        }
        if (mcavie$normalGenes != null) {
            nbt.putIntArray(MCAVIE_NORMAL, new int[]{Float.floatToIntBits(mcavie$normalGenes[0]), Float.floatToIntBits(mcavie$normalGenes[1])});
        }
        if (mcavie$extraGenes != null) {
            nbt.putIntArray(MCAVIE_EXTRA, new int[]{Float.floatToIntBits(mcavie$extraGenes[0]), Float.floatToIntBits(mcavie$extraGenes[1])});
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void mcavie$readExtraSize(CompoundTag nbt, CallbackInfo ci) {
        mcavie$extraSized = nbt.getBoolean(MCAVIE_KEY);
        mcavie$normalGenes = mcavie$readGenes(nbt, MCAVIE_NORMAL);
        mcavie$extraGenes = mcavie$readGenes(nbt, MCAVIE_EXTRA);
    }

    @Unique
    private static float[] mcavie$readGenes(CompoundTag nbt, String key) {
        int[] bits = nbt.getIntArray(key);
        return bits.length == 2 ? new float[]{Float.intBitsToFloat(bits[0]), Float.intBitsToFloat(bits[1])} : null;
    }
}
