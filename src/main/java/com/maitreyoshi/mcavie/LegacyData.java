package com.maitreyoshi.mcavie;

import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.platform.Platform;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class LegacyData {
    private static final String OLD = "mca_vie";
    private static final String[] CONFIGS = {"_aging.json", "_phone.properties", "_rebirth.json", "_social.json", "_village.json"};

    private LegacyData() {
    }

    public static void init() {
        Path config = Platform.getConfigFolder();
        for (String name : CONFIGS) {
            Path from = config.resolve(OLD + name);
            Path to = config.resolve(MCAVie.MOD_ID + name);
            if (Files.isRegularFile(from)) {
                try {
                    if (Files.notExists(to)) {
                        Path temp = config.resolve(MCAVie.MOD_ID + name + ".tmp");
                        Files.writeString(temp, rename(Files.readString(from)));
                        Files.move(temp, to);
                    }
                    Files.delete(from);
                } catch (IOException e) {
                    MCAVie.LOGGER.error("Impossible de reprendre la config {}", from, e);
                }
            }
        }
        LifecycleEvent.SERVER_BEFORE_START.register(LegacyData::migrateWorld);
    }

    private static void migrateWorld(MinecraftServer server) {
        Path root = server.getSavePath(WorldSavePath.ROOT);
        for (Path file : list(root.resolve("data"))) {
            String name = file.getFileName().toString();
            if (name.startsWith(OLD + "_") && name.endsWith(".dat")) {
                move(file, file.resolveSibling(rename(name)));
            }
        }
        Path photos = root.resolve(MCAVie.MOD_ID + "_photos");
        Path oldPhotos = root.resolve(OLD + "_photos");
        for (Path file : list(oldPhotos)) {
            move(file, photos.resolve(file.getFileName()));
        }
        try {
            Files.deleteIfExists(oldPhotos);
        } catch (IOException e) {
            MCAVie.LOGGER.warn("Ancien dossier de photos gardé : {}", oldPhotos, e);
        }
        for (WorldSavePath folder : List.of(WorldSavePath.ADVANCEMENTS, WorldSavePath.STATS)) {
            for (Path file : list(server.getSavePath(folder))) {
                if (file.toString().endsWith(".json")) {
                    rewrite(file);
                }
            }
        }
    }

    private static List<Path> list(Path folder) {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(Files::isRegularFile).toList();
        } catch (IOException e) {
            MCAVie.LOGGER.error("Impossible de lire {}", folder, e);
            return List.of();
        }
    }

    private static void move(Path from, Path to) {
        try {
            if (Files.exists(to)) {
                Files.delete(from);
                return;
            }
            Files.createDirectories(to.getParent());
            Files.move(from, to);
        } catch (IOException e) {
            MCAVie.LOGGER.error("Impossible de reprendre {}", from, e);
        }
    }

    private static void rewrite(Path file) {
        try {
            String text = Files.readString(file);
            String renamed = text.replace(OLD + ":", MCAVie.MOD_ID + ":");
            if (renamed.equals(text)) {
                return;
            }
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(temp, renamed.getBytes(StandardCharsets.UTF_8));
            Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            MCAVie.LOGGER.error("Impossible de reprendre {}", file, e);
        }
    }

    public static String rename(String text) {
        if (!text.contains("mca")) {
            return text;
        }
        return text.replace(OLD, MCAVie.MOD_ID).replace("mcaVieTimeSpeed", "betterMcaTimeSpeed")
                .replace("mcaVieGenerationMode", "betterMcaGenerationMode")
                .replace("mcaVieExtraordinarySizes", "betterMcaExtraordinarySizes")
                .replace("mcavie_home", "better_mca_home").replace("mcavie_work", "better_mca_work");
    }

    public static void rename(NbtCompound nbt) {
        List<String> oldKeys = null;
        for (String key : nbt.getKeys()) {
            if (!rename(key).equals(key)) {
                if (oldKeys == null) {
                    oldKeys = new ArrayList<>();
                }
                oldKeys.add(key);
            }
        }
        if (oldKeys != null) {
            for (String key : oldKeys) {
                NbtElement value = nbt.get(key);
                nbt.remove(key);
                if (!nbt.contains(rename(key))) {
                    nbt.put(rename(key), value);
                }
            }
        }
        List<String> texts = null;
        for (String key : nbt.getKeys()) {
            NbtElement value = nbt.get(key);
            if (value instanceof NbtString string) {
                if (!rename(string.asString()).equals(string.asString())) {
                    if (texts == null) {
                        texts = new ArrayList<>();
                    }
                    texts.add(key);
                }
            } else {
                renameChild(value);
            }
        }
        if (texts != null) {
            for (String key : texts) {
                nbt.putString(key, rename(nbt.getString(key)));
            }
        }
    }

    private static void renameChild(NbtElement value) {
        if (value instanceof NbtCompound compound) {
            rename(compound);
        } else if (value instanceof NbtList list) {
            byte type = list.getHeldType();
            if (type == NbtElement.STRING_TYPE) {
                for (int i = 0; i < list.size(); i++) {
                    String text = list.getString(i);
                    String renamed = rename(text);
                    if (!renamed.equals(text)) {
                        list.set(i, NbtString.of(renamed));
                    }
                }
            } else if (type == NbtElement.COMPOUND_TYPE || type == NbtElement.LIST_TYPE) {
                for (int i = 0; i < list.size(); i++) {
                    renameChild(list.get(i));
                }
            }
        }
    }
}
