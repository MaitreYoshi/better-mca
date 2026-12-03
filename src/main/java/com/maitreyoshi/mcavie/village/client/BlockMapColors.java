package com.maitreyoshi.mcavie.village.client;

import com.maitreyoshi.mcavie.village.TerrainMap;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** Couleur de carte d'un bloc : moyenne de la texture de sa face du dessus, teinte de biome par défaut comprise. Résultat en RGB. */
final class BlockMapColors {
    private static final Map<BlockState, Integer> BY_STATE = new HashMap<>();
    private static final Map<Identifier, Integer> BY_TEXTURE = new HashMap<>();
    private static final float[] SHADE = {180 / 255f, 220 / 255f, 1f, 135 / 255f};

    private BlockMapColors() {
    }

    static void clear() {
        BY_STATE.clear();
        BY_TEXTURE.clear();
    }

    /** Pixels en ABGR pour NativeImage. */
    static int[] render(int size, BlockState[] palette, int[] pixels, byte[] flags) {
        if (BY_STATE.size() > 8192) {
            clear();
        }
        int[] out = new int[size * size];
        for (int i = 0; i < out.length; i++) {
            BlockState state = pixels[i] > 0 && pixels[i] < palette.length ? palette[pixels[i]] : null;
            if (state == null) {
                out[i] = 0xFF2A2A2A;
                continue;
            }
            int flag = flags[i];
            float f = SHADE[flag & TerrainMap.BRIGHTNESS];
            boolean built = (flag & TerrainMap.BUILT) != 0;
            if ((flag & TerrainMap.CUT) != 0) {
                f = built ? 0.95f : 0.38f;
            } else if (built && edge(size, pixels, flags, i)) {
                f *= 0.62f;
            }
            int rgb = color(state);
            int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * f));
            int g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * f));
            int b = Math.min(255, (int) ((rgb & 0xFF) * f));
            out[i] = 0xFF000000 | b << 16 | g << 8 | r;
        }
        return out;
    }

    private static boolean edge(int size, int[] pixels, byte[] flags, int i) {
        int x = i % size, z = i / size;
        return natural(size, pixels, flags, x + 1, z) || natural(size, pixels, flags, x - 1, z)
                || natural(size, pixels, flags, x, z + 1) || natural(size, pixels, flags, x, z - 1);
    }

    private static boolean natural(int size, int[] pixels, byte[] flags, int x, int z) {
        if (x < 0 || z < 0 || x >= size || z >= size) {
            return false;
        }
        int i = z * size + x;
        return pixels[i] > 0 && (flags[i] & TerrainMap.BUILT) == 0 && (flags[i] & TerrainMap.CUT) == 0;
    }

    static int color(BlockState state) {
        Integer cached = BY_STATE.get(state);
        if (cached != null) {
            return cached;
        }
        int rgb = compute(state);
        BY_STATE.put(state, rgb);
        return rgb;
    }

    private static int compute(BlockState state) {
        FluidState fluid = state.getFluidState();
        if (!fluid.isEmpty()) {
            return fluid.is(FluidTags.LAVA) ? 0xD96415 : 0x3F76E4;
        }
        Minecraft client = Minecraft.getInstance();
        int fallback = state.getBlock().defaultMapColor().col;
        try {
            BlockStateModelSet models = client.getModelManager().getBlockStateModelSet();
            List<BlockStateModelPart> parts = new ArrayList<>();
            models.get(state).collectParts(RandomSource.create(42L), parts);
            BakedQuad quad = first(parts, Direction.UP);
            if (quad == null) {
                quad = first(parts, null);
            }
            TextureAtlasSprite sprite = quad == null ? models.getParticleMaterial(state).sprite() : quad.materialInfo().sprite();
            int rgb = average(sprite.contents().name());
            if (rgb < 0) {
                return fallback;
            }
            if (quad != null && quad.materialInfo().isTinted()) {
                BlockTintSource tint = client.getBlockColors().getTintSource(state, quad.materialInfo().tintIndex());
                if (tint != null) {
                    rgb = multiply(rgb, tint.color(state));
                }
            }
            return rgb;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static BakedQuad first(List<BlockStateModelPart> parts, Direction side) {
        for (BlockStateModelPart part : parts) {
            List<BakedQuad> quads = part.getQuads(side);
            if (!quads.isEmpty()) {
                return quads.get(0);
            }
        }
        return null;
    }

    private static int multiply(int a, int b) {
        int r = ((a >> 16) & 0xFF) * ((b >> 16) & 0xFF) / 255;
        int g = ((a >> 8) & 0xFF) * ((b >> 8) & 0xFF) / 255;
        int bl = (a & 0xFF) * (b & 0xFF) / 255;
        return r << 16 | g << 8 | bl;
    }

    private static int average(Identifier sprite) {
        Integer cached = BY_TEXTURE.get(sprite);
        if (cached != null) {
            return cached;
        }
        int result = -1;
        Identifier file = Identifier.fromNamespaceAndPath(sprite.getNamespace(), "textures/" + sprite.getPath() + ".png");
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
        if (resource.isPresent()) {
            try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                int w = image.getWidth();
                int h = Math.min(image.getHeight(), w);
                long r = 0, g = 0, b = 0, n = 0;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int c = image.getPixel(x, y);
                        if ((c >>> 24) < 32) {
                            continue;
                        }
                        r += (c >> 16) & 0xFF;
                        g += (c >> 8) & 0xFF;
                        b += c & 0xFF;
                        n++;
                    }
                }
                if (n > 0) {
                    result = (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
                }
            } catch (Exception ignored) {
            }
        }
        BY_TEXTURE.put(sprite, result);
        return result;
    }
}
