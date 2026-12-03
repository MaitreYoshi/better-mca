package com.maitreyoshi.mcavie.life;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.maitreyoshi.mcavie.MCAVie;
import dev.architectury.platform.Platform;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Réglages du mode génération (config serveur). L'activation est la gamerule mcaVieGenerationMode. */
public final class RebirthConfig {
    private static final String FILE = "mca_vie_rebirth.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static RebirthConfig instance;

    public int version = 2;
    /** Descendants de tout âge proposés (sauf les bébés) ; sinon adultes seulement. */
    public boolean allowMinors = true;
    /** Sans descendant disponible : renaître dans le PNJ adulte le plus proche. */
    public boolean fallbackNearest = true;
    /** Distance maximale (blocs) du PNJ le plus proche. */
    public int nearestRadius = 128;
    /** Petite cinématique de réveil après la renaissance. */
    public boolean wakeUpCinematic = true;

    public static RebirthConfig get() {
        if (instance == null) {
            load();
        }
        return instance;
    }

    public static void load() {
        Path path = Platform.getConfigFolder().resolve(FILE);
        RebirthConfig config = null;
        boolean readable = true;
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                config = GSON.fromJson(reader, RebirthConfig.class);
            } catch (Exception e) {
                MCAVie.LOGGER.error("Impossible de lire {}, valeurs par défaut utilisées", FILE, e);
                readable = false;
            }
        }
        if (config == null) {
            config = new RebirthConfig();
        }
        if (config.version < 2) {
            config.allowMinors = true;
            config.version = 2;
        }
        config.nearestRadius = Math.max(8, Math.min(1024, config.nearestRadius));
        instance = config;
        if (!readable) {
            return;
        }
        try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            GSON.toJson(config, writer);
        } catch (IOException e) {
            MCAVie.LOGGER.warn("Impossible d'écrire {}", FILE, e);
        }
    }
}
