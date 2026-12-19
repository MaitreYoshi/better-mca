package com.maitreyoshi.mcavie.work.block;

import com.maitreyoshi.mcavie.MCAVie;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class Chairs {
    public static final TagKey<Block> TAG = TagKey.create(Registries.BLOCK, MCAVie.id("chairs"));
    private static final Set<String> WORDS = Set.of("chair", "chairs", "armchair", "stool", "barstool", "bench", "sofa", "couch", "pew", "seat");
    private static final double DEFAULT_HEIGHT = 0.5;
    private static final double MAX_HEIGHT = 0.8;

    private Chairs() {
    }

    public static boolean isChair(BlockGetter world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return false;
        }
        if (state.getBlock() instanceof StairBlock) {
            return isStairSeat(world, pos, state);
        }
        if (state.is(TAG)) {
            return true;
        }
        return isChairName(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath())
                && !(state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER)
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

    private static boolean isStairSeat(BlockGetter world, BlockPos pos, BlockState state) {
        Direction back = state.getValue(StairBlock.FACING);
        return state.getValue(StairBlock.HALF) == Half.BOTTOM
                && world.getBlockState(pos.above()).getCollisionShape(world, pos.above()).isEmpty()
                && !(world.getBlockState(pos.relative(back).above()).getBlock() instanceof StairBlock)
                && !(world.getBlockState(pos.relative(back.getOpposite()).below()).getBlock() instanceof StairBlock);
    }

    static double height(BlockGetter world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof StairBlock) {
            return 0.5;
        }
        double top = top(state.getCollisionShape(world, pos), 0.5, 0.5);
        return top >= 0.2 && top <= MAX_HEIGHT ? top : DEFAULT_HEIGHT;
    }

    @Nullable
    static Direction front(BlockGetter world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof StairBlock) {
            return state.getValue(StairBlock.FACING).getOpposite();
        }
        VoxelShape shape = state.getCollisionShape(world, pos);
        Direction back = null;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            double edge = 0;
            for (double depth = 0.32; depth < 0.5; depth += 0.06) {
                edge = Math.max(edge, top(shape, 0.5 + side.getStepX() * depth, 0.5 + side.getStepZ() * depth));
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
        return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : null;
    }

    private static double top(VoxelShape shape, double x, double z) {
        double top = 0;
        for (net.minecraft.world.phys.AABB box : shape.toAabbs()) {
            if (x >= box.minX && x <= box.maxX && z >= box.minZ && z <= box.maxZ) {
                top = Math.max(top, box.maxY);
            }
        }
        return top;
    }
}
