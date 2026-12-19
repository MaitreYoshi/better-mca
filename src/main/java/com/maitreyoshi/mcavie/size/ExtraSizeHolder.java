package com.maitreyoshi.mcavie.size;

import net.minecraft.util.RandomSource;

public interface ExtraSizeHolder {
    void mcavie$markBornExtraSized();

    boolean mcavie$syncExtraSize(boolean on, RandomSource random);
}
