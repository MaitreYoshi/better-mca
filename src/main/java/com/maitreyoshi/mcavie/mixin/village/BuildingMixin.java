package com.maitreyoshi.mcavie.mixin.village;

import com.maitreyoshi.mcavie.village.BuildingQuality;
import com.maitreyoshi.mcavie.village.BuildingShape;
import net.conczin.mca.resources.BuildingTypes;
import net.conczin.mca.resources.data.BuildingType;
import net.conczin.mca.server.world.data.Building;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.BedPart;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Mixin(value = Building.class, remap = false)
public abstract class BuildingMixin implements BuildingQuality.Holder, BuildingShape.Holder {
    @Unique
    private static final String MCAVIE$KEY = "mca_vie_quality";
    @Unique
    private static final String MCAVIE$SHAPE = "mca_vie_shape";

    @Shadow
    @Final
    private Map<Identifier, List<BlockPos>> blocks;
    @Shadow
    private int size;
    @Shadow
    private int pos0X, pos0Y, pos0Z;
    @Shadow
    private int pos1X, pos1Y, pos1Z;
    @Shadow
    private int posX, posY, posZ;

    @Unique
    private static final String MCAVIE$LAYER = "mca_vie_layer";

    @Unique
    private int[] mcavie$shape;

    @Unique
    private int mcavie$layer = com.maitreyoshi.mcavie.village.TerrainMap.SURFACE;

    @Override
    public int mcavie$getLayer() {
        return mcavie$layer;
    }

    @Override
    public void mcavie$setLayer(int layer) {
        mcavie$layer = layer;
    }

    @Override
    public int[] mcavie$getShape() {
        return mcavie$shape;
    }

    @Override
    public void mcavie$setShape(int[] shape) {
        mcavie$shape = shape == null || shape.length < 4 ? null : shape;
    }

    @Override
    public Building.validationResult mcavie$scanShape(World world) {
        Building self = (Building) (Object) this;
        int[] shape = mcavie$shape;
        List<long[]> cells = BuildingShape.cells(shape);
        if (cells.isEmpty()) {
            return Building.validationResult.TOO_SMALL;
        }
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (long[] c : cells) {
            minX = Math.min(minX, (int) c[0]);
            maxX = Math.max(maxX, (int) c[0]);
            minZ = Math.min(minZ, (int) c[1]);
            maxZ = Math.max(maxZ, (int) c[1]);
        }
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                if (!world.isChunkLoaded(cx, cz)) {
                    return Building.validationResult.SUCCESS;
                }
            }
        }
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int top = Integer.MIN_VALUE;
        int floor = Integer.MAX_VALUE;
        BlockPos source = null;
        List<BlockPos> seeds = new java.util.ArrayList<>();
        List<BlockPos> borderSeeds = new java.util.ArrayList<>();
        for (long[] c : cells) {
            int x = (int) c[0], z = (int) c[1];
            int columnTop = world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
            if (mcavie$layer != com.maitreyoshi.mcavie.village.TerrainMap.SURFACE && mcavie$layer < columnTop) {
                int y = mcavie$layer;
                for (int i = 0; i < 3 && y < columnTop && !BuildingQuality.isPassable(world.getBlockState(pos.set(x, y, z))); i++) {
                    y++;
                }
                for (int i = 0; i < 24 && y < columnTop && BuildingQuality.isPassable(world.getBlockState(pos.set(x, y, z))); i++) {
                    y++;
                }
                columnTop = y;
            }
            top = Math.max(top, columnTop);
            boolean roof = false;
            int solid = 0;
            int lowest = Integer.MAX_VALUE;
            for (int y = columnTop; y > columnTop - 48 && y > world.getBottomY(); y--) {
                boolean passable = BuildingQuality.isPassable(world.getBlockState(pos.set(x, y, z)));
                if (!passable) {
                    if (lowest != Integer.MAX_VALUE || ++solid > 4) {
                        break;
                    }
                    roof = true;
                } else if (roof) {
                    lowest = y;
                    solid = 0;
                }
            }
            if (lowest != Integer.MAX_VALUE) {
                floor = Math.min(floor, lowest);
                BlockPos seed = new BlockPos(x, lowest, z);
                if (source == null) {
                    source = seed;
                }
                boolean border = !BuildingShape.contains(shape, x + 1, z) || !BuildingShape.contains(shape, x - 1, z)
                        || !BuildingShape.contains(shape, x, z + 1) || !BuildingShape.contains(shape, x, z - 1);
                (border ? borderSeeds : seeds).add(seed);
            }
        }
        if (source == null) {
            return Building.validationResult.TOO_SMALL;
        }
        int bottom = floor - 1;
        blocks.clear();
        int interior = 0;
        for (long[] c : cells) {
            int x = (int) c[0], z = (int) c[1];
            boolean covered = false;
            for (int y = top; y >= bottom; y--) {
                BlockState state = world.getBlockState(pos.set(x, y, z));
                if (BuildingQuality.isPassable(state)) {
                    if (covered) {
                        interior++;
                    }
                    continue;
                }
                covered = true;
                Identifier id = Registries.BLOCK.getId(state.getBlock());
                if (mcavie$isBuildingBlock(id) && (!(state.getBlock() instanceof BedBlock) || state.get(BedBlock.PART) == BedPart.HEAD)) {
                    self.addBlock(state.getBlock(), pos.toImmutable());
                }
            }
        }
        pos0X = minX;
        pos0Y = bottom;
        pos0Z = minZ;
        pos1X = maxX;
        pos1Y = top;
        pos1Z = maxZ;
        posX = source.getX();
        posY = source.getY();
        posZ = source.getZ();
        size = interior;
        self.setLastScan(world.getTime());
        if (!world.isClient) {
            // Départs : cases couvertes hors du pourtour (un avant-toit dessiné dans la forme reste « dehors »),
            // la plus proche du centre d'abord ; le pourtour seulement s'il n'y a rien d'autre.
            List<BlockPos> start = seeds.isEmpty() ? borderSeeds : seeds;
            double cx = (minX + maxX) / 2.0, cz = (minZ + maxZ) / 2.0;
            start.sort(java.util.Comparator.comparingDouble(b -> (b.getX() - cx) * (b.getX() - cx) + (b.getZ() - cz) * (b.getZ() - cz)));
            mcavie$measure = BuildingQuality.measure(world, start, self.isStrictScan());
        }
        return self.isTypeForced() || self.determineType() ? Building.validationResult.SUCCESS : Building.validationResult.INVALID_TYPE;
    }

    @Unique
    private static boolean mcavie$isBuildingBlock(Identifier id) {
        for (BuildingType bt : BuildingTypes.getInstance()) {
            if (bt.matchesBlock(id)) {
                return true;
            }
        }
        return false;
    }

    @Inject(method = "validateBuilding", at = @At("HEAD"), cancellable = true)
    private void mcavie$shapeScan(World world, Set<?> blocked, CallbackInfoReturnable<Building.validationResult> cir) {
        if (mcavie$shape != null && world != null && !((Building) (Object) this).getBuildingType().grouped()) {
            cir.setReturnValue(mcavie$scanShape(world));
        }
    }

    @Inject(method = "containsPos", at = @At("HEAD"), cancellable = true)
    private void mcavie$shapeContains(Vec3i pos, CallbackInfoReturnable<Boolean> cir) {
        if (mcavie$shape != null && !((Building) (Object) this).getBuildingType().grouped()) {
            cir.setReturnValue(pos.getY() >= pos0Y && pos.getY() <= pos1Y && BuildingShape.contains(mcavie$shape, pos.getX(), pos.getZ()));
        }
    }

    @Unique
    private BuildingQuality.Measure mcavie$measure;

    @Override
    public BuildingQuality.Measure mcavie$getMeasure() {
        return mcavie$measure;
    }

    @Override
    public void mcavie$setMeasure(BuildingQuality.Measure measure) {
        mcavie$measure = measure;
    }

    @Inject(method = "<init>(Lnet/minecraft/nbt/NbtCompound;)V", at = @At("TAIL"), remap = true)
    private void mcavie$load(NbtCompound nbt, CallbackInfo ci) {
        if (nbt.contains(MCAVIE$KEY)) {
            mcavie$measure = BuildingQuality.Measure.fromNbt(nbt.getCompound(MCAVIE$KEY));
        }
        if (nbt.contains(MCAVIE$SHAPE)) {
            mcavie$setShape(nbt.getIntArray(MCAVIE$SHAPE));
        }
        if (nbt.contains(MCAVIE$LAYER)) {
            mcavie$layer = nbt.getInt(MCAVIE$LAYER);
        }
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void mcavie$save(CallbackInfoReturnable<NbtCompound> cir) {
        if (mcavie$measure != null) {
            cir.getReturnValue().put(MCAVIE$KEY, mcavie$measure.toNbt());
        }
        if (mcavie$shape != null) {
            cir.getReturnValue().putIntArray(MCAVIE$SHAPE, mcavie$shape);
        }
        if (mcavie$shape != null && mcavie$layer != com.maitreyoshi.mcavie.village.TerrainMap.SURFACE) {
            cir.getReturnValue().putInt(MCAVIE$LAYER, mcavie$layer);
        }
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "validateBuilding", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/conczin/mca/server/world/data/Building;isPassable(Lnet/minecraft/block/BlockState;)Z"))
    private boolean mcavie$passable(BlockState state, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        return original.call(state) || BuildingQuality.isPassable(state);
    }

    @Inject(method = "validateBuilding", at = @At("RETURN"))
    private void mcavie$measure(World world, Set<?> blocked, CallbackInfoReturnable<Building.validationResult> cir) {
        Building self = (Building) (Object) this;
        if (cir.getReturnValue() != Building.validationResult.SUCCESS || world == null || world.isClient) {
            return;
        }
        if (self.getBuildingType().grouped()) {
            mcavie$measure = null;
            return;
        }
        mcavie$measure = BuildingQuality.measure(world, self.getSourceBlock(), self.isStrictScan());
    }
}
