package com.maitreyoshi.mcavie.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class McaJarCheckPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
        ClassLoader cl = McaJarCheckPlugin.class.getClassLoader();
        if (cl.getResource("net/fabricmc/loader/api/FabricLoader.class") == null) {
            return;
        }
        if (cl.getResource("net/conczin/mca/entity/VillagerEntityMCA.class") != null) {
            return;
        }
        throw new IllegalStateException(
                "Better MCA: Minecraft Comes Alive (MCA Reborn) 7.7.3 or newer for Minecraft 1.20.1 was not found or is not compatible."
                        + " Please install MCA Reborn 7.7.3+ (1.20.1 universal) from CurseForge.");
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) { return true; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) { }
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) { }
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) { }
}
