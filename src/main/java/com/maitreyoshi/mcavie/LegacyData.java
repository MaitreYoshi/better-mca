package com.maitreyoshi.mcavie;

import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.platform.Platform;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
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
        Path root = server.getWorldPath(LevelResource.ROOT);
        for (Path data : dataFolders(root)) {
            for (Path file : list(data)) {
                String name = file.getFileName().toString();
                if (name.startsWith(OLD + "_") && name.endsWith(".dat")) {
                    move(file, file.resolveSibling(rename(name)));
                }
            }
            Path old = data.resolve(OLD);
            for (Path file : list(old)) {
                move(file, data.resolve(MCAVie.MOD_ID).resolve(rename(file.getFileName().toString())));
            }
            try {
                Files.deleteIfExists(old);
            } catch (IOException e) {
                MCAVie.LOGGER.warn("Ancien dossier de données gardé : {}", old, e);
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
        for (LevelResource folder : List.of(LevelResource.PLAYER_ADVANCEMENTS_DIR, LevelResource.PLAYER_STATS_DIR)) {
            for (Path file : list(server.getWorldPath(folder))) {
                if (file.toString().endsWith(".json")) {
                    rewrite(file);
                }
            }
        }
    }

    private static List<Path> dataFolders(Path root) {
        List<Path> folders = new ArrayList<>(List.of(root.resolve("data")));
        Path dimensions = root.resolve("dimensions");
        if (Files.isDirectory(dimensions)) {
            try (Stream<Path> found = Files.walk(dimensions, 3)) {
                found.filter(path -> path.getNameCount() == dimensions.getNameCount() + 3 && path.endsWith("data") && Files.isDirectory(path)).forEach(folders::add);
            } catch (IOException e) {
                MCAVie.LOGGER.error("Impossible de lire {}", dimensions, e);
            }
        }
        return folders;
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

    public static void rename(CompoundTag nbt) {
        List<String> oldKeys = null;
        for (String key : nbt.keySet()) {
            if (!rename(key).equals(key)) {
                if (oldKeys == null) {
                    oldKeys = new ArrayList<>();
                }
                oldKeys.add(key);
            }
        }
        if (oldKeys != null) {
            for (String key : oldKeys) {
                Tag value = nbt.get(key);
                nbt.remove(key);
                if (!nbt.contains(rename(key))) {
                    nbt.put(rename(key), value);
                }
            }
        }
        List<String> texts = null;
        for (String key : nbt.keySet()) {
            Tag value = nbt.get(key);
            if (value instanceof StringTag string) {
                if (!rename(string.value()).equals(string.value())) {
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
                nbt.putString(key, rename(nbt.getStringOr(key, "")));
            }
        }
    }

    private static void renameChild(Tag value) {
        if (value instanceof CompoundTag compound) {
            rename(compound);
        } else if (value instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i) instanceof StringTag string) {
                    String renamed = rename(string.value());
                    if (!renamed.equals(string.value())) {
                        list.set(i, StringTag.valueOf(renamed));
                    }
                } else {
                    renameChild(list.get(i));
                }
            }
        }
    }
}
