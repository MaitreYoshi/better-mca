package com.maitreyoshi.mcavie.phone;

import com.maitreyoshi.mcavie.compat.Saved;
import com.maitreyoshi.mcavie.compat.Nbt;
import com.maitreyoshi.mcavie.MCAVie;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PhoneRegistry extends SavedData {
    private static final String DATA_ID = "better_mca_phones";
    public static final int NUMBERS = 1000;

    private final Map<Integer, Phone> phones = new HashMap<>();

    public static PhoneRegistry get(MinecraftServer server) {
        return Saved.get(server.overworld(), PhoneRegistry::fromNbt, PhoneRegistry::new, PhoneRegistry::save, DATA_ID);
    }

    private static PhoneRegistry fromNbt(CompoundTag nbt) {
        PhoneRegistry registry = new PhoneRegistry();
        CompoundTag all = com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "phones");
        for (String key : all.getAllKeys()) {
            try {
                int number = Integer.parseInt(key);
                if (number >= 0 && number < NUMBERS) {
                    registry.phones.put(number, Phone.fromNbt(all.getCompound(key)));
                }
            } catch (IllegalArgumentException e) {
                MCAVie.LOGGER.warn("Téléphone invalide dans le registre : {}", key);
            }
        }
        return registry;
    }

    @Override
    public CompoundTag save(CompoundTag nbt, net.minecraft.core.HolderLookup.Provider registries) {
        return save(nbt);
    }

    public CompoundTag save(CompoundTag nbt) {
        CompoundTag all = new CompoundTag();
        phones.forEach((number, phone) -> all.put(String.valueOf(number), phone.toNbt()));
        nbt.put("phones", all);
        return nbt;
    }

    @Nullable
    public Phone get(int number) {
        return phones.get(number);
    }

    public Map<Integer, Phone> all() {
        return phones;
    }

    public int allocate(RandomSource random) {
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < NUMBERS; i++) {
            if (!phones.containsKey(i)) {
                free.add(i);
            }
        }
        if (free.isEmpty()) {
            return -1;
        }
        int number = free.get(random.nextInt(free.size()));
        phones.put(number, new Phone());
        setDirty();
        return number;
    }

    public static String format(int number) {
        return String.format("%03d", number);
    }

    public static final class Phone {
        @Nullable
        public UUID owner;
        public String ownerName = "";
        public String ownerSkin = "";
        @Nullable
        public String code;
        public final Set<Integer> contacts = new LinkedHashSet<>();
        public final Map<Integer, Conversation> conversations = new LinkedHashMap<>();
        public final List<Photo> gallery = new ArrayList<>();
        public final Map<Integer, String> folders = new LinkedHashMap<>();
        public int nextFolder = 1;
        public String wallpaper = "";
        public final List<AgendaEvent> agenda = new ArrayList<>();
        public int nextEvent = 1;
        public long agendaDay = -1;

        public boolean references(UUID photo) {
            for (Photo entry : gallery) {
                if (entry.id().equals(photo)) {
                    return true;
                }
            }
            for (Conversation conversation : conversations.values()) {
                for (Message message : conversation.messages) {
                    if (photo.equals(message.photo())) {
                        return true;
                    }
                }
            }
            return false;
        }

        public int unread() {
            int total = 0;
            for (Conversation conversation : conversations.values()) {
                total += conversation.unread;
            }
            return total;
        }

        CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            if (owner != null) {
                Nbt.putUUID(nbt, "owner", owner);
            }
            nbt.putString("ownerName", ownerName);
            nbt.putString("ownerSkin", ownerSkin);
            if (code != null) {
                nbt.putString("code", code);
            }
            ListTag contactList = new ListTag();
            for (int number : contacts) {
                CompoundTag contact = new CompoundTag();
                contact.putInt("number", number);
                contactList.add(contact);
            }
            nbt.put("contacts", contactList);
            ListTag conversationList = new ListTag();
            conversations.forEach((number, conversation) -> {
                CompoundTag entry = conversation.toNbt();
                entry.putInt("number", number);
                conversationList.add(entry);
            });
            nbt.put("conversations", conversationList);
            ListTag galleryList = new ListTag();
            for (Photo photo : gallery) {
                CompoundTag entry = new CompoundTag();
                Nbt.putUUID(entry, "id", photo.id());
                entry.putLong("time", photo.time());
                if (photo.folder() != 0) {
                    entry.putInt("folder", photo.folder());
                }
                galleryList.add(entry);
            }
            nbt.put("gallery", galleryList);
            ListTag folderList = new ListTag();
            folders.forEach((id, name) -> {
                CompoundTag entry = new CompoundTag();
                entry.putInt("id", id);
                entry.putString("name", name);
                folderList.add(entry);
            });
            nbt.put("folders", folderList);
            nbt.putInt("nextFolder", nextFolder);
            if (!wallpaper.isEmpty()) {
                nbt.putString("wallpaper", wallpaper);
            }
            ListTag agendaList = new ListTag();
            for (AgendaEvent event : agenda) {
                CompoundTag entry = new CompoundTag();
                entry.putInt("id", event.id());
                entry.putLong("day", event.day());
                entry.putBoolean("yearly", event.yearly());
                entry.putString("title", event.title());
                agendaList.add(entry);
            }
            nbt.put("agenda", agendaList);
            nbt.putInt("nextEvent", nextEvent);
            nbt.putLong("agendaDay", agendaDay);
            return nbt;
        }

        static Phone fromNbt(CompoundTag nbt) {
            Phone phone = new Phone();
            if (Nbt.hasUUID(nbt, "owner")) {
                phone.owner = Nbt.getUUID(nbt, "owner");
            }
            phone.ownerName = com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "ownerName", "");
            phone.ownerSkin = com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "ownerSkin", "");
            if (nbt.contains("code")) {
                phone.code = com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "code", "");
            }
            for (Tag element : com.maitreyoshi.mcavie.util.Nbt.list(nbt, "contacts", 10)) {
                CompoundTag contact = (CompoundTag) element;
                phone.contacts.add(com.maitreyoshi.mcavie.util.Nbt.getInt(contact, "number", 0));
            }
            for (Tag element : com.maitreyoshi.mcavie.util.Nbt.list(nbt, "conversations", 10)) {
                CompoundTag entry = (CompoundTag) element;
                phone.conversations.put(com.maitreyoshi.mcavie.util.Nbt.getInt(entry, "number", 0), Conversation.fromNbt(entry));
            }
            for (Tag element : com.maitreyoshi.mcavie.util.Nbt.list(nbt, "folders", 10)) {
                CompoundTag entry = (CompoundTag) element;
                phone.folders.put(com.maitreyoshi.mcavie.util.Nbt.getInt(entry, "id", 0), com.maitreyoshi.mcavie.util.Nbt.getString(entry, "name", ""));
            }
            phone.nextFolder = Math.max(1, com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "nextFolder", 0));
            phone.wallpaper = com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "wallpaper", "");
            for (Tag element : com.maitreyoshi.mcavie.util.Nbt.list(nbt, "agenda", 10)) {
                CompoundTag entry = (CompoundTag) element;
                phone.agenda.add(new AgendaEvent(com.maitreyoshi.mcavie.util.Nbt.getInt(entry, "id", 0), com.maitreyoshi.mcavie.util.Nbt.getLong(entry, "day", 0L), com.maitreyoshi.mcavie.util.Nbt.getBoolean(entry, "yearly", false), com.maitreyoshi.mcavie.util.Nbt.getString(entry, "title", "")));
            }
            phone.nextEvent = Math.max(1, com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "nextEvent", 0));
            phone.agendaDay = nbt.contains("agendaDay") ? com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "agendaDay", 0L) : -1;
            for (Tag element : com.maitreyoshi.mcavie.util.Nbt.list(nbt, "gallery", 10)) {
                CompoundTag entry = (CompoundTag) element;
                if (Nbt.hasUUID(entry, "id")) {
                    int folder = com.maitreyoshi.mcavie.util.Nbt.getInt(entry, "folder", 0);
                    phone.gallery.add(new Photo(Nbt.getUUID(entry, "id"), com.maitreyoshi.mcavie.util.Nbt.getLong(entry, "time", 0L), phone.folders.containsKey(folder) ? folder : 0));
                }
            }
            return phone;
        }
    }

    public static final class Conversation {
        public final List<Message> messages = new ArrayList<>();
        public int unread;
        public long lastTime;

        CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("unread", unread);
            nbt.putLong("lastTime", lastTime);
            ListTag list = new ListTag();
            for (Message message : messages) {
                CompoundTag entry = new CompoundTag();
                entry.putBoolean("out", message.outgoing());
                entry.putString("text", message.text());
                entry.putLong("time", message.time());
                if (message.photo() != null) {
                    Nbt.putUUID(entry, "photo", message.photo());
                }
                list.add(entry);
            }
            nbt.put("messages", list);
            return nbt;
        }

        static Conversation fromNbt(CompoundTag nbt) {
            Conversation conversation = new Conversation();
            conversation.unread = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "unread", 0);
            conversation.lastTime = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "lastTime", 0L);
            for (Tag element : com.maitreyoshi.mcavie.util.Nbt.list(nbt, "messages", 10)) {
                CompoundTag entry = (CompoundTag) element;
                conversation.messages.add(new Message(com.maitreyoshi.mcavie.util.Nbt.getBoolean(entry, "out", false), com.maitreyoshi.mcavie.util.Nbt.getString(entry, "text", ""), com.maitreyoshi.mcavie.util.Nbt.getLong(entry, "time", 0L), Nbt.hasUUID(entry, "photo") ? Nbt.getUUID(entry, "photo") : null));
            }
            return conversation;
        }
    }

    public boolean referenced(UUID photo) {
        for (Phone phone : phones.values()) {
            if (phone.references(photo)) {
                return true;
            }
        }
        return false;
    }

    public record Message(boolean outgoing, String text, long time, @Nullable UUID photo) {
    }

    public record AgendaEvent(int id, long day, boolean yearly, String title) {
    }

    public record Photo(UUID id, long time, int folder) {
        public Photo(UUID id, long time) {
            this(id, time, 0);
        }
    }
}
