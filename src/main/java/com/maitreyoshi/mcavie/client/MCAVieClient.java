package com.maitreyoshi.mcavie.client;

import com.maitreyoshi.mcavie.SurnameNetwork;
import com.maitreyoshi.mcavie.phone.client.PhoneClient;
import com.maitreyoshi.mcavie.tree.client.TreeClient;
import com.maitreyoshi.mcavie.village.VillageConfig;
import com.maitreyoshi.mcavie.village.VillageNetwork;
import com.maitreyoshi.mcavie.social.client.RelationsClient;
import com.maitreyoshi.mcavie.work.client.WorkClient;
import com.maitreyoshi.mcavie.compat.client.ClientPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import dev.architectury.platform.Platform;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

public final class MCAVieClient {
    private static String ownSurname = "";

    public static java.util.function.Consumer<Runnable> AFTER_REGISTRIES = Runnable::run;

    private MCAVieClient() {
    }

    public static void init() {
        com.maitreyoshi.mcavie.size.client.ExtraordinarySizeClient.register();
        TreeClient.register();
        WorkClient.register();
        RelationsClient.register();
        PhoneClient.register();
        com.maitreyoshi.mcavie.life.client.TombstoneClient.register();
        com.maitreyoshi.mcavie.life.client.TombReservationScreen.register();
        com.maitreyoshi.mcavie.life.client.VaultClient.register();
        com.maitreyoshi.mcavie.life.client.MemorialClient.register();
        com.maitreyoshi.mcavie.life.client.GhostAltarClient.register();
        com.maitreyoshi.mcavie.life.client.RebirthClient.register();
        com.maitreyoshi.mcavie.aging.client.AgingClient.register();
        com.maitreyoshi.mcavie.village.client.PlanMapClient.register();
        com.maitreyoshi.mcavie.village.client.VillageNewsClient.register();
        com.maitreyoshi.mcavie.village.client.BigVillageClient.register();
        ClientPlayNetworking.registerGlobalReceiver(VillageNetwork.CONFIG, (client, handler, buf, responseSender) -> {
            String json = buf.readUtf(1 << 20);
            client.execute(() -> VillageConfig.applyRemote(json));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> VillageConfig.load());

        if (Platform.isDevelopmentEnvironment()) {
            for (String screen : new String[]{"net.conczin.mca.client.gui.InteractScreen", "net.conczin.mca.client.gui.DestinyScreen", "net.conczin.mca.client.gui.BlueprintScreen",
                    "net.conczin.mca.network.ClientHandlerImpl", "com.maitreyoshi.mcavie.village.client.PlanScreen"}) {
                try {
                    Class.forName(screen);
                } catch (ClassNotFoundException e) {
                    throw new IllegalStateException(e);
                }
            }
        }

        ClientPlayNetworking.registerGlobalReceiver(SurnameNetwork.OWN_SURNAME, (client, handler, buf, responseSender) -> {
            String surname = buf.readUtf();
            client.execute(() -> ownSurname = surname);
        });

        ClientPlayNetworking.registerGlobalReceiver(SurnameNetwork.HAPPINESS, (client, handler, buf, responseSender) -> {
            int entityId = buf.readVarInt();
            int happiness = buf.readByte();
            boolean sick = buf.readBoolean();
            client.execute(() -> HappinessDisplay.set(entityId, happiness, sick));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> HappinessDisplay.clear());
        ClientPlayNetworking.registerGlobalReceiver(com.maitreyoshi.mcavie.calendar.WorldCalendar.SEGMENTS_PACKET, (client, handler, buf, responseSender) -> {
            java.util.List<com.maitreyoshi.mcavie.calendar.WorldCalendar.Segment> segments = com.maitreyoshi.mcavie.calendar.WorldCalendar.readSegments(buf);
            int startYear = com.maitreyoshi.mcavie.calendar.WorldCalendar.readStartYear(buf);
            client.execute(() -> {
                com.maitreyoshi.mcavie.calendar.WorldCalendar.setClientSegments(segments);
                com.maitreyoshi.mcavie.calendar.WorldCalendar.setClientStartYear(startYear);
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> com.maitreyoshi.mcavie.calendar.WorldCalendar.resetClientSegments());
        com.maitreyoshi.mcavie.compat.client.ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> HappinessDisplay.remove(entity.getId()));

        ClientPlayNetworking.registerGlobalReceiver(SurnameNetwork.BIRTH_DAY_RESULT, (client, handler, buf, responseSender) -> {
            UUID villager = buf.readUUID();
            long birthDay = buf.readLong();
            long ageBoost = buf.readLong();
            client.execute(() -> {
                if (client.gui.screen() instanceof BirthDayHolder holder && holder.mcavie$getVillagerUuid().equals(villager)) {
                    holder.mcavie$setBirthDay(birthDay, ageBoost);
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(SurnameNetwork.RANDOM_SURNAME_RESULT, (client, handler, buf, responseSender) -> {
            String surname = buf.readUtf();
            client.execute(() -> {
                if (client.gui.screen() instanceof SurnameFieldHolder holder) {
                    holder.mcavie$setSurname(surname);
                }
            });
        });
    }

    public static void requestBirthDay(UUID villager) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUUID(villager);
        ClientPlayNetworking.send(SurnameNetwork.BIRTH_DAY_REQUEST, buf);
    }

    public static String getOwnSurname() {
        return ownSurname;
    }

    public static void sendSurname(String surname) {
        ownSurname = surname;
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUtf(surname);
        ClientPlayNetworking.send(SurnameNetwork.SET_SURNAME, buf);
    }

    public static void sendAge(int years) {
        com.maitreyoshi.mcavie.life.client.RebirthClient.ageChosen();
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(years);
        ClientPlayNetworking.send(com.maitreyoshi.mcavie.life.PlayerAges.SET_AGE, buf);
    }

    public static void requestRandomSurname() {
        ClientPlayNetworking.send(SurnameNetwork.RANDOM_SURNAME, PacketByteBufs.empty());
    }

    public static void requestRandomSurname(java.util.UUID villager) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUUID(villager);
        ClientPlayNetworking.send(SurnameNetwork.RANDOM_SURNAME, buf);
    }

    public static void requestBabySurname(int slot) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(slot);
        ClientPlayNetworking.send(SurnameNetwork.BABY_SURNAME, buf);
    }
}
