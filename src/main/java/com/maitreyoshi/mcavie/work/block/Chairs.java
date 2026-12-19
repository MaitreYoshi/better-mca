package com.maitreyoshi.mcavie.work.block;

import com.maitreyoshi.mcavie.MCAVie;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

public final class Chairs {
    public static final TagKey<Block> TAG = TagKey.of(RegistryKeys.BLOCK, MCAVie.id("chairs"));
    private static final Set<String> WORDS = Set.of("chair", "chairs", "armchair", "stool", "barstool", "bench", "sofa", "couch", "pew", "seat");
    private static final double DEFAULT_HEIGHT = 0.5;
    private static final double MAX_HEIGHT = 0.8;

    private Chairs() {
    }

    public static boolean isChair(BlockView world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return false;
        }
        if (state.getBlock() instanceof StairsBlock) {
            return isStairSeat(world, pos, state);
        }
        if (state.isIn(TAG)) {
            return true;
        }
        return isChairName(Registries.BLOCK.getId(state.getBlock()).getPath())
                && !(state.contains(Properties.DOUBLE_BLOCK_HALF) && state.get(Properties.DOUBLE_BLOCK_HALF) == net.minecraft.block.enums.DoubleBlockHalf.UPPER)
                && top(state.getCollisionShape(world, pos), 0.5, 0.5) <= MAX_HEIGHT;
    }

    public static boolean isChairName(String path) {
        for (String word : path.split("[_/.]")) {
            if (WORDS.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isStairSeat(BlockView world, BlockPos pos, BlockState state) {
        Direction back = state.get(StairsBlock.FACING);
        return state.get(StairsBlock.HALF) == BlockHalf.BOTTOM
                && world.getBlockState(pos.up()).getCollisionShape(world, pos.up()).isEmpty()
                && !(world.getBlockState(pos.offset(back).up()).getBlock() instanceof StairsBlock)
                && !(world.getBlockState(pos.offset(back.getOpposite()).down()).getBlock() instanceof StairsBlock);
    }

    static double height(BlockView world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof StairsBlock) {
            return 0.5;
        }
        double top = top(state.getCollisionShape(world, pos), 0.5, 0.5);
        return top >= 0.2 && top <= MAX_HEIGHT ? top : DEFAULT_HEIGHT;
    }

    @Nullable
    static Direction front(BlockView world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof StairsBlock) {
            return state.get(StairsBlock.FACING).getOpposite();
        }
        VoxelShape shape = state.getCollisionShape(world, pos);
        Direction back = null;
        for (Direction side : Direction.Type.HORIZONTAL) {
            double edge = 0;
            for (double depth = 0.32; depth < 0.5; depth += 0.06) {
                edge = Math.max(edge, top(shape, 0.5 + side.getOffsetX() * depth, 0.5 + side.getOffsetZ() * depth));
            }
            if (edge > MAX_HEIGHT) {
                if (back != null) {
                    back = null;
                    break;
                }
                back = side;
            }
        }
        if (back != null) {
            return back.getOpposite();
        }
        return state.contains(Properties.HORIZONTAL_FACING) ? state.get(Properties.HORIZONTAL_FACING) : null;
    }

    private static double top(VoxelShape shape, double x, double z) {
        double top = 0;
        for (net.minecraft.util.math.Box box : shape.getBoundingBoxes()) {
            if (x >= box.minX && x <= box.maxX && z >= box.minZ && z <= box.maxZ) {
                top = Math.max(top, box.maxY);
            }
        }
        return top;
    }
}
