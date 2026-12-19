package com.maitreyoshi.mcavie.phone.client;

import com.maitreyoshi.mcavie.MCAVie;
import com.maitreyoshi.mcavie.phone.PhoneItem;
import com.maitreyoshi.mcavie.phone.PhoneNetwork;
import com.maitreyoshi.mcavie.phone.client.PhoneClient.State;
import com.mojang.blaze3d.platform.NativeImage;
import com.maitreyoshi.mcavie.compat.client.ClientTickEvents;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.compat.client.HudRenderCallback;
import com.maitreyoshi.mcavie.compat.client.WorldRenderEvents;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import org.jetbrains.annotations.Nullable;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

public final class CameraMode {
    private static final int FLASH_TICKS = 6;
    private static final double MAX_ZOOM = 10;
    private static final double ZOOM_STEP = 1.2;
    private static final float JPEG_QUALITY = 0.88f;

    @Nullable
    private static State state;
    private static boolean capture;
    private static int flash;
    private static int uploadId;
    private static double zoom = 1;
    private static double targetZoom = 1;
    private static boolean hudWasHidden;
    private static boolean selfie;
    @Nullable
    private static CameraType previousPerspective;

    private CameraMode() {
    }

    public static void register() {
        ClientTickEvents.START_CLIENT_TICK.register(CameraMode::tick);
        WorldRenderEvents.END.register(() -> {
            if (capture) {
                capture = false;
                shoot();
            }
        });
        HudRenderCallback.EVENT.register(CameraMode::render);
    }

    public static boolean active() {
        return state != null;
    }

    public static double zoom() {
        return state == null ? 1 : zoom;
    }

    public static boolean selfie() {
        return state != null && selfie;
    }

    private static void toggleSelfie(Minecraft client) {
        selfie = !selfie;
        client.options.setCameraType(selfie ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
    }

    public static void scroll(double amount) {
        targetZoom = Math.max(1, Math.min(MAX_ZOOM, targetZoom * Math.pow(ZOOM_STEP, amount)));
    }

    public static void start(State phone) {
        state = phone;
        capture = false;
        flash = 0;
        zoom = 1;
        targetZoom = 1;
        Minecraft client = Minecraft.getInstance();
        hudWasHidden = client.options.hideGui;
        if (hudWasHidden) {
            client.options.hideGui = false;
        }
        selfie = false;
        previousPerspective = client.options.getCameraType();
        client.options.setCameraType(CameraType.FIRST_PERSON);
        client.setScreen(null);
    }

    public static void update(State phone) {
        if (state != null && state.number() == phone.number()) {
            state = phone.access() ? phone : null;
        }
    }

    public static void stop(boolean reopen) {
        State phone = state;
        if (phone != null) {
            Minecraft client = Minecraft.getInstance();
            if (client.options.hideGui != hudWasHidden) {
                client.options.hideGui = hudWasHidden;
            }
            if (previousPerspective != null) {
                client.options.setCameraType(previousPerspective);
            }
        }
        selfie = false;
        previousPerspective = null;
        state = null;
        capture = false;
        zoom = 1;
        targetZoom = 1;
        if (reopen && phone != null) {
            Minecraft.getInstance().setScreen(new PhoneScreen(phone));
            PhoneClient.send(phone.number(), PhoneNetwork.OP_REFRESH, buf -> {
            });
        }
    }

    private static void tick(Minecraft client) {
        if (flash > 0) {
            flash--;
        }
        if (state == null) {
            return;
        }
        if (client.player == null || client.screen != null || !holds(client)) {
            stop(false);
            return;
        }
        boolean shot = false;
        while (client.options.keyAttack.consumeClick()) {
            shot = true;
        }
        client.options.keyAttack.setDown(false);
        boolean back = false;
        while (client.options.keyUse.consumeClick()) {
            back = true;
        }
        client.options.keyUse.setDown(false);
        boolean flip = false;
        while (client.options.keySwapOffhand.consumeClick()) {
            flip = !flip;
        }
        if (flip) {
            toggleSelfie(client);
        }
        CameraType wanted = selfie ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON;
        if (client.options.getCameraType() != wanted) {
            client.options.setCameraType(wanted);
        }
        if (back) {
            stop(true);
        } else if (shot && flash == 0) {
            capture = true;
        }
    }

    private static boolean holds(Minecraft client) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (PhoneItem.numberOf(client.player.getItemInHand(hand)) == state.number()) {
                return true;
            }
        }
        return false;
    }

    private static void shoot() {
        Minecraft client = Minecraft.getInstance();
        State phone = state;
        if (phone == null) {
            return;
        }
        try (NativeImage screen = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
            upload(client, phone, screen);
        }
    }

    private static void upload(Minecraft client, State phone, NativeImage screen) {
        byte[] thumbnail;
        byte[] full;
        try (NativeImage big = new NativeImage(PhoneNetwork.FULL_WIDTH, PhoneNetwork.FULL_HEIGHT, false);
             NativeImage small = new NativeImage(PhoneNetwork.THUMB_WIDTH, PhoneNetwork.THUMB_HEIGHT, false)) {
            int[] crop = crop(screen.getWidth(), screen.getHeight());
            screen.resizeSubRectTo(crop[0], crop[1], crop[2], crop[3], big);
            screen.resizeSubRectTo(crop[0], crop[1], crop[2], crop[3], small);
            thumbnail = png(small);
            full = jpeg(big);
        } catch (IOException | RuntimeException e) {
            MCAVie.LOGGER.warn("Photo impossible", e);
            return;
        }
        if (client.player == null) {
            return;
        }
        if (thumbnail.length > PhoneNetwork.MAX_THUMB_BYTES || full.length > PhoneNetwork.MAX_FULL_BYTES) {
            client.player.displayClientMessage(Component.translatable("msg.better_mca.phone.photo_too_big"), true);
            return;
        }
        flash = FLASH_TICKS;
        client.player.playSound(SoundEvents.DISPENSER_FAIL, 0.4f, 2.0f);
        byte[] data = new byte[thumbnail.length + full.length];
        System.arraycopy(thumbnail, 0, data, 0, thumbnail.length);
        System.arraycopy(full, 0, data, thumbnail.length, full.length);
        int id = ++uploadId;
        int total = (data.length + PhoneNetwork.PHOTO_CHUNK - 1) / PhoneNetwork.PHOTO_CHUNK;
        for (int i = 0; i < total; i++) {
            FriendlyByteBuf buf = PacketByteBufs.create();
            buf.writeVarInt(phone.number());
            buf.writeVarInt(id);
            buf.writeVarInt(i);
            buf.writeVarInt(total);
            buf.writeVarInt(thumbnail.length);
            buf.writeByteArray(Arrays.copyOfRange(data, i * PhoneNetwork.PHOTO_CHUNK, Math.min(data.length, (i + 1) * PhoneNetwork.PHOTO_CHUNK)));
            ClientPlayNetworking.send(PhoneNetwork.PHOTO_UPLOAD, buf);
        }
    }

    private static byte[] png(NativeImage image) throws IOException {
        java.nio.file.Path file = java.nio.file.Files.createTempFile("better_mca_photo", ".png");
        try {
            image.writeToFile(file);
            return java.nio.file.Files.readAllBytes(file);
        } finally {
            java.nio.file.Files.deleteIfExists(file);
        }
    }

    private static int abgrToRgb(int p) {
        return ((p & 0xFF) << 16) | (p & 0xFF00) | ((p >> 16) & 0xFF);
    }

    private static byte[] jpeg(NativeImage image) throws IOException {
        int width = image.getWidth();
        int height = image.getHeight();
        BufferedImage buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                pixels[y * width + x] = abgrToRgb(image.getPixelRGBA(x, y));
            }
        }
        buffered.setRGB(0, 0, width, height, pixels, 0, width);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(JPEG_QUALITY);
            writer.setOutput(stream);
            writer.write(null, new IIOImage(buffered, null, null), param);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static int[] crop(int width, int height) {
        int w = width;
        int h = width * PhoneNetwork.FULL_HEIGHT / PhoneNetwork.FULL_WIDTH;
        if (h > height) {
            h = height;
            w = height * PhoneNetwork.FULL_WIDTH / PhoneNetwork.FULL_HEIGHT;
        }
        return new int[]{(width - w) / 2, (height - h) / 2, w, h};
    }

    public static void render(GuiGraphics context, float tickDelta) {
        Minecraft client = Minecraft.getInstance();
        if (state == null && flash == 0) {
            return;
        }
        int width = context.guiWidth();
        int height = context.guiHeight();
        if (state != null) {
            zoom += (targetZoom - zoom) * 0.25;
            if (Math.abs(targetZoom - zoom) < 0.005) {
                zoom = targetZoom;
            }
            int[] frame = crop(width, height);
            int x = frame[0];
            int y = frame[1];
            int w = frame[2];
            int h = frame[3];
            context.fill(0, 0, width, y, 0xC0000000);
            context.fill(0, y + h, width, height, 0xC0000000);
            context.fill(0, y, x, y + h, 0xC0000000);
            context.fill(x + w, y, width, y + h, 0xC0000000);
            int corner = Math.min(w, h) / 8;
            int m = 8;
            corner(context, x + m, y + m, corner, 1, 1);
            corner(context, x + w - m, y + m, corner, -1, 1);
            corner(context, x + m, y + h - m, corner, 1, -1);
            corner(context, x + w - m, y + h - m, corner, -1, -1);
            context.fill(width / 2 - 4, height / 2, width / 2 + 5, height / 2 + 1, 0x90FFFFFF);
            context.fill(width / 2, height / 2 - 4, width / 2 + 1, height / 2 + 5, 0x90FFFFFF);
            context.fill(x + m + 4, y + m + 4, x + m + 8, y + m + 8, 0xFFE5484D);
            if (selfie) {
                context.drawString(client.font, Component.translatable("gui.better_mca.phone.selfie"), x + m + 12, y + m + 4, 0xFFFFFFFF);
            }
            String level = String.format("x%.1f", zoom);
            int lw = client.font.width(level);
            context.fill(x + w - m - lw - 12, y + m + 4, x + w - m - 4, y + m + 18, 0x90000000);
            context.drawString(client.font, level, x + w - m - lw - 8, y + m + 7, 0xFFFFFFFF);
            int barX = x + w - m - 8;
            int barTop = y + h / 4;
            int barBottom = y + h * 3 / 4;
            context.fill(barX, barTop, barX + 2, barBottom, 0x60FFFFFF);
            int knob = barBottom - (int) ((barBottom - barTop) * Math.log(zoom) / Math.log(MAX_ZOOM));
            context.fill(barX - 3, knob - 1, barX + 5, knob + 2, 0xFFFFFFFF);
            Component hint = Component.translatable("gui.better_mca.phone.camera_hint", client.options.keySwapOffhand.getTranslatedKeyMessage());
            int tw = client.font.width(hint);
            context.fill(width / 2 - tw / 2 - 6, y + h - m - 18, width / 2 + tw / 2 + 6, y + h - m - 4, 0x90000000);
            context.drawCenteredString(client.font, hint, width / 2, y + h - m - 15, 0xFFFFFFFF);
        }
        if (flash > 0) {
            int alpha = (int) (200 * (flash - tickDelta) / FLASH_TICKS);
            if (alpha > 0) {
                context.fill(0, 0, width, height, (Math.min(alpha, 255) << 24) | 0xFFFFFF);
            }
        }
    }

    private static void corner(GuiGraphics context, int x, int y, int size, int dx, int dy) {
        int x2 = x + dx * size;
        int y2 = y + dy * size;
        context.fill(Math.min(x, x2), Math.min(y, y + dy * 2), Math.max(x, x2), Math.max(y, y + dy * 2), 0xFFFFFFFF);
        context.fill(Math.min(x, x + dx * 2), Math.min(y, y2), Math.max(x, x + dx * 2), Math.max(y, y2), 0xFFFFFFFF);
    }
}
