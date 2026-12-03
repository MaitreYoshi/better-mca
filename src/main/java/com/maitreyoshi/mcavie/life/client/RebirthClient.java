package com.maitreyoshi.mcavie.life.client;

import com.maitreyoshi.mcavie.compat.client.ClientPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.compat.client.ClientTickEvents;
import com.maitreyoshi.mcavie.life.Rebirth;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Côté client du mode génération : choix du corps à la réapparition, puis cinématique de réveil. */
public final class RebirthClient {
    public record Candidate(UUID id, String name, int generation, int years, boolean female, NbtCompound look) {
    }

    @Nullable
    private static List<Candidate> pending;
    private static boolean chosen;

    // Cinématique de réveil
    private static final int LENGTH = 250;
    private static int wakeTick = -1;
    private static String bodyName = "";
    private static boolean female;
    @Nullable
    private static Perspective savedPerspective;
    private static float startYaw;

    private RebirthClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Rebirth.CANDIDATES, (client, handler, buf, responseSender) -> {
            int count = buf.readVarInt();
            List<Candidate> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                UUID id = buf.readUuid();
                String name = buf.readString();
                int generation = buf.readVarInt();
                int years = buf.readVarInt();
                boolean female = buf.readBoolean();
                NbtCompound look = buf.readNbt();
                list.add(new Candidate(id, name, generation, years, female, look == null ? new NbtCompound() : look));
            }
            client.execute(() -> {
                pending = list.isEmpty() ? null : list;
                chosen = false;
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(Rebirth.WAKE, (client, handler, buf, responseSender) -> {
            String name = buf.readString();
            boolean cinematic = buf.readBoolean();
            boolean isFemale = buf.readBoolean();
            int generation = buf.isReadable() ? buf.readVarInt() : 0;
            String fullName = buf.isReadable() ? buf.readString() : name;
            int years = buf.isReadable() ? buf.readVarInt() : -1;
            client.execute(() -> {
                chapter = generation > 0 ? (years >= 0
                        ? Text.translatable("msg.mca_vie.rebirth.chapter", generation, fullName, years)
                        : Text.translatable("msg.mca_vie.rebirth.chapter.no_age", generation, fullName)) : null;
                pending = null;
                chosen = false;
                if (client.currentScreen instanceof RebirthScreen) {
                    client.setScreen(null);
                }
                if (cinematic) {
                    female = isFemale;
                    chapterTick = -1;
                    start(client, name);
                } else {
                    chapterTick = 0;
                    if (client.player != null) {
                        client.player.sendMessage(Text.translatable("msg.mca_vie.rebirth.done", name), false);
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(com.maitreyoshi.mcavie.life.PlayerAges.FINAL_SLEEP_OFFER, (client, handler, buf, responseSender) ->
                client.execute(() -> {
                    finalSleep = true;
                    if (client.currentScreen instanceof net.minecraft.client.gui.screen.SleepingChatScreen screen) {
                        screen.resize(client, client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(com.maitreyoshi.mcavie.life.PlayerAges.ASK_AGE, (client, handler, buf, responseSender) ->
                client.execute(() -> askAge = true));
        ClientPlayNetworking.registerGlobalReceiver(com.maitreyoshi.mcavie.life.PlayerAges.MODE, (client, handler, buf, responseSender) -> {
            boolean active = buf.readBoolean();
            client.execute(() -> {
                if (generationMode == active) {
                    return;
                }
                generationMode = active;
                // écran Destin déjà ouvert à la connexion : il se redessine avec ou sans la case Âge
                if (client.currentScreen instanceof net.conczin.mca.client.gui.DestinyScreen screen) {
                    screen.resize(client, client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
                }
            });
        });
        ClientTickEvents.START_CLIENT_TICK.register(RebirthClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            askAge = false;
            generationMode = false;
            pending = null;
            chosen = false;
            chapterTick = -1;
            stop(client);
        }));
    }

    private static boolean finalSleep;
    /** Demande d'âge en attente : ouverte dès qu'aucun autre écran n'est affiché. */
    private static boolean askAge;

    private static boolean generationMode;

    public static boolean generationMode() {
        return generationMode;
    }

    public static void ageChosen() {
        askAge = false;
    }

    public static boolean finalSleepOffered() {
        return finalSleep;
    }

    public static void sleepForever() {
        finalSleep = false;
        ClientPlayNetworking.send(com.maitreyoshi.mcavie.life.PlayerAges.FINAL_SLEEP, com.maitreyoshi.mcavie.compat.PacketByteBufs.create());
    }

    /** Remplace le clic sur « Réapparaître » quand un choix de corps est possible. */
    public static boolean interceptRespawn() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (pending == null || chosen) {
            return false;
        }
        client.setScreen(new RebirthScreen(pending));
        return true;
    }

    static void chosen() {
        chosen = true;
    }

    // ---- cinématique ----

    public static boolean active() {
        return wakeTick >= 0;
    }

    private static void start(MinecraftClient client, String name) {
        bodyName = name;
        wakeTick = 0;
        savedPerspective = client.options.getPerspective();
        client.options.setPerspective(Perspective.FIRST_PERSON);
        if (client.player != null) {
            startYaw = client.player.getYaw();
        }
    }

    private static void stop(MinecraftClient client) {
        if (wakeTick < 0) {
            return;
        }
        wakeTick = -1;
        if (savedPerspective != null) {
            client.options.setPerspective(savedPerspective);
            savedPerspective = null;
        }
    }

    private static void tick(MinecraftClient client) {
        if (askAge && client.currentScreen == null && client.player != null && client.player.isAlive() && wakeTick < 0) {
            askAge = false;
            client.setScreen(new AgeScreen());
        }
        if (finalSleep && (client.player == null || !client.player.isSleeping())) {
            finalSleep = false;
        }
        if (client.currentScreen instanceof RebirthScreen && chosen && client.player != null && client.player.isAlive()) {
            client.setScreen(null);
        }
        if (chapterTick >= 0 && ++chapterTick >= CHAPTER_LENGTH) {
            chapterTick = -1;
        }
        if (wakeTick < 0) {
            return;
        }
        ClientPlayerEntity player = client.player;
        if (player == null || player.isDead()) {
            stop(client);
            return;
        }
        KeyBinding.unpressAll();
        player.prevPitch = player.getPitch();
        player.prevYaw = player.getYaw();
        player.setPitch(pitchAt(wakeTick + 1));
        player.setYaw(startYaw + yawAt(wakeTick + 1));
        player.setHeadYaw(player.getYaw());
        switch (wakeTick) {
            case 4, 24 -> sound(client, SoundEvents.ENTITY_WARDEN_HEARTBEAT, 0.55f, 0.6f);
            case 40 -> sound(client, SoundEvents.ENTITY_PLAYER_BREATH, 0.75f, 0.5f);
            case 80 -> sound(client, SoundEvents.ENTITY_PLAYER_BREATH, 0.9f, 0.7f);
            case 112 -> sound(client, SoundEvents.ENTITY_PLAYER_BREATH, 1.0f, 0.9f);
            case 140 -> sound(client, (female ? net.conczin.mca.SoundsMCA.VILLAGER_FEMALE_SURPRISE : net.conczin.mca.SoundsMCA.VILLAGER_MALE_SURPRISE).get(), 1.0f, 0.8f);
            case 176 -> sound(client, (female ? net.conczin.mca.SoundsMCA.VILLAGER_FEMALE_SURPRISE : net.conczin.mca.SoundsMCA.VILLAGER_MALE_SURPRISE).get(), 0.9f, 0.5f);
            case 204 -> sound(client, SoundEvents.ENTITY_PLAYER_BREATH, 1.1f, 0.5f);
            default -> {
            }
        }
        wakeTick++;
        if (wakeTick == CHAPTER_START) {
            chapterTick = 0;
        }
        if (wakeTick >= LENGTH) {
            stop(client);
            if (chapter == null) {
                client.inGameHud.setOverlayMessage(Text.translatable("msg.mca_vie.rebirth.done", bodyName), false);
            }
        }
    }

    private static void sound(MinecraftClient client, SoundEvent sound, float pitch, float volume) {
        client.getSoundManager().play(PositionedSoundInstance.master(sound, pitch, volume));
    }

    /** Passe de a à b entre t0 et t1, en douceur. */
    private static float ease(float t, float t0, float t1, float a, float b) {
        return MathHelper.lerp(smooth((t - t0) / (t1 - t0)), a, b);
    }

    /** Tête légèrement baissée, puis vers les mains, puis on la relève. */
    private static float pitchAt(float t) {
        if (t < 110) {
            return 22;
        }
        if (t < 130) {
            return ease(t, 110, 130, 22, 44);
        }
        if (t < 218) {
            return 44;
        }
        return ease(t, 218, 245, 44, 4);
    }

    /** Regard : main droite, main gauche, encore la droite, puis les deux (centre). */
    private static float yawAt(float t) {
        if (t < 132) {
            return 0;
        }
        if (t < 146) {
            return ease(t, 132, 146, 0, LOOK);
        }
        if (t < 154) {
            return LOOK;
        }
        if (t < 170) {
            return ease(t, 154, 170, LOOK, -LOOK);
        }
        if (t < 176) {
            return -LOOK;
        }
        if (t < 188) {
            return ease(t, 176, 188, -LOOK, LOOK * 0.7f);
        }
        if (t < 202) {
            return ease(t, 188, 202, LOOK * 0.7f, 0);
        }
        return 0;
    }

    private static final float LOOK = 20;

    /** Décalage du regard (-1 gauche, 1 droite), pour que les mains restent en place pendant qu'on tourne la tête. */
    public static float lookShift(float tickDelta) {
        return yawAt(wakeTick + tickDelta) / LOOK;
    }

    /** Ouverture des yeux : 0 = fermés, 1 = grands ouverts. Clignements avant le réveil complet. */
    static float openness(float t) {
        if (t < 36) {
            return 0;
        }
        if (t < 46) {
            return 0.22f * smooth((t - 36) / 10f);
        }
        if (t < 58) {
            return 0.22f * (1 - smooth((t - 46) / 12f));
        }
        if (t < 76) {
            return 0;
        }
        if (t < 92) {
            return 0.55f * smooth((t - 76) / 16f);
        }
        if (t < 102) {
            return MathHelper.lerp(smooth((t - 92) / 10f), 0.55f, 0.35f);
        }
        if (t < 126) {
            return MathHelper.lerp(smooth((t - 102) / 24f), 0.35f, 1);
        }
        return 1;
    }

    /** Mains sorties devant soi : 0 = rangées hors champ, 1 = devant les yeux. */
    public static float armsRaised(float tickDelta) {
        float t = wakeTick + tickDelta;
        if (t < 108) {
            return 0;
        }
        if (t < 128) {
            return smooth((t - 108) / 20f);
        }
        if (t < 210) {
            return 1;
        }
        return 1 - smooth((t - 210) / 16f);
    }

    private static float smooth(float x) {
        x = MathHelper.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** Paupières, voile sombre et nom du corps, en un seul tracé. Remplace le HUD pendant la cinématique. */
    public static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        float t = wakeTick + tickDelta;
        float open = openness(t);
        Matrix4f m = context.getMatrices().peek().getPositionMatrix();
        VertexConsumer vc = context.getVertexConsumers().getBuffer(RenderLayer.getGui());

        float veil = t < 76 ? 0.75f : MathHelper.lerp(smooth((t - 76) / 90f), 0.75f, 0);
        if (veil > 0.01f) {
            int c = (int) (veil * 255) << 24;
            quad(vc, m, 0, 0, w, h, c, c);
        }

        // paupières en amande : plus fermées sur les côtés, bord adouci
        float half = h / 2f;
        float strip = 3;
        float soft = Math.max(4, 18 * (1 - open * 0.6f));
        for (float x = 0; x < w; x += strip) {
            float u = (x + strip / 2f - w / 2f) / (w / 2f);
            float curve = (float) Math.sqrt(Math.max(0, 1 - u * u * 0.85f));
            float gap = half * 1.15f * open * curve;
            float top = half - gap;
            float bottom = half + gap;
            float x2 = Math.min(w, x + strip);
            if (top > 0) {
                quad(vc, m, x, 0, x2, top, 0xFF000000, 0xFF000000);
            }
            if (bottom < h) {
                quad(vc, m, x, bottom, x2, h, 0xFF000000, 0xFF000000);
            }
            if (gap > 0) {
                quad(vc, m, x, top, x2, Math.min(half, top + soft), 0xFF000000, 0x00000000);
                quad(vc, m, x, Math.max(half, bottom - soft), x2, bottom, 0x00000000, 0xFF000000);
            }
        }
        context.draw();

        if (chapter == null && t > 225) {
            float alpha = Math.min(1, (t - 225) / 12f) * (t > LENGTH - 10 ? (LENGTH - t) / 10f : 1);
            int a = MathHelper.clamp((int) (alpha * 255), 4, 255);
            Text text = Text.translatable("msg.mca_vie.rebirth.done", bodyName);
            context.drawCenteredTextWithShadow(client.textRenderer, text, w / 2, h - 60, (a << 24) | 0xF0E0C0);
        }
        renderChapter(context, tickDelta);
    }

    // ---- titre de chapitre ----

    private static final int CHAPTER_START = 215;
    private static final int CHAPTER_LENGTH = 150;
    @Nullable
    private static Text chapter;
    private static int chapterTick = -1;

    /** « Génération N · Prénom NOM, X ans », discret, qui apparaît puis s'efface. */
    public static void renderChapter(DrawContext context, float tickDelta) {
        if (chapterTick < 0 || chapter == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        float t = chapterTick + tickDelta;
        float alpha = Math.min(smooth(t / 25f), 1 - smooth((t - (CHAPTER_LENGTH - 45)) / 45f));
        int a = (int) (alpha * 255);
        if (a < 5) {
            return;
        }
        int w = context.getScaledWindowWidth();
        int y = context.getScaledWindowHeight() / 3;
        int textW = client.textRenderer.getWidth(chapter);
        // filet doré qui s'étire sous le titre
        int line = (int) ((textW / 2 + 12) * smooth(t / 40f));
        context.fill(w / 2 - line, y + 12, w / 2 + line, y + 13, ((a * 2 / 3) << 24) | 0xC8A870);
        context.drawCenteredTextWithShadow(client.textRenderer, chapter, w / 2, y, (a << 24) | 0xF0E0C0);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x1, float y1, float x2, float y2, int top, int bottom) {
        vc.vertex(m, x1, y1, 0).color(top).next();
        vc.vertex(m, x1, y2, 0).color(bottom).next();
        vc.vertex(m, x2, y2, 0).color(bottom).next();
        vc.vertex(m, x2, y1, 0).color(top).next();
    }
}
