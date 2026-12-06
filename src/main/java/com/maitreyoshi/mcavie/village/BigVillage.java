package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import io.netty.buffer.Unpooled;
import net.conczin.mca.network.s2c.GetVillageResponse;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class BigVillage {
    public static final ResourceLocation PART = MCAVie.id("village_part");
    public static final int LIMIT = 900_000;
    private static final long NBT_LIMIT = 64L * 1024 * 1024;
    private static int nextId;

    private BigVillage() {
    }

    public static boolean send(GetVillageResponse message, ServerPlayer player) {
        FriendlyByteBuf raw = new FriendlyByteBuf(Unpooled.buffer());
        GetVillageResponse.STREAM_CODEC.encode(raw, message);
        if (raw.readableBytes() <= LIMIT) {
            return false;
        }
        FriendlyByteBuf body = new FriendlyByteBuf(Unpooled.buffer());
        body.writeNbt(message.data());
        GetVillageResponse.STREAM_CODEC.encode(body, new GetVillageResponse(new CompoundTag(), message.rank(), message.reputation(),
                message.isVillage(), message.ids(), message.tasks(), message.buildingTypes()));
        byte[] bytes = new byte[body.readableBytes()];
        body.readBytes(bytes);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(bytes);
        } catch (IOException e) {
            return false;
        }
        byte[] packed = out.toByteArray();
        int count = (packed.length + LIMIT - 1) / LIMIT;
        int id = ++nextId;
        for (int i = 0; i < count; i++) {
            FriendlyByteBuf buf = PacketByteBufs.create();
            buf.writeInt(id);
            buf.writeInt(i);
            buf.writeInt(count);
            buf.writeByteArray(Arrays.copyOfRange(packed, i * LIMIT, Math.min(packed.length, (i + 1) * LIMIT)));
            ServerPlayNetworking.send(player, PART, buf);
        }
        return true;
    }

    public static GetVillageResponse read(byte[] packed) throws IOException {
        byte[] bytes;
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            bytes = in.readAllBytes();
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
        Tag tag = buf.readNbt(NbtAccounter.create(NBT_LIMIT));
        if (!(tag instanceof CompoundTag data)) {
            throw new IOException("Unexpected village packet");
        }
        GetVillageResponse rest = GetVillageResponse.STREAM_CODEC.decode(buf);
        return new GetVillageResponse(data, rest.rank(), rest.reputation(), rest.isVillage(), rest.ids(), rest.tasks(), rest.buildingTypes());
    }
}
