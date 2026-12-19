package com.maitreyoshi.mcavie;

import com.maitreyoshi.mcavie.life.LifeRegistry;
import com.maitreyoshi.mcavie.life.Wellbeing;
import com.maitreyoshi.mcavie.compat.EntityTrackingEvents;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import com.maitreyoshi.mcavie.compat.PlayerLookup;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.item.BabyItem;
import net.conczin.mca.entity.ai.relationship.Gender;
import net.conczin.mca.server.world.data.PlayerSaveData;
import net.minecraft.entity.Entity;
import com.maitreyoshi.mcavie.compat.ServerPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.UUID;

public final class SurnameNetwork {
    public static final Identifier SET_SURNAME = MCAVie.id("set_surname");
    public static final Identifier RANDOM_SURNAME = MCAVie.id("random_surname");
    public static final Identifier OWN_SURNAME = MCAVie.id("own_surname");
    public static final Identifier RANDOM_SURNAME_RESULT = MCAVie.id("random_surname_result");
    public static final Identifier BABY_SURNAME = MCAVie.id("baby_surname");
    public static final Identifier BIRTH_DAY_REQUEST = MCAVie.id("birth_day_request");
    public static final Identifier BIRTH_DAY_RESULT = MCAVie.id("birth_day_result");
    public static final Identifier HAPPINESS = MCAVie.id("happiness");

    private SurnameNetwork() {
    }

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(SET_SURNAME, (server, player, handler, buf, responseSender) -> {
            String surname = SurnameText.sanitize(buf.readString(64));
            server.execute(() -> {
                if (!surname.isEmpty()) {
                    Surnames.setPlayerSurname(player, surname, false);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(RANDOM_SURNAME, (server, player, handler, buf, responseSender) -> {
            UUID target = buf.readableBytes() >= 16 ? buf.readUuid() : null;
            server.execute(() -> {
                PacketByteBuf out = PacketByteBufs.create();
                if (target != null && player.getServerWorld().getEntity(target) instanceof VillagerEntityMCA villager) {
                    out.writeString(SurnameText.display(SurnameLists.pickAny(), villager.getGenetics().getGender()));
                } else {
                    PlayerSaveData data = PlayerSaveData.get(player);
                    Gender gender = data.getEntityData() != null ? data.getGender() : Gender.MALE;
                    out.writeString(SurnameText.display(SurnameLists.pickAny(), gender));
                }
                ServerPlayNetworking.send(player, RANDOM_SURNAME_RESULT, out);
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(BABY_SURNAME, (server, player, handler, buf, responseSender) -> {
            int slot = buf.readVarInt();
            server.execute(() -> {
                ItemStack stack = slot >= 0 && slot < player.getInventory().size() ? player.getInventory().getStack(slot) : ItemStack.EMPTY;
                if (!(stack.getItem() instanceof BabyItem baby)) {
                    return;
                }
                NbtCompound nbt = BabyItem.getBabyNbt(stack);
                String surname = Surnames.babySurname(player.getServerWorld(), player,
                        nbt.containsUuid("father") ? nbt.getUuid("father") : null,
                        nbt.containsUuid("mother") ? nbt.getUuid("mother") : null);
                if (surname != null) {
                    PacketByteBuf out = PacketByteBufs.create();
                    out.writeString(SurnameText.display(surname, baby.getGender()));
                    ServerPlayNetworking.send(player, RANDOM_SURNAME_RESULT, out);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(BIRTH_DAY_REQUEST, (server, player, handler, buf, responseSender) -> {
            UUID villager = buf.readUuid();
            server.execute(() -> {
                Long birth = LifeRegistry.get(server).exactBirth(villager);
                if (birth != null) {
                    PacketByteBuf out = PacketByteBufs.create();
                    out.writeUuid(villager);
                    out.writeLong(birth);
                    out.writeLong(LifeRegistry.get(server).ageBoost(villager));
                    ServerPlayNetworking.send(player, BIRTH_DAY_RESULT, out);
                }
            });
        });

        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (entity instanceof VillagerEntityMCA villager) {
                Wellbeing.sendTo(villager, player);
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            String surname = SurnameRegistry.get(server).get(handler.player.getUuid());
            sendOwnSurname(handler.player, surname == null ? "" : surname);
            if (surname != null) {
                Surnames.uppercasePlayer(handler.player);
            }
            if (surname == null && net.conczin.mca.server.world.data.PlayerSaveData.get(handler.player).isEntityDataSet()) {
                handler.player.sendMessage(net.minecraft.text.Text.translatable("command.better_mca.none"), false);
            }
        });
    }

    public static void sendHappiness(Entity villager, int happiness, boolean sick) {
        for (ServerPlayerEntity player : PlayerLookup.tracking(villager)) {
            sendHappinessTo(player, villager, happiness, sick);
        }
    }

    public static void sendHappinessTo(ServerPlayerEntity player, Entity villager, int happiness, boolean sick) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(villager.getId());
        buf.writeByte(happiness);
        buf.writeBoolean(sick);
        ServerPlayNetworking.send(player, HAPPINESS, buf);
    }

    public static void sendOwnSurname(ServerPlayerEntity player, String surname) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(surname);
        ServerPlayNetworking.send(player, OWN_SURNAME, buf);
    }
}
