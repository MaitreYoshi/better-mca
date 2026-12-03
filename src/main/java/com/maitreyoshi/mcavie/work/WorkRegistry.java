package com.maitreyoshi.mcavie.work;

import com.maitreyoshi.mcavie.compat.Saved;
import com.maitreyoshi.mcavie.compat.Nbt;
import com.maitreyoshi.mcavie.MCAVie;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class WorkRegistry extends SavedData {
    private static final String DATA_ID = "mca_surnames_work";
    public static final int DEFAULT_RADIUS = 24;
    public static final String RETIRED_PREFIX = "mca_vie.retired:";

    private final Map<UUID, Record> records = new HashMap<>();

    public static WorkRegistry get(MinecraftServer server) {
        return Saved.get(server.overworld(), WorkRegistry::fromNbt, WorkRegistry::new, WorkRegistry::save, DATA_ID);
    }

    private static WorkRegistry fromNbt(CompoundTag nbt) {
        WorkRegistry registry = new WorkRegistry();
        CompoundTag entries = com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "villagers");
        for (String key : entries.getAllKeys()) {
            try {
                registry.records.put(UUID.fromString(key), Record.fromNbt(entries.getCompound(key)));
            } catch (IllegalArgumentException e) {
                MCAVie.LOGGER.warn("UUID invalide dans le registre des métiers : {}", key);
            }
        }
        return registry;
    }

    @Override
    public CompoundTag save(CompoundTag nbt, net.minecraft.core.HolderLookup.Provider registries) {
        return save(nbt);
    }

    public CompoundTag save(CompoundTag nbt) {
        CompoundTag entries = new CompoundTag();
        records.forEach((uuid, record) -> entries.put(uuid.toString(), record.toNbt()));
        nbt.put("villagers", entries);
        return nbt;
    }

    @Nullable
    public Record get(UUID uuid) {
        return records.get(uuid);
    }

    public String retiredKey(UUID uuid, boolean deceased) {
        Record record = records.get(uuid);
        String former = record == null ? null : record.formerJob;
        if (former == null) {
            return deceased ? "" : "job.mca_vie." + Job.RETIRED.id();
        }
        return deceased ? former : RETIRED_PREFIX + former;
    }

    public boolean isClaimed(ResourceLocation dimension, BlockPos pos, UUID except) {
        for (Map.Entry<UUID, Record> entry : records.entrySet()) {
            Record record = entry.getValue();
            if (!entry.getKey().equals(except) && pos.equals(record.depot)
                    && (record.depotDimension == null || record.depotDimension.equals(dimension))) {
                return true;
            }
        }
        return false;
    }

    public java.util.Set<Map.Entry<UUID, Record>> entries() {
        return records.entrySet();
    }

    public java.util.Collection<Record> all() {
        return java.util.Collections.unmodifiableCollection(records.values());
    }

    public Job getJob(UUID uuid) {
        Record record = records.get(uuid);
        return record == null ? Job.NONE : record.job;
    }

    public Record getOrCreate(UUID uuid) {
        return records.computeIfAbsent(uuid, u -> new Record());
    }

    public static final class Record {
        public Job job = Job.NONE;
        @Nullable
        public BlockPos center;
        public int radius = DEFAULT_RADIUS;
        @Nullable
        public BlockPos depot;
        public int level = 1;
        public int experience;
        public boolean apprenticeChosen;
        @Nullable
        public String formerJob;
        @Nullable
        public UUID employer;
        @Nullable
        public ResourceLocation depotDimension;
        // appli Employés : dernier état connu (PNJ hors chunk chargé) et ordre en attente
        @Nullable
        public String lastName;
        @Nullable
        public BlockPos lastPos;
        @Nullable
        public ResourceLocation lastDimension;
        public float lastHealth;
        public float lastMaxHealth = 20;
        public int lastStatus = -1;
        public long lastSeen;
        // apparence MCA compacte (PhoneEmployees.look) pour afficher le PNJ dans l'appli même hors chunk chargé
        @Nullable
        public CompoundTag look;
        @Nullable
        public String pendingOrder;
        // ordre actif donné depuis l'appli (follow/stay/home/work), alertes courantes, rapport du jour
        @Nullable
        public String order;
        public int alerts;
        public long alertCooldown;
        public long reportDay = -1;
        public CompoundTag report = new CompoundTag();
        // conséquences de la messagerie à appliquer au rechargement du PNJ (cœurs envers l'employeur, humeur)
        public int pendingHearts;
        public int pendingMood;
        // messagerie de l'appli Employés (géré par EmployeeChat)
        @Nullable
        public CompoundTag chat;

        CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("job", job.ordinal());
            if (center != null) {
                nbt.put("center", Nbt.pos(center));
            }
            nbt.putInt("radius", radius);
            if (depot != null) {
                nbt.put("depot", Nbt.pos(depot));
            }
            nbt.putInt("level", level);
            nbt.putInt("experience", experience);
            nbt.putBoolean("apprenticeChosen", apprenticeChosen);
            if (formerJob != null) {
                nbt.putString("formerJob", formerJob);
            }
            if (employer != null) {
                Nbt.putUUID(nbt, "employer", employer);
            }
            if (depotDimension != null) {
                nbt.putString("depotDimension", depotDimension.toString());
            }
            if (lastName != null) {
                nbt.putString("lastName", lastName);
            }
            if (lastPos != null) {
                nbt.put("lastPos", Nbt.pos(lastPos));
            }
            if (lastDimension != null) {
                nbt.putString("lastDimension", lastDimension.toString());
            }
            nbt.putFloat("lastHealth", lastHealth);
            nbt.putFloat("lastMaxHealth", lastMaxHealth);
            nbt.putInt("lastStatus", lastStatus);
            nbt.putLong("lastSeen", lastSeen);
            if (look != null) {
                nbt.put("look", look);
            }
            if (pendingOrder != null) {
                nbt.putString("pendingOrder", pendingOrder);
            }
            if (chat != null) {
                nbt.put("chat", chat);
            }
            if (order != null) {
                nbt.putString("order", order);
            }
            nbt.putInt("alerts", alerts);
            nbt.putLong("reportDay", reportDay);
            nbt.put("report", report);
            nbt.putInt("pendingHearts", pendingHearts);
            nbt.putInt("pendingMood", pendingMood);
            return nbt;
        }

        static Record fromNbt(CompoundTag nbt) {
            Record record = new Record();
            record.job = Job.byId(com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "job", 0));
            record.center = nbt.contains("center") ? Nbt.readPos(com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "center")) : null;
            record.radius = nbt.contains("radius") ? com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "radius", 0) : DEFAULT_RADIUS;
            record.depot = nbt.contains("depot") ? Nbt.readPos(com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "depot")) : null;
            record.level = Math.max(1, com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "level", 0));
            record.experience = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "experience", 0);
            record.apprenticeChosen = com.maitreyoshi.mcavie.util.Nbt.getBoolean(nbt, "apprenticeChosen", false);
            record.formerJob = nbt.contains("formerJob") ? com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "formerJob", "") : null;
            record.employer = Nbt.hasUUID(nbt, "employer") ? Nbt.getUUID(nbt, "employer") : null;
            record.depotDimension = nbt.contains("depotDimension") ? ResourceLocation.tryParse(com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "depotDimension", "")) : null;
            record.lastName = nbt.contains("lastName") ? com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "lastName", "") : null;
            record.lastPos = nbt.contains("lastPos") ? Nbt.readPos(com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "lastPos")) : null;
            record.lastDimension = nbt.contains("lastDimension") ? ResourceLocation.tryParse(com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "lastDimension", "")) : null;
            record.lastHealth = com.maitreyoshi.mcavie.util.Nbt.getFloat(nbt, "lastHealth", 0f);
            record.lastMaxHealth = nbt.contains("lastMaxHealth") ? com.maitreyoshi.mcavie.util.Nbt.getFloat(nbt, "lastMaxHealth", 0f) : 20;
            record.lastStatus = nbt.contains("lastStatus") ? com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "lastStatus", 0) : -1;
            record.lastSeen = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "lastSeen", 0L);
            record.look = nbt.contains("look") ? com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "look") : null;
            record.pendingOrder = nbt.contains("pendingOrder") ? com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "pendingOrder", "") : null;
            record.chat = nbt.contains("chat") ? com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "chat") : null;
            record.order = nbt.contains("order") ? com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "order", "") : null;
            record.alerts = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "alerts", 0);
            record.reportDay = nbt.contains("reportDay") ? com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "reportDay", 0L) : -1;
            record.report = com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "report");
            record.pendingHearts = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "pendingHearts", 0);
            record.pendingMood = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "pendingMood", 0);
            return record;
        }
    }
}
