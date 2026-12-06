package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import io.netty.buffer.Unpooled;
import net.conczin.mca.cobalt.network.Message;
import net.conczin.mca.network.PacketFilter;
import net.conczin.mca.network.s2c.GetVillageResponse;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class BigVillage {
    public static final Identifier PART = MCAVie.id("village_part");
    public static final int LIMIT = 900_000;
    private static int nextId;

    private BigVillage() {
    }

    public static boolean send(Message message, ServerPlayerEntity player) {
        PacketByteBuf raw = new PacketByteBuf(Unpooled.buffer());
        message.encode(raw);
        if (raw.readableBytes() <= LIMIT) {
            return false;
        }
        byte[] bytes = new byte[raw.readableBytes()];
        raw.readBytes(bytes);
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
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeInt(id);
            buf.writeInt(i);
            buf.writeInt(count);
            buf.writeByteArray(Arrays.copyOfRange(packed, i * LIMIT, Math.min(packed.length, (i + 1) * LIMIT)));
            ServerPlayNetworking.send(player, PART, buf);
        }
        return true;
    }

    public static Message read(byte[] packed) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = PacketFilter.openStream(new GZIPInputStream(new ByteArrayInputStream(packed)), GetVillageResponse.class)) {
            Object message = in.readObject();
            if (!(message instanceof GetVillageResponse response)) {
                throw new IOException("Unexpected village packet");
            }
            return response;
        }
    }
}
