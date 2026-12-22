package com.maitreyoshi.mcavie.life;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import net.conczin.mca.block.TombstoneBlock;
import net.conczin.mca.TagsMCA;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

public final class TombEpitaphs {
    public static final Identifier EDIT = MCAVie.id("tomb_epitaph_edit");
    public static final int MAX_LENGTH = 200;
    public static final int MAX_LINES = 8;
    private static final double MAX_REACH = 64;

    private TombEpitaphs() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(EDIT, (server, player, handler, buf, responseSender) -> {
            BlockPos pos = buf.readBlockPos();
            String text = buf.readString(MAX_LENGTH * 4);
            server.execute(() -> edit(player, pos, text));
        });
    }

    public static boolean editable(BlockState state, BlockEntity entity) {
        return state.isIn(TagsMCA.Blocks.TOMBSTONES) && !(state.getBlock() instanceof VaultBlock)
                && TombstoneBlock.Data.of(entity).map(TombstoneBlock.Data::hasEntity).orElse(false);
    }

    public static String clean(String text) {
        List<String> lines = new ArrayList<>();
        for (String line : text.replace("\r", "").split("\n", -1)) {
            StringBuilder out = new StringBuilder();
            line.codePoints().filter(c -> !Character.isISOControl(c) && c != '§').forEach(out::appendCodePoint);
            lines.add(out.toString().strip());
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
        }
        String joined = String.join("\n", lines.subList(0, Math.min(lines.size(), MAX_LINES)));
        return joined.length() > MAX_LENGTH ? joined.substring(0, MAX_LENGTH).strip() : joined;
    }

    private static void edit(ServerPlayerEntity player, BlockPos pos, String text) {
        ServerWorld world = player.getServerWorld();
        if (player.isSpectator() || !world.isChunkLoaded(pos) || player.squaredDistanceTo(pos.toCenterPos()) > MAX_REACH) {
            return;
        }
        BlockState state = world.getBlockState(pos);
        BlockEntity entity = world.getBlockEntity(pos);
        if (!editable(state, entity) || !(entity instanceof TombstoneDetails.Holder holder)) {
            return;
        }
        holder.mcavie$setEpitaph(clean(text));
        entity.markDirty();
        world.updateListeners(pos, state, state, Block.NOTIFY_LISTENERS);
    }
}
