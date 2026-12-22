package com.maitreyoshi.mcavie.life.client;

import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.life.TombstoneBlocks;
import com.maitreyoshi.mcavie.life.TombstoneDetails;
import com.maitreyoshi.mcavie.life.TombstonePortraits;
import com.maitreyoshi.mcavie.phone.client.PhonePhotos;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.maitreyoshi.mcavie.compat.client.ClientPlayConnectionEvents;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import net.conczin.mca.block.TombstoneBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.util.Util;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.client.gui.Font;
import com.maitreyoshi.mcavie.compat.client.Buffers;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class TombstoneClient {
    private static final long REFRESH_MS = 10_000;
    private static final float MAX_SCALE = 0.75f;
    private static final int FRAME_COLOR = 0xFF3A3226;
    private static final int EMPTY_COLOR = 0xFF202030;
    private static final int WOOD_FRAME_COLOR = 0xFF4A2F18;
    private static final int OVAL_RIM_COLOR = 0xFFD4AF37;
    private static final int OVAL_STRIPS = 20;

    private record Portrait(Optional<UUID> image, long time) {
    }

    private static final Map<UUID, Portrait> PORTRAITS = new HashMap<>();
    private static final Map<UUID, Long> REQUESTED = new HashMap<>();

    private TombstoneClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(TombstonePortraits.RESULT, (client, handler, buf, responseSender) -> {
            UUID person = buf.readUUID();
            UUID image = buf.readBoolean() ? buf.readUUID() : null;
            client.execute(() -> PORTRAITS.put(person, new Portrait(Optional.ofNullable(image), Util.getMillis())));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            PORTRAITS.clear();
            REQUESTED.clear();
        });
    }

    @Nullable
    static UUID portrait(UUID person) {
        long now = Util.getMillis();
        Portrait portrait = PORTRAITS.get(person);
        Long requested = REQUESTED.get(person);
        if ((portrait == null || now - portrait.time() > REFRESH_MS) && (requested == null || now - requested > REFRESH_MS)) {
            REQUESTED.put(person, now);
            FriendlyByteBuf buf = PacketByteBufs.create();
            buf.writeUUID(person);
            ClientPlayNetworking.send(TombstonePortraits.REQUEST, buf);
        }
        return portrait == null ? null : portrait.image().orElse(null);
    }

    private static Component date(long day) {
        return date(WorldCalendar.dateOfDay(day));
    }

    private static Component calendarDate(@Nullable Long exact, long day) {
        return exact != null ? date(WorldCalendar.dateOfCalendarDay(exact)) : date(day);
    }

    private static Component date(LocalDate date) {
        return Component.translatable("block.better_mca.tombstone.date", date.getDayOfMonth(),
                Component.translatable("block.better_mca.tombstone.month." + date.getMonthValue()), date.getYear() <= 0 ? date.getYear() - 1 : date.getYear());
    }

    static String lives(TombstoneDetails details) {
        List<Long> past = details.pastLives();
        StringBuilder out = new StringBuilder();
        String start = details.birth() == null ? "?" : String.valueOf(details.exactBirth() != null
                ? WorldCalendar.displayYearOfCalendarDay(details.exactBirth()) : WorldCalendar.displayYearOfDay(details.birth()));
        for (int i = 0; i + 1 < past.size(); i += 2) {
            out.append('(').append(start).append('-').append(WorldCalendar.displayYearOfCalendarDay(past.get(i))).append(") ");
            start = String.valueOf(WorldCalendar.displayYearOfCalendarDay(past.get(i + 1)));
        }
        int end = details.exactDeath() != null ? WorldCalendar.displayYearOfCalendarDay(details.exactDeath()) : WorldCalendar.displayYearOfDay(details.death());
        return out.append('(').append(start).append('-').append(end).append(')').toString();
    }

    public static void render(TombstoneDetails details, String epitaph, TombstoneBlock block, Font text, PoseStack matrices,
                              Buffers consumers, int light) {
        layout(details, epitaph, TombstoneModels.Look.MCA, block.getLineWidth(), block.getMaxTextHeight() + 30, text, matrices, consumers, light);
    }

    public static void renderStyled(TombstoneDetails details, String epitaph, int tier, BlockState state, Font text, PoseStack matrices,
                                    Buffers consumers, int light) {
        matrices.pushPose();
        matrices.translate(0.5, 0, 0.5);
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        matrices.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        TombstoneModels.TextArea area = TombstoneModels.area(tier);
        matrices.translate(0, area.top(), area.z());
        matrices.scale(0.010416667F, 0.010416667F, 0.010416667F);
        matrices.mulPose(Axis.ZP.rotationDegrees(180));
        layout(details, epitaph, area.look(), area.width(), area.height(), text, matrices, consumers, light);
        matrices.popPose();
    }

    private static final float MIN_RATIO = 0.4f;
    private static final Map<FitKey, Fit> FITS = new HashMap<>();

    private record FitKey(String epitaph, List<String> fixed, float width, float height, float max) {
    }

    public record Fit(List<Component> epitaph, float fixedScale, float scale) {
        public float height(int fixed) {
            return fixed * 10 * fixedScale + (epitaph.isEmpty() ? 0 : 2 * fixedScale + epitaph.size() * 10 * scale);
        }
    }

    public static String epitaph(TombstoneBlock.Data data, boolean footer) {
        String text = data.getText();
        if (text.isBlank()) {
            if (!footer) {
                return "";
            }
            return net.minecraft.client.resources.language.I18n.get("block.mca.tombstone.footer." + data.getGender().binary().getDataName());
        }
        String[] lines = text.strip().split("\n", -1);
        String name = data.getEntityName().orElse(null);
        if (lines.length < 3 || name == null || !lines[0].strip().equals(net.minecraft.client.resources.language.I18n.get("block.mca.tombstone.header"))
                || !name.startsWith(lines[1].strip()) || lines[1].isBlank()) {
            return text;
        }
        int start = 2;
        if (lines[2].strip().matches("\\(.*\\d.*\\)")) {
            start = 3;
        }
        return String.join("\n", java.util.Arrays.copyOfRange(lines, start, lines.length));
    }

    public static Fit fit(List<Component> fixed, String epitaph, Font text, float width, float height, float max) {
        List<String> keys = new ArrayList<>(fixed.size());
        for (Component c : fixed) {
            keys.add(c.getString());
        }
        FitKey key = new FitKey(epitaph == null ? "" : epitaph.strip(), keys, width, height, max);
        Fit cached = FITS.get(key);
        if (cached != null) {
            return cached;
        }
        if (FITS.size() > 512) {
            FITS.clear();
        }
        Fit fit = compute(fixed.size(), key.epitaph(), text, width, height, max);
        FITS.put(key, fit);
        return fit;
    }

    private static Fit compute(int fixed, String epitaph, Font text, float width, float height, float max) {
        float base = Math.min(max, height / (Math.max(1, fixed) * 10));
        float least = max * MIN_RATIO;
        if (epitaph.isEmpty()) {
            return new Fit(List.of(), base, base);
        }
        for (float shrink : new float[]{1f, 0.9f, 0.8f, 0.7f, 0.6f, 0.5f}) {
            float fs = base * shrink;
            float room = height - fixed * 10 * fs - 2 * fs;
            for (float es = Math.min(fs, max); es >= least; es *= 0.92f) {
                List<Component> lines = wrap(epitaph, text, width / es);
                if (lines.size() * 10 * es <= room) {
                    return new Fit(lines, fs, es);
                }
            }
        }
        float fs = base * 0.5f;
        float room = Math.max(0, height - fixed * 10 * fs - 2 * fs);
        List<Component> lines = wrap(epitaph, text, width / least);
        int keep = Math.max(1, (int) (room / (10 * least)));
        return new Fit(lines.size() > keep ? new ArrayList<>(lines.subList(0, keep)) : lines, fs, least);
    }

    private static List<Component> wrap(String epitaph, Font text, float wrap) {
        List<Component> lines = new ArrayList<>();
        Style italic = Style.EMPTY.withItalic(true);
        for (String paragraph : epitaph.split("\n")) {
            if (paragraph.isBlank()) {
                continue;
            }
            for (FormattedText part : text.getSplitter().splitLines(paragraph.strip(), Math.max(1, (int) wrap), italic)) {
                lines.add(Component.literal(part.getString()).withStyle(ChatFormatting.ITALIC));
            }
        }
        return lines;
    }

    private static void layout(TombstoneDetails details, String epitaph, TombstoneModels.Look look, float width, float height, Font text,
                               PoseStack matrices, Buffers consumers, int light) {
        UUID image = portrait(details.person());

        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(details.firstName()));
        if (!details.lastName().isEmpty()) {
            lines.add(Component.literal(details.lastName().toUpperCase(Locale.ROOT)));
        }
        if (details.job() != null) {
            lines.add(Component.translatable(details.job()));
        }
        Component born = details.birth() == null ? null : Component.translatable("block.better_mca.tombstone.born", calendarDate(details.exactBirth(), details.birth()));
        Component died = Component.translatable("block.better_mca.tombstone.died", calendarDate(details.exactDeath(), details.death()));

        float medallion = image == null ? 0 : Math.max(14, Math.min(36, Math.round(height * 0.4f)));
        float gap = image == null ? 0 : 3;
        float available = height - medallion - gap;

        if (!details.pastLives().isEmpty()) {
            lines.add(Component.literal(lives(details)));
        } else if (born == null) {
            lines.add(died);
        } else {
            Component both = Component.translatable("block.better_mca.tombstone.dates", born, died);
            float scale = Math.min(MAX_SCALE, available / ((lines.size() + 1) * 10));
            if (text.width(both) * scale <= width) {
                lines.add(both);
            } else {
                lines.add(born);
                lines.add(died);
            }
        }

        int fixed = lines.size();
        Fit fit = fit(lines, epitaph, text, width, available, MAX_SCALE);
        lines.addAll(fit.epitaph());
        float y = (height - medallion - gap - fit.height(fixed)) / 2;

        if (image != null) {
            if (look == TombstoneModels.Look.ENGRAVED || look == TombstoneModels.Look.GOLD) {
                drawOval(image, matrices, consumers, y, medallion, light);
            } else {
                drawMedallion(image, matrices, consumers, -medallion / 2, y, medallion, look == TombstoneModels.Look.WOOD ? WOOD_FRAME_COLOR : FRAME_COLOR, light);
            }
            y += medallion + gap;
        }

        for (int i = 0; i < lines.size(); i++) {
            Component line = lines.get(i);
            if (i == fixed) {
                y += 2 * fit.fixedScale();
            }
            float scale = i < fixed ? fit.fixedScale() : fit.scale();
            float lineScale = Math.min(scale, width / Math.max(1, text.width(line)));
            matrices.pushPose();
            matrices.translate(0, y + (10 * scale - 10 * lineScale) / 2, 0);
            matrices.scale(lineScale, lineScale, lineScale);
            boolean name = i < fixed && (i == 0 || (i == 1 && !details.lastName().isEmpty()));
            float x = -text.width(line) / 2F;
            switch (look) {
                case WOOD -> consumers.text(line.getVisualOrderText(), x, 0, name ? 0xFF2E1C0C : 0xFF4A3420, false, Font.DisplayMode.NORMAL, 0, light);
                case ENGRAVED -> consumers.text(line.getVisualOrderText(), x, 0, name ? 0xFF262626 : 0xFF3C3C3C, false, Font.DisplayMode.NORMAL, 0, light);
                case GOLD -> consumers.outlined(line.getVisualOrderText(), x, 0, name ? 0xFFF2CC5A : 0xFFD9B24C, 0xFF3E2A0A, light);
                default -> consumers.outlined(line.getVisualOrderText(), x, 0, name ? 0xFFFFFFFF : 0xFFD8D8D8, 0xFF000000, light);
            }
            matrices.popPose();
            y += 10 * scale;
        }
    }

    static void drawOval(UUID image, PoseStack matrices, Buffers consumers, float y, float size, int light) {
        float border = Math.max(1, size / 14);
        float height = size;
        float width = size * 0.78f;
        float cy = y + height / 2;
        PhonePhotos.Picture picture = PhonePhotos.portrait(image);
        float innerW = width / 2 - border;
        float innerH = height / 2 - border;
        float top = cy - innerH;
        float ratio = innerW / innerH;
        consumers.draw(RenderTypes.textBackground(), (frame, position) -> {
            for (int i = 0; i < OVAL_STRIPS; i++) {
                float y0 = y + height * i / OVAL_STRIPS;
                float y1 = y + height * (i + 1) / OVAL_STRIPS;
                float half = halfWidth(width / 2, height / 2, (y0 + y1) / 2 - cy);
                rect(frame, position, -half, y0, half, y1, 0, OVAL_RIM_COLOR, light);
            }
            if (picture == null) {
                for (int i = 0; i < OVAL_STRIPS; i++) {
                    float y0 = top + 2 * innerH * i / OVAL_STRIPS;
                    float y1 = top + 2 * innerH * (i + 1) / OVAL_STRIPS;
                    float half = halfWidth(innerW, innerH, (y0 + y1) / 2 - cy);
                    rect(frame, position, -half, y0, half, y1, -0.15f, EMPTY_COLOR, light);
                }
            }
        });
        if (picture == null) {
            return;
        }
        consumers.draw(RenderTypes.text(picture.texture()), (buffer, position) -> {
            for (int i = 0; i < OVAL_STRIPS; i++) {
                float y0 = top + 2 * innerH * i / OVAL_STRIPS;
                float y1 = top + 2 * innerH * (i + 1) / OVAL_STRIPS;
                float half = halfWidth(innerW, innerH, (y0 + y1) / 2 - cy);
                float u0 = 0.5f - ratio / 2 * half / innerW;
                float u1 = 0.5f + ratio / 2 * half / innerW;
                float v0 = (y0 - top) / (2 * innerH);
                float v1 = (y1 - top) / (2 * innerH);
                vertex(buffer, position, -half, y0, -0.15f, u0, v0);
                vertex(buffer, position, -half, y1, -0.15f, u0, v1);
                vertex(buffer, position, half, y1, -0.15f, u1, v1);
                vertex(buffer, position, half, y0, -0.15f, u1, v0);
            }
        });
    }

    private static float halfWidth(float a, float b, float dy) {
        float t = dy / b;
        return a * (float) Math.sqrt(Math.max(0, 1 - t * t));
    }

    private static void drawMedallion(UUID image, PoseStack matrices, Buffers consumers, float x, float y, float size, int frameColor, int light) {
        float border = Math.max(1, size / 14);
        float x1 = x + size;
        float y1 = y + size;
        float ix = x + border;
        float iy = y + border;
        float ix1 = x1 - border;
        float iy1 = y1 - border;
        PhonePhotos.Picture picture = PhonePhotos.portrait(image);
        consumers.draw(RenderTypes.textBackground(), (frame, position) -> {
            rect(frame, position, x, y, x1, y + border, 0, frameColor, light);
            rect(frame, position, x, y1 - border, x1, y1, 0, frameColor, light);
            rect(frame, position, x, y + border, x + border, y1 - border, 0, frameColor, light);
            rect(frame, position, x1 - border, y + border, x1, y1 - border, 0, frameColor, light);
            if (picture == null) {
                rect(frame, position, ix, iy, ix1, iy1, 0, EMPTY_COLOR, light);
            }
        });
        if (picture == null) {
            return;
        }
        consumers.draw(RenderTypes.text(picture.texture()), (buffer, position) -> {
            vertex(buffer, position, ix, iy, 0, 0, 0);
            vertex(buffer, position, ix, iy1, 0, 0, 1);
            vertex(buffer, position, ix1, iy1, 0, 1, 1);
            vertex(buffer, position, ix1, iy, 0, 1, 0);
        });
    }

    private static void rect(VertexConsumer buffer, Matrix4f position, float x0, float y0, float x1, float y1, float z, int color, int light) {
        int a = color >>> 24;
        int r = color >> 16 & 0xFF;
        int g = color >> 8 & 0xFF;
        int b = color & 0xFF;
        buffer.addVertex(position, x0, y0, z).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(position, x0, y1, z).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(position, x1, y1, z).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(position, x1, y0, z).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(position, x1, y0, z).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(position, x1, y1, z).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(position, x0, y1, z).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(position, x0, y0, z).setColor(r, g, b, a).setLight(light);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f position, float x, float y, float z, float u, float v) {
        buffer.addVertex(position, x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setLight(LightCoordsUtil.FULL_BRIGHT);
    }
}
