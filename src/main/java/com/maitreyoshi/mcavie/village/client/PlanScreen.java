package com.maitreyoshi.mcavie.village.client;

import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.tree.client.TreeTexts;
import com.maitreyoshi.mcavie.village.CivilRegistry;
import com.maitreyoshi.mcavie.village.Decree;
import com.maitreyoshi.mcavie.village.Prestige;
import com.maitreyoshi.mcavie.village.VillageConfig;
import com.maitreyoshi.mcavie.village.VillageDecrees;
import com.maitreyoshi.mcavie.village.VillageEconomy;
import com.maitreyoshi.mcavie.village.VillageNetwork;
import com.maitreyoshi.mcavie.village.VillageRights;
import com.maitreyoshi.mcavie.village.VillageState;
import com.maitreyoshi.mcavie.work.Job;
import com.maitreyoshi.mcavie.compat.client.ClientPlayNetworking;
import com.maitreyoshi.mcavie.compat.PacketByteBufs;
import net.conczin.mca.client.gui.BlueprintScreen;
import net.conczin.mca.client.gui.FamilyTreeScreen;
import net.conczin.mca.client.gui.widget.WidgetUtils;
import net.conczin.mca.network.Network;
import net.conczin.mca.network.c2s.GetVillageRequest;
import net.conczin.mca.network.c2s.RenameVillageMessage;
import net.conczin.mca.network.c2s.ReportBuildingMessage;
import net.conczin.mca.network.c2s.SaveVillageMessage;
import net.conczin.mca.resources.BuildingTypes;
import net.conczin.mca.resources.Rank;
import net.conczin.mca.resources.data.BuildingType;
import net.conczin.mca.resources.data.tasks.Task;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.RoomTypeResolver;
import net.conczin.mca.server.world.data.Village;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PlanScreen extends BlueprintScreen {
    private static final Identifier ICONS = Identifier.fromNamespaceAndPath("mca", "textures/buildings.png");

    private static final int WHITE = 0xffffffff;
    private static final int LABEL = 0xffcccccc;
    private static final int GRAY = 0xffaaaaaa;
    private static final int DIM = 0xff777777;
    private static final int GOLD = 0xffffd27f;
    private static final int GREEN = 0xff88ff88;
    private static final int RED = 0xffff6666;

    private static final int LINE = 11;
    private static final int HEADER = 20;
    private static final int SIDEBAR = 84;
    private static final int FOOTER = 13;
    private static final int PAD = 6;

    enum Page {
        MAP(0), PRESTIGE(0), CATALOG(0), VILLAGERS(0),
        RULES(1), TREASURY(1), DECREES(1), MARKET(1),
        REGISTRY(2), JUSTICE(2),
        TITLE(3);

        final int group;

        Page(int group) {
            this.group = group;
        }

        Component label() {
            return Component.translatable("gui.better_mca.plan.page." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static final String[] GROUPS = {"village", "manage", "civic", "me"};

    private Village village;
    private Rank rank;
    private int reputation;
    private boolean isVillage;
    private Set<String> completedTasks;
    private Map<Rank, List<Task>> tasks;
    private boolean loaded;
    static boolean nearbyFound;
    static String nearbyName = "";
    static int nearbyDistance;
    static int nearbyRange = 128;
    static boolean nearbyCanFound;
    private boolean requested;

    private Page page = Page.MAP;
    private boolean renaming;
    private String renameText;
    private EditBox renameField;
    private int scroll;
    private int scrollMax;

    private BuildingType selectedBuilding;
    private final Map<BuildingType, Button> catalogButtons = new java.util.HashMap<>();
    private int registryFilter = -1;
    private final Button[] registryButtons = new Button[4];
    private int marketPage;
    private int justicePage;
    private UUID hoveredVillager;

    private PlanMapClient.MapTexture terrain;
    private boolean mapRequested;
    private boolean mapStale;
    private long mapRequestedAt;
    private int layer = com.maitreyoshi.mcavie.village.TerrainMap.SURFACE;
    private long layerChangedAt = -1;
    private double viewX, viewZ;
    private float viewScale;
    private boolean viewSet;
    private boolean drawing;
    private boolean panned;
    private double pressX, pressY;
    private final List<int[]> drawRects = new ArrayList<>();
    private int[] dragStart;
    private int[] dragCurrent;
    private boolean panning;
    private Integer selectedId;
    private List<String> chooser;
    private String chooserDetected;
    private boolean chooserRetype;
    private boolean waiting;
    private long waitingSince;
    private int mapTries;
    private Component notice;
    private long noticeUntil;
    private Component mapMessage;
    private int mapMessageColor;

    private int fx, fy, fw, fh;
    private int cx, cy, cw, ch;

    public PlanScreen() {
        super();
    }

    @Override
    public void setVillage(Village village) {
        if (terrain != null && (village == null || terrain.villageId != village.getId())) {
            terrain.close();
            terrain = null;
            viewSet = false;
            mapRequested = false;
        }
        if (this.village != null && (village == null || village.getId() != this.village.getId())) {
            mapRequested = false;
            mapTries = 0;
            waiting = false;
            drawing = false;
            drawRects.clear();
            chooser = null;
            mapMessage = null;
        }
        this.village = village;
        this.loaded = true;
        if (terrain == null && village != null) {
            terrain = PlanMapClient.takeCached(village.getId(), layer);
        }
        if (selectedId != null && (village == null || !village.getBuildings().containsKey(selectedId))) {
            selectedId = null;
        }
        requestMap();
        if (minecraft != null) {
            rebuild();
        }
    }

    @Override
    public void setVillageData(Rank rank, int reputation, boolean isVillage, Set<String> completedTasks, Map<Rank, List<Task>> tasks) {
        this.rank = rank;
        this.reputation = reputation;
        this.isVillage = isVillage;
        this.completedTasks = completedTasks;
        this.tasks = tasks;
        if (minecraft != null) {
            rebuild();
        }
    }

    @Override
    public void init() {
        if (!requested) {
            requested = true;
            Network.sendToServer(new GetVillageRequest());
        }
        rebuild();
    }

    private boolean allowed(Rank required) {
        return rank != null && rank.isAtLeast(required);
    }

    private static Component locked(Rank required) {
        return Component.translatable("gui.better_mca.plan.locked", Component.translatable(required.getTranslationKey()));
    }

    private long today() {
        return minecraft != null && minecraft.level != null ? WorldCalendar.now(minecraft.level).dayIndex() : 0;
    }

    private void refreshVillage() {
        Network.sendToServer(new GetVillageRequest());
    }

    private void send(Identifier channel, int value) {
        if (village == null) {
            return;
        }
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeInt(village.getId());
        buf.writeInt(value);
        ClientPlayNetworking.send(channel, buf);
    }

    private void rebuild() {
        if (renameField != null) {
            renameText = renameField.getValue();
        }
        clearWidgets();
        renameField = null;
        catalogButtons.clear();
        java.util.Arrays.fill(registryButtons, null);

        fw = Math.min(width - 8, 500);
        fh = Math.min(height - 8, 300);
        fx = (width - fw) / 2;
        fy = (height - fh) / 2;
        cx = fx + SIDEBAR + PAD;
        cy = fy + HEADER + PAD;
        cw = fx + fw - PAD - cx;
        ch = fy + fh - FOOTER - 4 - cy;

        if (!loaded) {
            return;
        }
        if (village == null) {
            buildEmpty();
            return;
        }

        int nameWidth = font.width(villageName());
        Button rename = addRenderableWidget(Button.builder(Component.literal("✎"), b -> {
            renaming = true;
            renameText = village.getName();
            rebuild();
        }).bounds(fx + PAD + nameWidth + 4, fy + 3, 14, 14).tooltip(Tooltip.create(allowed(VillageRights.RENAME)
                ? Component.translatable("gui.blueprint.renameVillage") : locked(VillageRights.RENAME))).build());
        rename.active = allowed(VillageRights.RENAME);
        rename.visible = isVillage;
        addRenderableWidget(Button.builder(Component.literal("⟳"), b -> {
            Network.sendToServer(new ReportBuildingMessage(ReportBuildingMessage.Action.FULL_SCAN));
            refreshVillage();
        }).bounds(fx + fw - 20, fy + 3, 16, 14).tooltip(Tooltip.create(Component.translatable("gui.better_mca.plan.refresh"))).build());

        if (renaming) {
            buildRename();
            return;
        }
        switch (page) {
            case MAP -> buildMap();
            case CATALOG -> buildCatalog();
            case RULES -> buildRules();
            case TREASURY -> buildTreasury();
            case DECREES -> buildDecrees();
            case MARKET -> buildMarket();
            case REGISTRY -> buildRegistry();
            case JUSTICE -> buildJustice();
            default -> {
            }
        }
    }

    private Button button(Component label, Button.OnPress action, int x, int y, int w, int h, Rank required, Component tooltip) {
        boolean ok = required == null || allowed(required);
        Button.Builder builder = Button.builder(label, action).bounds(x, y, w, h);
        Component tip = ok ? tooltip : locked(required);
        if (tip != null) {
            builder.tooltip(Tooltip.create(tip));
        }
        Button button = addRenderableWidget(builder.build());
        button.active = ok;
        return button;
    }

    static void setNearby(boolean found, String name, int distance, int range, boolean canFound) {
        nearbyFound = found;
        nearbyName = name;
        nearbyDistance = distance;
        nearbyRange = range;
        nearbyCanFound = canFound;
        if (net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof PlanScreen screen && screen.loaded && screen.village == null) {
            screen.rebuild();
        }
    }

    private static Component outsideText() {
        if (!nearbyFound) {
            return Component.translatable("gui.better_mca.plan.outside");
        }
        return Component.translatable(nearbyCanFound ? "gui.better_mca.plan.outside.near" : "gui.better_mca.plan.outside.between", nearbyDistance, nearbyName);
    }

    public void notice(Component text) {
        notice = text;
        noticeUntil = System.currentTimeMillis() + 7000;
    }

    private void renderNotice(GuiGraphicsExtractor context) {
        if (notice == null || System.currentTimeMillis() > noticeUntil) {
            return;
        }
        int w = fw - 32;
        int h = font.split(notice, w).size() * BlueprintPanels.LINE + 8;
        int x = fx + 16;
        int y = fy + fh - h - 3;
        context.nextStratum();
        context.fill(x - 6, y, x + w + 6, y + h, 0xf8201808);
        context.outline(x - 6, y, w + 12, h, GOLD);
        BlueprintPanels.wrapped(context, font, notice, x, y + 5, w, WHITE);
    }

    private void buildEmpty() {
        int x = fx + fw / 2;
        int y = fy + fh / 2 + 10;
        Button extend = addRenderableWidget(Button.builder(nearbyFound
                        ? Component.translatable("gui.better_mca.plan.extend", nearbyName)
                        : Component.translatable("gui.better_mca.plan.extend_none"), b -> openZone(true))
                .bounds(x - 132, y, 130, 20)
                .tooltip(Tooltip.create(nearbyFound
                        ? Component.translatable("gui.better_mca.plan.extend.tooltip", nearbyDistance)
                        : Component.translatable("gui.better_mca.plan.extend.none", nearbyRange)))
                .build());
        extend.active = nearbyFound;
        Button found = addRenderableWidget(Button.builder(Component.translatable("gui.better_mca.plan.found"), b -> openZone(false))
                .bounds(x + 2, y, 130, 20)
                .tooltip(Tooltip.create(Component.translatable(nearbyCanFound ? "gui.better_mca.plan.found.tooltip" : "gui.better_mca.plan.found.near")))
                .build());
        found.active = nearbyCanFound;
    }

    private void openZone(boolean extend) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeBoolean(extend);
        ClientPlayNetworking.send(VillageNetwork.PLAN_ZONE, buf);
        loaded = false;
        page = Page.MAP;
        rebuild();
    }

    private void buildRename() {
        int w = Math.min(200, cw);
        renameField = addRenderableWidget(new EditBox(font, cx, cy + 14, w, 18, Component.translatable("gui.blueprint.renameVillage")));
        renameField.setMaxLength(32);
        renameField.setValue(renameText == null ? village.getName() : renameText);
        setInitialFocus(renameField);
        addRenderableWidget(Button.builder(Component.translatable("gui.blueprint.cancel"), b -> {
            renaming = false;
            renameText = null;
            rebuild();
        }).bounds(cx, cy + 38, w / 2 - 2, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.blueprint.rename"), b -> {
            Network.sendToServer(new RenameVillageMessage(village.getId(), renameField.getValue()));
            renaming = false;
            renameText = null;
            refreshVillage();
            rebuild();
        }).bounds(cx + w / 2 + 2, cy + 38, w / 2 - 2, 18).build());
    }

    private int mapSize() {
        return Math.max(60, Math.min(ch, cw - 112));
    }

    private boolean terrainMode() {
        return terrain != null && VillageConfig.get().terrainMap;
    }

    private boolean mapPending() {
        return terrain == null && mapRequested && VillageConfig.get().terrainMap && System.currentTimeMillis() - mapRequestedAt < 3000;
    }

    private void requestMap() {
        if (village == null || !VillageConfig.get().terrainMap || (mapRequested && !mapStale) || !ClientPlayNetworking.canSend(VillageNetwork.MAP_REQUEST)) {
            return;
        }
        mapRequested = true;
        mapRequestedAt = System.currentTimeMillis();
        mapStale = false;
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeInt(village.getId());
        buf.writeInt(layer);
        ClientPlayNetworking.send(VillageNetwork.MAP_REQUEST, buf);
    }

    @Override
    public void tick() {
        super.tick();
        if (terrain == null && mapRequested && mapRequestedAt > 0 && !mapPending()) {
            if (++mapTries < 3) {
                mapRequested = false;
                requestMap();
            } else {
                mapRequestedAt = 0;
                notice(Component.translatable("msg.better_mca.map.no_map"));
            }
            rebuild();
        }
        if (waiting && System.currentTimeMillis() - waitingSince > 15000) {
            waiting = false;
            mapMessage = Component.translatable("msg.better_mca.map.no_answer");
            mapMessageColor = RED;
            rebuild();
        }
        if (layerChangedAt >= 0 && System.currentTimeMillis() - layerChangedAt > 350) {
            layerChangedAt = -1;
            mapStale = true;
            requestMap();
        }
    }

    private void changeLayer(int delta) {
        int surface = com.maitreyoshi.mcavie.village.TerrainMap.SURFACE;
        if (delta == 0) {
            layer = surface;
        } else {
            int base = layer != surface ? layer : minecraft != null && minecraft.player != null ? minecraft.player.getBlockY() - (delta < 0 ? 0 : delta) : 64;
            int bottom = minecraft != null && minecraft.level != null ? minecraft.level.getMinY() + 1 : -63;
            int top = minecraft != null && minecraft.level != null ? minecraft.level.getMaxY() - 1 : 319;
            layer = Math.max(bottom, Math.min(top, base + delta));
        }
        layerChangedAt = System.currentTimeMillis();
        rebuild();
    }

    private void buildLayer(int x, int y, int w) {
        Component tooltip = Component.translatable("gui.better_mca.map.layer.tooltip");
        button(Component.literal("▼"), b -> changeLayer(-(net.minecraft.client.Minecraft.getInstance().hasShiftDown() ? 5 : 1)), x, y, 20, 18, null, tooltip);
        Component label = layer == com.maitreyoshi.mcavie.village.TerrainMap.SURFACE ? Component.translatable("gui.better_mca.map.layer.surface")
                : Component.translatable("gui.better_mca.map.layer", layer);
        Button center = button(label, b -> changeLayer(0), x + 22, y, w - 44, 18, null, tooltip);
        center.active = layer != com.maitreyoshi.mcavie.village.TerrainMap.SURFACE;
        button(Component.literal("▲"), b -> changeLayer(net.minecraft.client.Minecraft.getInstance().hasShiftDown() ? 5 : 1), x + w - 20, y, 20, 18, null, tooltip);
    }

    void receiveMap(PlanMapClient.MapTexture map) {
        if (village == null || map.villageId != village.getId()) {
            map.close();
            return;
        }
        if (terrain != null) {
            terrain.close();
        }
        terrain = map;
        mapTries = 0;
        if (minecraft != null) {
            rebuild();
        }
    }

    void receiveDraw(boolean ok, boolean committed, String message, String detected, List<String> types) {
        waiting = false;
        if (!ok) {
            mapMessage = Component.translatable(message);
            mapMessageColor = RED;
        } else if (committed) {
            drawing = false;
            drawRects.clear();
            mapMessage = Component.translatable(message);
            mapMessageColor = 0xff7fff7f;
            mapStale = true;
            requestMap();
        } else {
            mapMessage = null;
            chooser = types;
            chooserDetected = detected;
            chooserRetype = false;
        }
        rebuild();
    }

    @Override
    public void removed() {
        if (terrain != null) {
            PlanMapClient.keepCached(terrain);
            terrain = null;
        }
        super.removed();
    }

    private void buildMap() {
        int x = cx + mapSize() + 8;
        int w = cx + cw - x;
        int y = cy;
        if (mapPending()) {
            return;
        }
        if (terrainMode()) {
            if (chooser != null) {
                buildChooser();
                return;
            }
            drawing = !drawRects.isEmpty();
            buildLayer(x, cy + (drawing ? 20 : 40), w);
            if (drawing) {
                Button ok = button(Component.translatable("gui.better_mca.map.validate"), b -> sendDraw(false, ""), x, y, w, 18, null,
                        Component.translatable("gui.better_mca.map.validate.tooltip"));
                ok.active = !waiting;
                return;
            }
            Building selected = selectedBuilding();
            if (selected != null) {
                int by = cy + ch - 38;
                Button retype = button(Component.translatable("gui.better_mca.map.retype"), b -> openRetype(), x, by, w, 18, null, null);
                if (selected.getBuildingType().grouped()) {
                    retype.active = false;
                }
                button(Component.translatable("gui.better_mca.map.remove"), b -> sendEdit(selected.getId(), true, ""), x, by + 20, w, 18,
                        null, Component.translatable("gui.better_mca.map.remove.tooltip"));
            }
        }
        boolean terrain = terrainMode();
        button(Component.translatable("gui.blueprint.removeBuilding"), b -> report(ReportBuildingMessage.Action.REMOVE), x, y, w, 18, null,
                Component.translatable("gui.better_mca.plan.remove.tooltip"));
        y -= 20;
        if (!terrain) {
            button(Component.translatable(village.isAutoScan() ? "gui.better_mca.plan.autoscan.on" : "gui.better_mca.plan.autoscan.off"),
                    b -> report(ReportBuildingMessage.Action.AUTO_SCAN), x, y + 40, w, 18, null, Component.translatable("gui.blueprint.autoScan.tooltip"));
            y += 20;
        }
        button(Component.translatable("gui.blueprint.restrictAccess"), b -> {
            Network.sendToServer(new ReportBuildingMessage(ReportBuildingMessage.Action.FORCE_TYPE, "blocked"));
            refreshVillage();
        }, x, y + 40, w, 18, null, Component.translatable("gui.blueprint.restrictAccess.tooltip"));
    }

    private void report(ReportBuildingMessage.Action action) {
        Network.sendToServer(new ReportBuildingMessage(action));
        refreshVillage();
    }

    private void buildCatalog() {
        int i = 0;
        for (BuildingType bt : BuildingTypes.getInstance()) {
            if (!bt.visible()) {
                continue;
            }
            int x = cx + (i % 5) * 21;
            int y = cy + (i / 5) * 21;
            if (y + 20 > cy + ch) {
                break;
            }
            net.conczin.mca.client.gui.widget.LegacyImageButton widget = new net.conczin.mca.client.gui.widget.LegacyImageButton(x, y, 20, 20, bt.iconU(), bt.iconV() + 20, 20, ICONS, 256, 256, b -> {
                selectedBuilding = bt;
                scroll = 0;
            }, Component.translatable("buildingType." + bt.name()));
            widget.setTooltip(Tooltip.create(Component.translatable("buildingType." + bt.name())));
            catalogButtons.put(bt, addRenderableWidget(widget));
            i++;
        }
    }

    private void buildRules() {
        int right = cx + cw;
        Rank[] required = rulesRequired();
        for (int i = 0; i < 3; i++) {
            int y = cy + i * rulesRow() - 4;
            int row = i;
            Component tip = row < 3 ? Component.translatable("gui.better_mca.plan.rules.step") : null;
            button(Component.literal("-"), b -> changeRule(row, -1), right - 76, y, 18, 16, required[i], tip);
            button(Component.literal("+"), b -> changeRule(row, 1), right - 18, y, 18, 16, required[i], tip);
        }
    }

    private int rulesRow() {
        return Math.max(40, Math.min(48, ch / 4));
    }

    private static Rank[] rulesRequired() {
        return new Rank[]{VillageRights.SET_TAXES, VillageRights.SET_BIRTHS, VillageRights.SET_MARRIAGES, VillageRights.SET_TAXES};
    }

    private int[] ruleValues() {
        return new int[]{Math.round(village.getTaxes() * 100), Math.round(village.getPopulationThreshold() * 100),
                Math.round(village.getMarriageThreshold() * 100), VillageState.of(village).natureShare};
    }

    private void changeRule(int row, int direction) {
        if (row == 3) {
            send(VillageNetwork.NATURE, direction);
            return;
        }
        int step = net.minecraft.client.Minecraft.getInstance().hasShiftDown() ? 1 : 5;
        int value = ruleValues()[row] + direction * step;
        if (row == 0) {
            int max = Math.round(VillageRights.maxTaxes(VillageState.of(village).rank) * 100);
            village.setTaxes(Math.max(0, Math.min(max, value)) / 100f);
        } else if (row == 1) {
            village.setPopulationThreshold(Math.max(0, Math.min(100, value)) / 100f);
        } else {
            village.setMarriageThreshold(Math.max(0, Math.min(100, value)) / 100f);
        }
        SaveVillageMessage.Field field = row == 0 ? SaveVillageMessage.Field.TAXES : row == 1 ? SaveVillageMessage.Field.POPULATION : SaveVillageMessage.Field.MARRIAGE;
        Network.sendToServer(new SaveVillageMessage(village.getId(), field, field.get(village)));
        refreshVillage();
    }

    private boolean treasuryActions() {
        VillageState state = VillageState.of(village);
        return allowed(VillageRights.VIEW_TREASURY) && state.economyActive;
    }

    private void buildTreasury() {
        if (!treasuryActions()) {
            return;
        }
        int labelW = 50;
        int y = cy + ch - 38;
        int x = cx + labelW;
        boolean nothing = VillageEconomy.availableShare(VillageState.of(village)) <= 0;
        Component empty = nothing ? withdrawNone() : null;
        Button[] withdraws = {
                button(Component.literal("1"), b -> withdraw(1), x, y, 30, 18, VillageRights.WITHDRAW, empty),
                button(Component.literal("10"), b -> withdraw(10), x + 32, y, 30, 18, VillageRights.WITHDRAW, empty),
                button(Component.translatable("gui.better_mca.treasury.all"), b -> withdraw((int) Math.min(Integer.MAX_VALUE,
                        VillageEconomy.availableShare(VillageState.of(village)))), x + 64, y, 44, 18, VillageRights.WITHDRAW, empty)};
        if (nothing) {
            for (Button w : withdraws) {
                w.active = false;
            }
        }
        y += 20;
        button(Component.literal("1"), b -> send(VillageNetwork.DEPOSIT, 1), x, y, 30, 18, VillageRights.DEPOSIT, null);
        button(Component.literal("10"), b -> send(VillageNetwork.DEPOSIT, 10), x + 32, y, 30, 18, VillageRights.DEPOSIT, null);
        button(Component.translatable("gui.better_mca.treasury.all"), b -> send(VillageNetwork.DEPOSIT, 64 * 36), x + 64, y, 44, 18, VillageRights.DEPOSIT,
                Component.translatable("gui.better_mca.plan.deposit_all"));
    }

    private static Component withdrawNone() {
        return Component.translatable("gui.better_mca.plan.withdraw_none");
    }

    private void withdraw(int amount) {
        if (amount > 0) {
            send(VillageNetwork.WITHDRAW, amount);
        }
    }

    private int decreeButtonWidth() {
        return Math.min(140, cw / 2 - 4);
    }

    private void buildDecrees() {
        long today = today();
        VillageState state = VillageState.of(village);
        int y = cy;
        for (Decree decree : Decree.values()) {
            MutableComponent reason = VillageDecrees.unavailable(village, decree, today);
            boolean active = state.activeDecrees.contains(decree);
            Component label = decree.kind == Decree.Kind.TOGGLE && active ? Component.translatable("gui.better_mca.decree.stop", decree.getName()) : decree.getName();
            Button b = button(label, w -> launch(decree), cx, y, decreeButtonWidth(), 19, VillageRights.DECREES, decree.getDescription());
            if (reason != null) {
                b.active = false;
            }
            y += 21;
        }
    }

    private void launch(Decree decree) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeInt(village.getId());
        buf.writeInt(decree.ordinal());
        ClientPlayNetworking.send(VillageNetwork.DECREE, buf);
    }

    private int marketPerPage() {
        return Math.max(2, (ch - 36 - 22) / 20 * 2);
    }

    private void buildMarket() {
        VillageState state = VillageState.of(village);
        if (!com.maitreyoshi.mcavie.village.VillageMarket.AUTOMATIC_TRADE) {
            if (state.orders.stream().anyMatch(o -> o.ready)) {
                collectButton(state);
            }
            return;
        }
        List<String> products = BlueprintPanels.marketProducts();
        int perPage = marketPerPage();
        int pages = Math.max(1, (products.size() + perPage - 1) / perPage);
        marketPage = Math.max(0, Math.min(pages - 1, marketPage));
        int colW = (cw - 4) / 2;
        Component inactive = marketInactiveReason(state);
        for (int i = 0; i < perPage; i++) {
            int index = marketPage * perPage + i;
            if (index >= products.size()) {
                break;
            }
            String item = products.get(index);
            int x = cx + (i % 2) * (colW + 4);
            int y = cy + 36 + (i / 2) * 20;
            Button b = addRenderableWidget(Button.builder(BlueprintPanels.productLabel(item), w -> order(item))
                    .bounds(x, y, colW, 18)
                    .tooltip(Tooltip.create(state.marketActive ? BlueprintPanels.productTooltip(state, item) : inactive)).build());
            b.active = state.marketActive;
        }
        int y = cy + ch - 18;
        Button prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            marketPage--;
            rebuild();
        }).bounds(cx, y, 18, 18).build());
        prev.active = marketPage > 0;
        Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            marketPage++;
            rebuild();
        }).bounds(cx + 52, y, 18, 18).build());
        next.active = marketPage < pages - 1;
        collectButton(state);
    }

    private void collectButton(VillageState state) {
        int y = cy + ch - 18;
        Button collect = addRenderableWidget(Button.builder(Component.translatable("gui.better_mca.market.collect"), b -> {
            FriendlyByteBuf buf = PacketByteBufs.create();
            buf.writeInt(village.getId());
            ClientPlayNetworking.send(VillageNetwork.COLLECT, buf);
        }).bounds(cx + cw - 80, y, 80, 18).tooltip(Tooltip.create(Component.translatable("gui.better_mca.plan.collect.tooltip"))).build());
        collect.active = minecraft != null && minecraft.player != null
                && state.orders.stream().anyMatch(o -> o.ready && o.player.equals(minecraft.player.getUUID()));
    }

    private int marketPages() {
        return Math.max(1, (BlueprintPanels.marketProducts().size() + marketPerPage() - 1) / marketPerPage());
    }

    private void order(String item) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeInt(village.getId());
        buf.writeUtf(item, 128);
        buf.writeInt(net.minecraft.client.Minecraft.getInstance().hasShiftDown() ? 5 : 1);
        ClientPlayNetworking.send(VillageNetwork.ORDER, buf);
    }

    private void buildRegistry() {
        int w = (cw - 6) / 4;
        for (int i = -1; i < 3; i++) {
            int filter = i;
            Button b = addRenderableWidget(Button.builder(Component.translatable("gui.better_mca.registry.filter." + (filter + 1)), w2 -> {
                registryFilter = filter;
                scroll = 0;
                rebuild();
            }).bounds(cx + (i + 1) * (w + 2), cy, w, 16).build());
            registryButtons[i + 1] = b;
        }
    }

    private int justiceRows() {
        return Math.max(1, Math.min(4, (ch - 36 - 44) / 22));
    }

    private void buildJustice() {
        VillageState state = VillageState.of(village);
        int rows = justiceRows();
        int pages = Math.max(1, (state.cases.size() + rows - 1) / rows);
        justicePage = Math.max(0, Math.min(pages - 1, justicePage));
        int y = cy + 36;
        Component noPrison = Component.translatable("gui.better_mca.plan.justice.no_prison");
        for (int i = 0; i < rows; i++) {
            int index = justicePage * rows + i;
            if (index >= state.cases.size()) {
                break;
            }
            UUID suspect = state.cases.get(index).suspect;
            Button prison = button(Component.translatable("gui.better_mca.justice.prison"), b -> judge(suspect, 0), cx + cw - 92, y, 45, 18,
                    VillageRights.JUSTICE, state.prisonActive ? null : noPrison);
            if (!state.prisonActive) {
                prison.active = false;
            }
            button(Component.translatable("gui.better_mca.justice.pardon"), b -> judge(suspect, 1), cx + cw - 45, y, 45, 18, VillageRights.JUSTICE, null);
            y += 22;
        }
        if (pages > 1) {
            int py = cy + 22;
            Button prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                justicePage--;
                rebuild();
            }).bounds(cx + cw - 38, py, 18, 12).build());
            prev.active = justicePage > 0;
            Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                justicePage++;
                rebuild();
            }).bounds(cx + cw - 18, py, 18, 12).build());
            next.active = justicePage < pages - 1;
        }
    }

    private void judge(UUID suspect, int verdict) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeInt(village.getId());
        buf.writeUUID(suspect);
        buf.writeInt(verdict);
        ClientPlayNetworking.send(VillageNetwork.JUDGE, buf);
    }

    private Component villageName() {
        if (village == null) {
            return Component.empty();
        }
        return isVillage ? Component.literal(village.getName()) : Component.translatable("gui.blueprint.settlement");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        context.fill(fx, fy, fx + fw, fy + fh, 0xe0101014);
        context.outline(fx, fy, fw, fh, 0x60ffffff);

        Component footer = null;
        if (!loaded) {
            context.centeredText(font, Component.translatable("gui.better_mca.plan.waiting"), fx + fw / 2, fy + fh / 2 - 4, GRAY);
        } else if (village == null) {
            BlueprintPanels.wrapped(context, font, outsideText(), fx + 20, fy + fh / 2 - 30, fw - 40, WHITE);
        } else {
            renderHeader(context);
            renderSidebar(context, mouseX, mouseY);
            hoveredVillager = null;
            if (renaming) {
                context.text(font, Component.translatable("gui.blueprint.renameVillage"), cx, cy, WHITE);
            } else {
                footer = renderPage(context, mouseX, mouseY);
            }
        }

        for (GuiEventListener child : children()) {
            if (child instanceof Renderable drawable) {
                drawable.extractRenderState(context, mouseX, mouseY, delta);
            }
        }
        if (village != null && !renaming) {
            renderOverlays(context, mouseX, mouseY);
        }
        if (footer != null) {
            renderFooter(context, footer, mouseX, mouseY);
        }
        renderNotice(context);
    }

    private void renderHeader(GuiGraphicsExtractor context) {
        context.fill(fx + 1, fy + 1, fx + fw - 1, fy + HEADER, 0x40ffffff);
        Component name = villageName();
        context.text(font, name, fx + PAD, fy + 6, WHITE);
        VillageState state = VillageState.of(village);
        Component title = rank == null ? Component.literal("?") : Component.translatable(rank.getTranslationKey());
        Component info = Component.translatable("gui.better_mca.plan.header",
                state.rank.getName().copy().withStyle(ChatFormatting.GOLD),
                title.copy().withStyle(ChatFormatting.GOLD),
                Component.literal(String.valueOf(reputation)).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY);
        int left = fx + PAD + font.width(name) + (isVillage ? 24 : 8);
        int right = fx + fw - 26;
        int available = right - left;
        if (available > 20) {
            FormattedCharSequence line = Language.getInstance().getVisualOrder(font.substrByWidth(info, available));
            context.text(font, line, right - font.width(line), fy + 6, GRAY);
        }
    }

    private int tabY(Page target) {
        int y = fy + HEADER + 4;
        int group = -1;
        for (Page p : Page.values()) {
            if (p.group != group) {
                group = p.group;
                y += 11;
            }
            if (p == target) {
                return y;
            }
            y += 12;
        }
        return y;
    }

    private boolean tabLocked(Page p) {
        return p == Page.TREASURY && !allowed(VillageRights.VIEW_TREASURY);
    }

    private void renderSidebar(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        context.fill(fx + 1, fy + HEADER, fx + SIDEBAR, fy + fh - 1, 0x30000000);
        context.fill(fx + SIDEBAR, fy + HEADER, fx + SIDEBAR + 1, fy + fh - 1, 0x40ffffff);
        int group = -1;
        for (Page p : Page.values()) {
            int y = tabY(p);
            if (p.group != group) {
                group = p.group;
                context.text(font, Component.translatable("gui.better_mca.plan.group." + GROUPS[group]), fx + 5, y - 10, DIM);
            }
            boolean selected = p == page && !renaming;
            boolean hover = mouseX >= fx + 2 && mouseX < fx + SIDEBAR - 1 && mouseY >= y - 2 && mouseY < y + 10;
            if (selected) {
                context.fill(fx + 2, y - 2, fx + SIDEBAR - 1, y + 10, 0x60ffd27f);
                context.fill(fx + 2, y - 2, fx + 4, y + 10, GOLD);
            } else if (hover) {
                context.fill(fx + 2, y - 2, fx + SIDEBAR - 1, y + 10, 0x30ffffff);
            }
            int color = selected ? WHITE : tabLocked(p) ? DIM : LABEL;
            context.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(p.label(), SIDEBAR - 16)), fx + 10, y, color);
        }
    }

    private Page tabAt(double mouseX, double mouseY) {
        if (village == null || mouseX < fx + 2 || mouseX >= fx + SIDEBAR - 1) {
            return null;
        }
        for (Page p : Page.values()) {
            int y = tabY(p);
            if (mouseY >= y - 2 && mouseY < y + 10) {
                return p;
            }
        }
        return null;
    }

    private void renderFooter(GuiGraphicsExtractor context, Component footer, int mouseX, int mouseY) {
        int color = GRAY;
        int y = fy + fh - FOOTER + 1;
        context.fill(cx - 2, y - 3, cx + cw + 2, y - 2, 0x30ffffff);
        boolean trimmed = font.width(footer) > cw;
        context.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(footer, cw)), cx, y, color);
        if (trimmed && mouseX >= cx && mouseX < cx + cw && mouseY >= y - 1 && mouseY < y + 10) {
            context.setTooltipForNextFrame(font, font.split(footer, 220), mouseX, mouseY);
        }
    }

    private int beginScroll(GuiGraphicsExtractor context, int top) {
        context.enableScissor(cx - 1, top, cx + cw + 1, cy + ch);
        return top - scroll;
    }

    private void endScroll(GuiGraphicsExtractor context, int top, int startY, int endY) {
        context.disableScissor();
        int area = cy + ch - top;
        int content = endY - startY;
        scrollMax = Math.max(0, content - area);
        scroll = Math.max(0, Math.min(scroll, scrollMax));
        if (scrollMax > 0) {
            int barH = Math.max(10, area * area / content);
            int barY = top + (area - barH) * scroll / scrollMax;
            context.fill(cx + cw - 2, top, cx + cw, top + area, 0x30ffffff);
            context.fill(cx + cw - 2, barY, cx + cw, barY + barH, 0xa0ffffff);
        }
    }

    private Component renderPage(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        return switch (page) {
            case MAP -> renderMap(context, mouseX, mouseY);
            case PRESTIGE -> {
                int y = beginScroll(context, cy);
                int end = BlueprintPanels.renderRank(context, font, village, cx, y, cw - 6);
                endScroll(context, cy, y, end);
                yield scrollMax > 0 ? Component.translatable("gui.better_mca.plan.hint.scroll") : Component.translatable("gui.better_mca.plan.hint.prestige");
            }
            case CATALOG -> renderCatalog(context);
            case VILLAGERS -> renderVillagers(context, mouseX, mouseY);
            case RULES -> renderRules(context);
            case TREASURY -> renderTreasury(context);
            case DECREES -> renderDecrees(context);
            case MARKET -> renderMarket(context);
            case REGISTRY -> renderRegistry(context, mouseX, mouseY);
            case JUSTICE -> renderJustice(context);
            case TITLE -> {
                int y = beginScroll(context, cy);
                int end = BlueprintPanels.renderPersonal(context, font, rank, reputation,
                        tasks == null || rank == null ? null : tasks.get(rank.promote()), completedTasks, cx, y, cw - 6);
                endScroll(context, cy, y, end);
                yield Component.translatable("gui.better_mca.plan.hint.title");
            }
        };
    }

    private void renderOverlays(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        if (page == Page.CATALOG && selectedBuilding != null) {
            Button b = catalogButtons.get(selectedBuilding);
            if (b != null) {
                context.outline(b.getX() - 1, b.getY() - 1, b.getWidth() + 2, b.getHeight() + 2, GOLD);
            }
        }
        if (page == Page.REGISTRY) {
            Button b = registryButtons[registryFilter + 1];
            if (b != null) {
                context.outline(b.getX() - 1, b.getY() - 1, b.getWidth() + 2, b.getHeight() + 2, GOLD);
            }
        }
        if (page == Page.MAP) {
            if (chooser != null) {
                for (Button b : catalogButtons.values()) {
                    context.outline(b.getX() - 1, b.getY() - 1, b.getWidth() + 2, b.getHeight() + 2, GOLD);
                }
            }
            renderMapTooltips(context, mouseX, mouseY);
        }
    }

    private Building selectedBuilding() {
        return selectedId == null || village == null ? null : village.getBuildings().get(selectedId);
    }

    private void stopDrawing() {
        drawing = false;
        drawRects.clear();
        dragStart = null;
        dragCurrent = null;
        rebuild();
    }

    private void sendDraw(boolean commit, String type) {
        if (village == null || drawRects.isEmpty()) {
            return;
        }
        waiting = true;
        waitingSince = System.currentTimeMillis();
        mapMessage = Component.translatable("gui.better_mca.map.scanning");
        mapMessageColor = GRAY;
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeInt(village.getId());
        buf.writeBoolean(commit);
        buf.writeUtf(type, 64);
        buf.writeVarInt(drawRects.size());
        for (int[] r : drawRects) {
            for (int v : r) {
                buf.writeInt(v);
            }
        }
        buf.writeInt(terrain != null ? terrain.layer : layer);
        ClientPlayNetworking.send(VillageNetwork.MAP_DRAW, buf);
        rebuild();
    }

    private void sendEdit(int buildingId, boolean remove, String type) {
        if (village == null) {
            return;
        }
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeInt(village.getId());
        buf.writeInt(buildingId);
        buf.writeBoolean(remove);
        buf.writeUtf(type, 64);
        ClientPlayNetworking.send(VillageNetwork.MAP_EDIT, buf);
        if (remove) {
            selectedId = null;
            mapStale = true;
        }
        rebuild();
    }

    private void openRetype() {
        Building selected = selectedBuilding();
        if (selected == null) {
            return;
        }
        List<String> types = new ArrayList<>();
        for (BuildingType bt : BuildingTypes.getInstance()) {
            if (!bt.grouped() && Prestige.hasRequiredBlocks(bt, selected)) {
                types.add(bt.name());
            }
        }
        types.add(selected.getType());
        chooser = types;
        chooserDetected = selected.getType();
        chooserRetype = true;
        rebuild();
    }

    private List<BuildingType> chooserTypes() {
        List<BuildingType> out = new ArrayList<>();
        BuildingType house = BuildingTypes.getInstance().getBuildingType("house");
        if (house != null) {
            out.add(house);
        }
        for (BuildingType bt : BuildingTypes.getInstance()) {
            if (bt.visible() && !bt.grouped() && !bt.name().equals("house") && !bt.name().equals("big_house")) {
                out.add(bt);
            }
        }
        return out;
    }

    private boolean chooserAllowed(String type) {
        return chooser.contains(type) || type.equals("house") && chooser.contains("big_house");
    }

    private boolean chooserCurrent(String type) {
        return type.equals(chooserDetected) || type.equals("house") && "big_house".equals(chooserDetected);
    }

    private int[] chooserBox() {
        int size = mapSize();
        int count = chooserTypes().size();
        int cols = count > 24 ? 3 : count > 10 ? 2 : 1;
        int rows = (count + cols - 1) / cols;
        int w = Math.min(size - 16, cols * 120);
        int h = 22 + rows * 18 + 24;
        int x = cx + (size - w) / 2;
        int y = cy + Math.max(4, (size - h) / 2);
        return new int[]{x, y, w, h, cols};
    }

    private void buildChooser() {
        int[] box = chooserBox();
        int cols = box[4];
        int colW = (box[2] - 8 - (cols - 1) * 4) / cols;
        List<BuildingType> types = chooserTypes();
        for (int i = 0; i < types.size(); i++) {
            BuildingType bt = types.get(i);
            String type = bt.name();
            int bx = box[0] + 4 + (i % cols) * (colW + 4);
            int by = box[1] + 20 + (i / cols) * 18;
            boolean allowed = chooserAllowed(type);
            Button.Builder builder = Button.builder(Component.translatable("buildingType." + type), w -> {
                chooser = null;
                if (chooserRetype) {
                    Building selected = selectedBuilding();
                    if (selected != null && !chooserCurrent(type)) {
                        sendEdit(selected.getId(), false, type);
                    } else {
                        rebuild();
                    }
                } else {
                    sendDraw(true, type);
                }
            }).bounds(bx, by, colW, 16);
            if (!allowed) {
                builder.tooltip(Tooltip.create(missingBlocks(bt)));
            }
            Button b = addRenderableWidget(builder.build());
            b.active = allowed;
            if (chooserCurrent(type)) {
                catalogButtons.put(bt, b);
            }
        }
        button(Component.translatable("gui.blueprint.cancel"), w -> {
            chooser = null;
            rebuild();
        }, box[0] + box[2] / 2 - 40, box[1] + box[3] - 20, 80, 16, null, null);
    }

    private Component missingBlocks(BuildingType bt) {
        MutableComponent text = Component.translatable("gui.better_mca.map.missing");
        for (Map.Entry<Identifier, Integer> e : bt.getGroups().entrySet()) {
            text.append(Component.literal("\n" + e.getValue() + " x ")).append(blockName(e.getKey()));
        }
        return text;
    }

    private float fitScale() {
        int half = mapSize() / 2;
        return Math.min((float) half / (village.getBox().getMaxBlockCount() + 3) * 2, 2.0f);
    }

    private void ensureView() {
        if (!viewSet && village != null) {
            viewX = village.getCenter().getX();
            viewZ = village.getCenter().getZ();
            viewScale = Math.max(0.5f, fitScale());
            viewSet = true;
        }
    }

    private boolean inMap(double mouseX, double mouseY) {
        int size = mapSize();
        return mouseX >= cx && mouseX < cx + size && mouseY >= cy && mouseY < cy + size;
    }

    private double worldX(double mouseX) {
        return (mouseX - (cx + mapSize() / 2.0)) / viewScale + viewX;
    }

    private double worldZ(double mouseY) {
        return (mouseY - (cy + mapSize() / 2.0)) / viewScale + viewZ;
    }

    private int screenX(double wx) {
        return (int) Math.floor(cx + mapSize() / 2.0 + (wx - viewX) * viewScale);
    }

    private int screenY(double wz) {
        return (int) Math.floor(cy + mapSize() / 2.0 + (wz - viewZ) * viewScale);
    }

    private static int[] dragRect(int[] a, int[] b) {
        return new int[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1])};
    }

    private void shape(GuiGraphicsExtractor c, int[] flat, int fill, int border) {
        java.util.Set<Long> cells = new java.util.HashSet<>();
        for (long[] cell : com.maitreyoshi.mcavie.village.BuildingShape.cells(flat)) {
            cells.add(com.maitreyoshi.mcavie.village.BuildingShape.key((int) cell[0], (int) cell[1]));
        }
        for (long[] cell : com.maitreyoshi.mcavie.village.BuildingShape.cells(flat)) {
            int x = (int) cell[0];
            int z = (int) cell[1];
            int sx0 = screenX(x), sy0 = screenY(z), sx1 = screenX(x + 1), sy1 = screenY(z + 1);
            c.fill(sx0, sy0, sx1, sy1, fill);
            if (!cells.contains(com.maitreyoshi.mcavie.village.BuildingShape.key(x - 1, z))) {
                c.fill(sx0, sy0, sx0 + 1, sy1, border);
            }
            if (!cells.contains(com.maitreyoshi.mcavie.village.BuildingShape.key(x + 1, z))) {
                c.fill(sx1 - 1, sy0, sx1, sy1, border);
            }
            if (!cells.contains(com.maitreyoshi.mcavie.village.BuildingShape.key(x, z - 1))) {
                c.fill(sx0, sy0, sx1, sy0 + 1, border);
            }
            if (!cells.contains(com.maitreyoshi.mcavie.village.BuildingShape.key(x, z + 1))) {
                c.fill(sx0, sy1 - 1, sx1, sy1, border);
            }
        }
    }

    private Component renderTerrain(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        ensureView();
        int size = mapSize();
        int half = size / 2;
        context.fill(cx, cy, cx + size, cy + size, 0xff2a2a2a);
        context.enableScissor(cx, cy, cx + size, cy + size);
        var matrices = context.pose();
        matrices.pushMatrix();
        matrices.translate(cx + half, cy + half);
        matrices.scale(viewScale, viewScale);
        matrices.translate((float) -viewX, (float) -viewZ);
        context.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, terrain.id, terrain.originX, terrain.originZ, 0, 0, terrain.size, terrain.size, terrain.size, terrain.size);
        matrices.popMatrix();
        for (Building building : village.getBuildings().values()) {
            BuildingType bt = building.getBuildingType();
            if (!building.isComplete() || bt.isIcon()) {
                continue;
            }
            boolean selected = selectedId != null && selectedId == building.getId();
            int[] shape = com.maitreyoshi.mcavie.village.BuildingShape.of(building);
            if (shape == null) {
                BlockPos p0 = building.getPos0();
                BlockPos p1 = building.getPos1();
                shape = new int[]{p0.getX(), p0.getZ(), p1.getX(), p1.getZ()};
            }
            int color = bt.getColor() & 0xffffff;
            shape(context, shape, (selected ? 0x90000000 : 0x50000000) | color, selected ? WHITE : 0xff000000 | color);
        }
        if (!drawRects.isEmpty()) {
            shape(context, com.maitreyoshi.mcavie.village.BuildingShape.flatten(drawRects), 0x6000ff00, 0xff40ff40);
        }
        if (dragStart != null && dragCurrent != null) {
            int[] r = dragRect(dragStart, dragCurrent);
            shape(context, r, 0x40ffffff, WHITE);
        }
        matrices.pushMatrix();
        matrices.translate(cx + half, cy + half);
        matrices.scale(viewScale, viewScale);
        matrices.translate((float) -viewX, (float) -viewZ);
        for (Building building : village.getBuildings().values()) {
            BuildingType bt = building.getBuildingType();
            if (!building.isComplete() || !(bt.isIcon() || bt.visible())) {
                continue;
            }
            BlockPos c = building.getCenter();
            net.conczin.mca.client.gui.widget.WidgetUtils.drawBuildingIcon(context, ICONS, c.getX(), c.getZ(), bt.iconU(), bt.iconV());
            if (bt.isIcon() && selectedId != null && selectedId == building.getId()) {
                WidgetUtils.drawRectangle(context, c.getX() - 4, c.getZ() - 4, c.getX() + 5, c.getZ() + 5, WHITE);
            }
        }
        if (minecraft != null && minecraft.player != null) {
            int px = (int) Math.floor(minecraft.player.getX());
            int pz = (int) Math.floor(minecraft.player.getZ());
            context.fill(px - 1, pz - 1, px + 2, pz + 2, 0xffff00ff);
        }
        matrices.popMatrix();
        context.disableScissor();
        context.outline(cx - 1, cy - 1, size + 2, size + 2, 0x60ffffff);

        if (chooser != null) {
            int[] box = chooserBox();
            context.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], 0xf0101014);
            context.outline(box[0], box[1], box[2], box[3], GOLD);
            context.centeredText(font, Component.translatable(chooserRetype ? "gui.better_mca.map.choose.retype" : "gui.better_mca.map.choose"),
                    box[0] + box[2] / 2, box[1] + 6, GOLD);
        }

        int x = cx + size + 8;
        int w = cx + cw - x;
        int y = cy + (drawing ? 42 : 62);
        if (mapMessage != null) {
            y = BlueprintPanels.wrapped(context, font, mapMessage, x, y, w, mapMessageColor) + 4;
        }
        if (drawing) {
            BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.map.drawing.help"), x, y, w, GRAY);
            return Component.translatable("gui.better_mca.plan.hint.drawing");
        }
        Building selected = selectedBuilding();
        if (selected != null) {
            BuildingType bt = selected.getBuildingType();
            y = BlueprintPanels.wrapped(context, font, Component.translatable("buildingType." + bt.name()), x, y, w, bt.getColor() | 0xff000000);
            List<String> residents = village.getResidents(selected.getId());
            y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.map.residents", residents.size()), x, y, w, WHITE);
            for (String name : residents) {
                if (y > cy + ch - 50) {
                    break;
                }
                y = BlueprintPanels.wrapped(context, font, Component.literal(name), x + 4, y, w - 4, 0xff55ffff);
            }
            return Component.translatable("gui.better_mca.plan.hint.terrain");
        }
        VillageState state = VillageState.of(village);
        Prestige.Result result = Prestige.evaluateCached(village, state.rank);
        y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.map.rank", state.rank.getName()), x, y, w, GOLD);
        y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.map.prestige", BlueprintPanels.format(result.prestige())), x, y, w, WHITE);
        y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.map.buildings", village.getBuildings().size()), x, y, w, WHITE);
        y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.map.population", village.getPopulation(), village.getMaxPopulation()), x, y, w, WHITE);
        if (village.getBuildings().isEmpty()) {
            BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.map.first_building"), x, y + 6, w, GOLD);
        }
        return Component.translatable("gui.better_mca.plan.hint.terrain");
    }

    private Component renderMap(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        if (terrainMode()) {
            return renderTerrain(context, mouseX, mouseY);
        }
        int size = mapSize();
        if (mapPending()) {
            context.fill(cx, cy, cx + size, cy + size, 0xff2a2a2a);
            context.centeredText(font, Component.translatable("gui.better_mca.map.loading"), cx + size / 2, cy + size / 2 - 4, GRAY);
            return null;
        }
        WidgetUtils.drawRectangle(context, cx, cy, cx + size, cy + size, 0x60ffffff);
        context.enableScissor(cx, cy, cx + size, cy + size);
        int half = size / 2;
        float sc = Math.min((float) half / (village.getBox().getMaxBlockCount() + 3) * 2, 2.0f);
        var matrices = context.pose();
        matrices.pushMatrix();
        matrices.translate(cx + half, cy + half);
        matrices.scale(sc, sc);
        matrices.translate(-village.getCenter().getX(), -village.getCenter().getZ());
        if (minecraft != null && minecraft.player != null) {
            int px = (int) minecraft.player.getX();
            int pz = (int) minecraft.player.getZ();
            WidgetUtils.drawRectangle(context, px - 1, pz - 1, px + 1, pz + 1, 0xffff00ff);
        }
        for (Building building : village.getBuildings().values()) {
            if (!building.isComplete()) {
                continue;
            }
            BuildingType bt = building.getBuildingType();
            BlockPos c = building.getCenter();
            if (!bt.isIcon()) {
                BlockPos p0 = building.getPos0();
                BlockPos p1 = building.getPos1();
                WidgetUtils.drawRectangle(context, p0.getX(), p0.getZ(), p1.getX(), p1.getZ(), bt.getColor());
            }
            if (bt.isIcon() || bt.visible()) {
                net.conczin.mca.client.gui.widget.WidgetUtils.drawBuildingIcon(context, ICONS, c.getX(), c.getZ(), bt.iconU(), bt.iconV());
            }
        }
        matrices.popMatrix();
        context.disableScissor();

        int x = cx + size + 8;
        int w = cx + cw - x;
        int y = cy + 104;
        VillageState state = VillageState.of(village);
        Prestige.Result result = Prestige.evaluateCached(village, state.rank);
        y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.map.rank", state.rank.getName()), x, y, w, GOLD);
        y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.map.prestige", BlueprintPanels.format(result.prestige())), x, y, w, WHITE);
        y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.map.buildings", village.getBuildings().size()), x, y, w, WHITE);
        BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.map.population", village.getPopulation(), village.getMaxPopulation()), x, y, w, WHITE);

        if (!village.isAutoScan() && village.getBuildings().size() <= 1) {
            return Component.translatable("gui.better_mca.plan.hint.autoscan");
        }
        return Component.translatable("gui.better_mca.plan.hint.map");
    }

    private void renderMapTooltips(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        if (mapPending()) {
            return;
        }
        int size = mapSize();
        if (mouseX < cx || mouseX >= cx + size || mouseY < cy || mouseY >= cy + size) {
            return;
        }
        if (terrainMode() && (chooser != null || panning || dragStart != null)) {
            return;
        }
        int localX;
        int localZ;
        if (terrainMode()) {
            localX = (int) Math.floor(worldX(mouseX));
            localZ = (int) Math.floor(worldZ(mouseY));
        } else {
            int half = size / 2;
            float sc = Math.min((float) half / (village.getBox().getMaxBlockCount() + 3) * 2, 2.0f);
            localX = (int) ((mouseX - (cx + half)) / sc + village.getCenter().getX());
            localZ = (int) ((mouseY - (cy + half)) / sc + village.getCenter().getZ());
        }
        List<Building> hover = buildingsAt(localX, localZ);
        if (hover.isEmpty()) {
            return;
        }
        List<Component> lines = new ArrayList<>();
        for (Building b : hover) {
            if (!lines.isEmpty()) {
                lines.add(Component.empty());
            }
            lines.addAll(buildingTooltip(b));
        }
        context.setTooltipForNextFrame(font, lines, java.util.Optional.empty(), mouseX, mouseY);
    }

    private List<Building> buildingsAt(int localX, int localZ) {
        List<Building> hover = new ArrayList<>();
        for (Building building : village.getBuildings().values()) {
            if (!building.isComplete()) {
                continue;
            }
            BuildingType bt = building.getBuildingType();
            if (bt.isIcon()) {
                BlockPos c = building.getCenter();
                if (c.distSqr(new Vec3i(localX, c.getY(), localZ)) < 36) {
                    hover.add(building);
                }
            } else if (com.maitreyoshi.mcavie.village.BuildingShape.of(building) != null) {
                if (com.maitreyoshi.mcavie.village.BuildingShape.contains(com.maitreyoshi.mcavie.village.BuildingShape.of(building), localX, localZ)) {
                    hover.add(building);
                }
            } else {
                BlockPos p0 = building.getPos0();
                BlockPos p1 = building.getPos1();
                int m = terrainMode() ? 0 : 1;
                if (localX >= p0.getX() - m && localX <= p1.getX() + m && localZ >= p0.getZ() - m && localZ <= p1.getZ() + m) {
                    hover.add(building);
                }
            }
        }
        hover.sort((a, b) -> b.getCenter().getY() - a.getCenter().getY());
        return hover;
    }

    private List<Component> buildingTooltip(Building building) {
        List<Component> lines = new ArrayList<>();
        BuildingType bt = BuildingTypes.getInstance().getBuildingType(building.getType());
        lines.add(Component.translatable("buildingType." + bt.name()).withStyle(ChatFormatting.WHITE));
        RoomTypeResolver.Context room = building.isFunctionalRoom() ? RoomTypeResolver.create(village).resolve(building) : null;
        if (room != null && building.getFloorNumber(village) != 0) {
            int floor = building.getFloorNumber(village);
            MutableComponent level = floor > 0 ? Component.translatable("gui.better_mca.room.upper", floor) : Component.translatable("gui.better_mca.room.basement", -floor);
            if (room.isMainRoom()) {
                level = level.append(" · ").append(Component.translatable("gui.better_mca.room.main"));
            }
            lines.add(level.withStyle(ChatFormatting.GRAY));
        }
        List<String> residents = village.getResidents(building.getId());
        if (!residents.isEmpty()) {
            lines.add(Component.translatable(residents.size() == 1 ? "gui.better_mca.room.resident" : "gui.better_mca.room.residents",
                    String.join(", ", residents)).withStyle(ChatFormatting.AQUA));
        }
        BlueprintPanels.appendTooltip(lines, village, building);
        for (Map.Entry<Identifier, List<BlockPos>> block : building.getBlocks().entrySet()) {
            lines.add(Component.literal(block.getValue().size() + " x ").append(blockName(block.getKey())).withStyle(ChatFormatting.DARK_GRAY));
        }
        if (room != null && !room.inheritedPoi().isEmpty()) {
            lines.add(Component.translatable("gui.better_mca.room.inherited").withStyle(ChatFormatting.DARK_AQUA));
            for (Map.Entry<Identifier, List<BlockPos>> block : room.inheritedPoi().entrySet()) {
                lines.add(Component.literal("  " + block.getValue().size() + " x ").append(blockName(block.getKey())).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        return lines;
    }

    private static Component blockName(Identifier id) {
        if (BuiltInRegistries.BLOCK.containsKey(id)) {
            return BuiltInRegistries.BLOCK.getValue(id).getName();
        }
        return Component.translatable("tag." + id);
    }

    private Component renderCatalog(GuiGraphicsExtractor context) {
        int x = cx + 112;
        int w = cx + cw - x - 6;
        int y = beginScroll(context, cy);
        int start = y;
        if (selectedBuilding == null) {
            y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.blueprint.buildingTypes"), x, y, w, GRAY);
        } else {
            y = BlueprintPanels.wrapped(context, font, Component.translatable("buildingType." + selectedBuilding.name()), x, y, w, selectedBuilding.getColor() | 0xff000000);
            y = BlueprintPanels.wrapped(context, font, Component.translatable("buildingType." + selectedBuilding.name() + ".description").withStyle(ChatFormatting.ITALIC), x, y, w, GRAY);
            y += 4;
            y = BlueprintPanels.renderCatalogInfo(context, font, selectedBuilding, x, y, w);
            if (!selectedBuilding.getGroups().isEmpty()) {
                y += 4;
                y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.blocks"), x, y, w, LABEL);
                for (Map.Entry<Identifier, Integer> b : selectedBuilding.getGroups().entrySet()) {
                    y = BlueprintPanels.wrapped(context, font, Component.literal(b.getValue() + " x ").append(blockName(b.getKey())), x + 4, y, w - 4, WHITE);
                }
            }
        }
        endScroll(context, cy, start, y);
        return Component.translatable("gui.blueprint.catalogHint");
    }

    private List<Map.Entry<UUID, String>> residents() {
        Set<UUID> dead = VillageState.of(village).deadResidents;
        return village.getResidentNames().entrySet().stream().filter(e -> !dead.contains(e.getKey())).sorted(Map.Entry.comparingByValue()).toList();
    }

    private Component renderVillagers(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        VillageState state = VillageState.of(village);
        List<Map.Entry<UUID, String>> residents = residents();
        context.text(font, Component.translatable("gui.better_mca.plan.villagers.count", residents.size(), village.getMaxPopulation()), cx, cy, LABEL);
        int top = cy + 14;
        int y = beginScroll(context, top);
        int start = y;
        for (Map.Entry<UUID, String> resident : residents) {
            boolean hover = mouseX >= cx && mouseX < cx + cw - 4 && mouseY >= Math.max(top, y - 1) && mouseY < Math.min(cy + ch, y + LINE - 1);
            if (hover) {
                context.fill(cx - 1, y - 1, cx + cw - 4, y + LINE - 1, 0x30ffffff);
                hoveredVillager = resident.getKey();
            }
            int nameWidth = font.width(resident.getValue());
            context.text(font, resident.getValue(), cx + 2, y, hover ? GOLD : WHITE);
            VillageState.TaxEntry entry = state.taxRoll.get(resident.getKey());
            if (entry != null) {
                Job job = Job.values()[Math.max(0, Math.min(Job.values().length - 1, entry.job()))];
                Component line = Component.translatable("gui.better_mca.villagers.tax", job.getName(),
                        Component.translatable("job.better_mca.level." + entry.level()), BlueprintPanels.format(Math.round(entry.amount() * 10) / 10.0));
                int room = cw - 12 - nameWidth - 8;
                if (room > 20) {
                    FormattedCharSequence trimmed = Language.getInstance().getVisualOrder(font.substrByWidth(line, room));
                    context.text(font, trimmed, cx + cw - 6 - font.width(trimmed), y, GRAY);
                }
            }
            y += LINE;
        }
        endScroll(context, top, start, y);
        return Component.translatable("gui.better_mca.plan.hint.villagers");
    }

    private Component renderRules(GuiGraphicsExtractor context) {
        VillageState state = VillageState.of(village);
        int[] values = ruleValues();
        Rank[] required = rulesRequired();
        int max = Math.round(VillageRights.maxTaxes(state.rank) * 100);
        int equilibrium = VillageEconomy.equilibrium(village, Prestige.evaluateCached(village, state.rank), values[0]);
        boolean storage = Prestige.hasActive(Prestige.evaluateCached(village, state.rank), village, "storage");
        Component[] labels = {Component.translatable("gui.blueprint.taxes"), Component.translatable("gui.blueprint.birth"),
                Component.translatable("gui.blueprint.marriage"), Component.translatable("gui.better_mca.rules.nature")};
        Component[] hints = {Component.translatable("gui.better_mca.rules.tax_line", max, state.rank.getName(), equilibrium),
                Component.translatable("gui.better_mca.rules.birth_hint"), Component.translatable("gui.better_mca.rules.marriage_hint"),
                Component.translatable(storage ? "gui.better_mca.rules.nature_hint" : "gui.better_mca.rules.nature_storage")};
        int textW = cw - 84;
        int valueX = cx + cw - 38;
        Component footer = Component.translatable("gui.better_mca.plan.hint.rules");
        for (int i = 0; i < 3; i++) {
            int y = cy + i * rulesRow();
            boolean ok = allowed(required[i]);
            context.text(font, labels[i], cx, y, WHITE);
            context.centeredText(font, Component.literal(values[i] + " %"), valueX, y, ok ? GOLD : DIM);
            int lineY = BlueprintPanels.wrapped(context, font, hints[i], cx, y + LINE, textW, i == 3 && !storage ? RED : GRAY);
            if (!ok) {
                context.text(font, locked(required[i]), cx, lineY, RED);
            }
        }
        return footer;
    }

    private Component renderTreasury(GuiGraphicsExtractor context) {
        if (!allowed(VillageRights.VIEW_TREASURY)) {
            BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.plan.locked_page", Component.translatable(VillageRights.VIEW_TREASURY.getTranslationKey())), cx, cy, cw, RED);
            return null;
        }
        boolean actions = treasuryActions();
        int bottom = actions ? cy + ch - 42 : cy + ch;
        context.enableScissor(cx - 1, cy, cx + cw + 1, bottom);
        int y = cy - scroll;
        int end = BlueprintPanels.renderTreasury(context, font, village, cx, y, cw - 6);
        context.disableScissor();
        int area = bottom - cy;
        scrollMax = Math.max(0, end - y - area);
        scroll = Math.max(0, Math.min(scroll, scrollMax));
        if (actions) {
            int by = cy + ch - 38;
            context.fill(cx - 2, by - 4, cx + cw + 2, by - 3, 0x30ffffff);
            context.text(font, Component.translatable("gui.better_mca.treasury.withdraw"), cx, by + 5, allowed(VillageRights.WITHDRAW) ? WHITE : DIM);
            context.text(font, Component.translatable("gui.better_mca.treasury.deposit"), cx, by + 25, allowed(VillageRights.DEPOSIT) ? WHITE : DIM);
            int x = cx + 50 + 112;
            if (!allowed(VillageRights.WITHDRAW)) {
                Component why = locked(VillageRights.WITHDRAW);
                context.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(why, cx + cw - x)), x, by + 5, RED);
            } else if (VillageEconomy.availableShare(VillageState.of(village)) <= 0) {
                context.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(
                        Component.translatable("gui.better_mca.plan.withdraw_empty"), cx + cw - x)), x, by + 5, GRAY);
            }
        }
        return scrollMax > 0 ? Component.translatable("gui.better_mca.plan.hint.scroll") : Component.translatable("gui.better_mca.plan.hint.treasury");
    }

    private Component renderDecrees(GuiGraphicsExtractor context) {
        long today = today();
        VillageState state = VillageState.of(village);
        int x = cx + decreeButtonWidth() + 6;
        int w = cx + cw - x;
        int y = cy;
        for (Decree decree : Decree.values()) {
            MutableComponent reason = VillageDecrees.unavailable(village, decree, today);
            boolean active = state.activeDecrees.contains(decree);
            Component status;
            int color;
            if (reason != null) {
                status = reason;
                color = GRAY;
            } else if (decree.kind == Decree.Kind.TOGGLE) {
                status = Component.translatable(active ? "gui.better_mca.decree.active" : "gui.better_mca.decree.weekly");
                color = active ? GREEN : WHITE;
            } else if (decree == Decree.RENOVATION) {
                status = Component.translatable("gui.better_mca.decree.renovation_cost", VillageConfig.get().renovationWeeks);
                color = WHITE;
            } else {
                status = Component.translatable("gui.better_mca.decree.cost", VillageDecrees.launchCost(village, decree));
                color = WHITE;
            }
            List<FormattedCharSequence> lines = font.split(status, Math.max(40, w));
            if (lines.size() == 1) {
                context.text(font, lines.get(0), x, y + 5, color);
            } else {
                context.text(font, lines.get(0), x, y, color);
                context.text(font, lines.get(1), x, y + 10, color);
            }
            y += 21;
        }
        if (!allowed(VillageRights.DECREES)) {
            return Component.translatable("gui.better_mca.decree.rank_low", Component.translatable(VillageRights.DECREES.getTranslationKey())).withStyle(ChatFormatting.RED);
        }
        return Component.translatable("gui.better_mca.plan.hint.decrees");
    }

    private Component marketInactiveReason(VillageState state) {
        if (!state.economyActive) {
            return Component.translatable("gui.better_mca.market.inactive.economy");
        }
        Prestige.Result result = Prestige.evaluateCached(village, state.rank);
        for (String type : new String[]{"market"}) {
            Component reason = buildingInactiveReason(result, type);
            if (reason != null) {
                return reason;
            }
        }
        return Component.translatable("gui.better_mca.market.inactive");
    }

    private Component buildingInactiveReason(Prestige.Result result, String type) {
        Component name = Component.translatable("buildingType." + type);
        List<Building> buildings = village.getBuildingsOfType(type).toList();
        if (buildings.isEmpty()) {
            return Component.translatable("gui.better_mca.market.inactive.missing", name);
        }
        if (Prestige.hasActive(result, village, type)) {
            return null;
        }
        Prestige.Score score = result.score(buildings.get(0));
        if (score == null || score.rule() == null) {
            return Component.translatable("gui.better_mca.market.inactive.reason", name, Component.translatable("gui.better_mca.building.not_rated"));
        }
        Component why = switch (score.status()) {
            case NEXT_RANK, TOO_HIGH -> Component.translatable("gui.better_mca.market.inactive.rank", score.rule().requiredRank().getName());
            case TOO_SMALL -> Component.translatable("gui.better_mca.market.inactive.small", score.surface(), score.rule().minSurface);
            case OVER_MAX -> Component.translatable("gui.better_mca.building.over_max");
            case DECAYED -> Component.translatable("gui.better_mca.building.decayed");
            default -> Component.translatable("gui.better_mca.building.not_rated");
        };
        return Component.translatable("gui.better_mca.market.inactive.reason", name, why);
    }

    private Component renderMarket(GuiGraphicsExtractor context) {
        VillageState state = VillageState.of(village);
        VillageConfig config = VillageConfig.get();
        int y = cy;
        if (!state.marketActive) {
            y = BlueprintPanels.wrapped(context, font, marketInactiveReason(state), cx, y, cw, RED) - LINE;
        } else {
            Component day = Component.translatable("calendar.better_mca.day." + config.marketDayOfWeek);
            context.text(font, Component.translatable("gui.better_mca.market.day", day, config.marketStartHour, config.marketEndHour), cx, y, GOLD);
        }
        y += LINE;
        if (!com.maitreyoshi.mcavie.village.VillageMarket.AUTOMATIC_TRADE) {
            int top = y;
            y = beginScroll(context, top);
            int startY = y;
            y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.market.manual"), cx, y, cw - 6, GRAY) + 4;
            if (state.lastMarketSales > 0 || state.lastMarketOrders > 0) {
                y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.market.last", state.lastMarketSales, state.lastMarketOrders), cx, y, cw - 6, GOLD) + 4;
            }
            y = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.market.pricelist"), cx, y, cw - 6, GOLD);
            List<String> products = BlueprintPanels.marketProducts();
            int colW = (cw - 10) / 2;
            for (int i = 0; i < products.size(); i++) {
                String id = products.get(i);
                Component line = Component.translatable("gui.better_mca.market.price", config.unitsPerEmerald(id), Component.translatable(BuiltInRegistries.ITEM.getValue(Identifier.tryParse(id)).getDescriptionId()));
                context.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(line, colW)), cx + (i % 2) * (colW + 4), y + (i / 2) * LINE, GRAY);
            }
            y += (products.size() + 1) / 2 * LINE;
            endScroll(context, top, startY, y);
            return null;
        }
        if (state.lastMarketSales > 0 || state.lastMarketOrders > 0) {
            context.text(font, Component.translatable("gui.better_mca.market.last", state.lastMarketSales, state.lastMarketOrders), cx, y, GRAY);
        }
        y += LINE;
        UUID me = minecraft == null || minecraft.player == null ? null : minecraft.player.getUUID();
        long waiting = state.orders.stream().filter(o -> o.player.equals(me) && !o.ready).count();
        long ready = state.orders.stream().filter(o -> o.player.equals(me) && o.ready).count();
        context.text(font, Component.translatable("gui.better_mca.market.orders", waiting, ready), cx, y, WHITE);
        context.centeredText(font, Component.literal((marketPage + 1) + " / " + marketPages()), cx + 35, cy + ch - 13, GRAY);
        return Component.translatable("gui.better_mca.plan.hint.market");
    }

    private List<CivilRegistry.Entry> registryEntries() {
        return VillageState.of(village).registry.stream().filter(e -> registryFilter < 0 || e.kind() == registryFilter).toList();
    }

    private Component renderRegistry(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        List<CivilRegistry.Entry> entries = registryEntries();
        int top = cy + 22;
        int y = beginScroll(context, top);
        int start = y;
        Component hovered = null;
        if (entries.isEmpty()) {
            context.text(font, Component.translatable("gui.better_mca.registry.empty"), cx, y, GRAY);
            y += LINE;
        }
        int width = cw - 6;
        for (CivilRegistry.Entry e : entries) {
            Component date = Component.empty().append(e.hasExact() ? TreeTexts.calendarDate(e.exact()) : TreeTexts.date(e.day())).append(" : ");
            MutableComponent line = BlueprintPanels.registryLine(e);
            int dateWidth = Math.min(font.width(date), width / 2);
            int rest = width - dateWidth;
            context.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(date, dateWidth)), cx, y, GRAY);
            context.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(line, rest)), cx + dateWidth, y, BlueprintPanels.registryColor(e));
            if ((font.width(line) > rest || font.width(date) > dateWidth)
                    && mouseX >= cx && mouseX < cx + width && mouseY >= Math.max(top, y - 1) && mouseY < Math.min(cy + ch, y + LINE - 1)) {
                hovered = Component.empty().append(date).append(line);
            }
            y += LINE;
        }
        endScroll(context, top, start, y);
        if (hovered != null) {
            context.setTooltipForNextFrame(font, font.split(hovered, 240), mouseX, mouseY);
        }
        int year = WorldCalendar.displayYearOfDay(today());
        int[] counts = new int[3];
        for (CivilRegistry.Entry e : VillageState.of(village).registry) {
            if (e.kind() >= 0 && e.kind() < 3 && (e.hasExact() ? WorldCalendar.displayYearOfCalendarDay(e.exact()) : WorldCalendar.displayYearOfDay(e.day())) == year) {
                counts[e.kind()]++;
            }
        }
        return Component.translatable("gui.better_mca.registry.year", year, counts[0], counts[1], counts[2]);
    }

    private Component renderJustice(GuiGraphicsExtractor context) {
        VillageState state = VillageState.of(village);
        VillageConfig config = VillageConfig.get();
        long today = today();
        Component status = state.prisonActive ? Component.translatable("gui.better_mca.justice.prison_ok", config.prisonDays)
                : Component.translatable("gui.better_mca.justice.no_prison", config.building("prison") == null ? "" : config.building("prison").requiredRank().getName());
        List<FormattedCharSequence> statusLines = font.split(status, cw);
        for (int i = 0; i < Math.min(2, statusLines.size()); i++) {
            context.text(font, statusLines.get(i), cx, cy + i * 10, state.prisonActive ? GREEN : GRAY);
        }
        context.text(font, Component.translatable("gui.better_mca.plan.justice.cases", state.cases.size()), cx, cy + 24, LABEL);
        int rows = justiceRows();
        int y = cy + 36;
        if (state.cases.isEmpty()) {
            context.text(font, Component.translatable("gui.better_mca.justice.no_case"), cx + 4, y + 5, GRAY);
        }
        int textW = cw - 98;
        for (int i = 0; i < rows; i++) {
            int index = justicePage * rows + i;
            if (index >= state.cases.size()) {
                break;
            }
            VillageState.Case c = state.cases.get(index);
            long left = Math.max(0, c.day + config.judgmentDays - today);
            context.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(Component.translatable("gui.better_mca.justice.case", c.name, c.amount), textW)), cx + 4, y, WHITE);
            context.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(Component.translatable("gui.better_mca.justice.case_due", left), textW)), cx + 4, y + 10, GRAY);
            y += 22;
        }
        int top = cy + 36 + rows * 22 + 4;
        context.fill(cx - 2, top - 3, cx + cw + 2, top - 2, 0x30ffffff);
        int py = beginScroll(context, top);
        int start = py;
        py = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.justice.prisoners", state.prisoners.size()), cx, py, cw - 6, GOLD);
        for (VillageState.Prisoner p : state.prisoners.values()) {
            py = BlueprintPanels.wrapped(context, font, Component.translatable("gui.better_mca.justice.prisoner", p.name, Math.max(0, p.releaseDay - today)), cx + 6, py, cw - 12, GRAY);
        }
        endScroll(context, top, start, py);
        if (!allowed(VillageRights.JUSTICE)) {
            return Component.translatable("gui.better_mca.justice.rank_low", Component.translatable(VillageRights.JUSTICE.getTranslationKey()),
                    rank == null ? Component.literal("?") : Component.translatable(rank.getTranslationKey())).withStyle(ChatFormatting.RED);
        }
        return Component.translatable("gui.better_mca.justice.hint", config.crimeHappiness);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button == 0 && !renaming) {
            Page tab = tabAt(mouseX, mouseY);
            if (tab != null) {
                if (tab != page) {
                    page = tab;
                    scroll = 0;
                    rebuild();
                }
                if (minecraft != null) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                }
                return true;
            }
            if (page == Page.VILLAGERS && hoveredVillager != null && minecraft != null) {
                minecraft.gui.setScreen(new FamilyTreeScreen(hoveredVillager));
                return true;
            }
        }
        boolean mapClick = !renaming && page == Page.MAP && village != null && terrainMode() && chooser == null && inMap(mouseX, mouseY);
        for (GuiEventListener child : children()) {
            if (child.mouseClicked(event, doubleClick)) {
                setFocused(child);
                if (button == 0) {
                    setDragging(true);
                }
                return true;
            }
        }
        if (mapClick) {
            if (button == 1 || button == 2) {
                panning = true;
                panned = false;
                return true;
            }
            if (button == 0 && !waiting) {
                int bx = (int) Math.floor(worldX(mouseX));
                int bz = (int) Math.floor(worldZ(mouseY));
                pressX = mouseX;
                pressY = mouseY;
                dragStart = new int[]{bx, bz};
                dragCurrent = null;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (panning) {
            panned = true;
            viewX -= deltaX / viewScale;
            viewZ -= deltaY / viewScale;
            return true;
        }
        if (dragStart != null) {
            if (dragCurrent != null || Math.abs(mouseX - pressX) + Math.abs(mouseY - pressY) > 3) {
                dragCurrent = new int[]{(int) Math.floor(worldX(mouseX)), (int) Math.floor(worldZ(mouseY))};
            }
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (panning && button != 0) {
            panning = false;
            if (!panned && button == 1 && (!drawRects.isEmpty() || selectedId != null)) {
                drawRects.clear();
                selectedId = null;
                mapMessage = null;
                rebuild();
            }
            return true;
        }
        if (dragStart != null && button == 0) {
            int[] a = dragStart;
            int[] b = dragCurrent;
            dragStart = null;
            dragCurrent = null;
            if (b == null) {
                if (drawRects.isEmpty()) {
                    List<Building> hit = buildingsAt(a[0], a[1]);
                    Integer id = hit.isEmpty() ? null : hit.get(0).getId();
                    if (id != null || selectedId != null) {
                        if (!java.util.Objects.equals(id, selectedId)) {
                            selectedId = id;
                            mapMessage = null;
                            rebuild();
                        }
                        return true;
                    }
                }
                b = a;
            }
            selectedId = null;
            addRect(dragRect(a, b));
            rebuild();
            return true;
        }
        return super.mouseReleased(event);
    }

    private void addRect(int[] r) {
        List<int[]> next = new ArrayList<>();
        if (com.maitreyoshi.mcavie.village.BuildingShape.joinsAny(drawRects, r)) {
            next.addAll(drawRects);
        }
        next.add(r);
        if (next.size() > 16) {
            mapMessage = Component.translatable("msg.better_mca.map.too_many");
            mapMessageColor = RED;
            return;
        }
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int[] q : next) {
            minX = Math.min(minX, q[0]);
            minZ = Math.min(minZ, q[1]);
            maxX = Math.max(maxX, q[2]);
            maxZ = Math.max(maxZ, q[3]);
        }
        if (maxX - minX >= 128 || maxZ - minZ >= 128) {
            mapMessage = Component.translatable("msg.better_mca.map.too_big");
            mapMessageColor = RED;
            return;
        }
        mapMessage = null;
        drawRects.clear();
        drawRects.addAll(next);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        int scanCode = event.scancode();
        int modifiers = event.modifiers();
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_Z && (modifiers & org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0 && !drawRects.isEmpty()) {
            drawRects.remove(drawRects.size() - 1);
            rebuild();
            return true;
        }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && page == Page.MAP && (chooser != null || !drawRects.isEmpty())) {
            if (chooser != null) {
                chooser = null;
                rebuild();
            } else {
                stopDrawing();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double amount) {
        if (page == Page.MAP && village != null && terrainMode() && chooser == null && inMap(mouseX, mouseY)) {
            ensureView();
            double wx = worldX(mouseX);
            double wz = worldZ(mouseY);
            viewScale = Math.max(0.5f, Math.min(8f, viewScale * (float) Math.pow(1.25, amount)));
            viewX = wx - (mouseX - (cx + mapSize() / 2.0)) / viewScale;
            viewZ = wz - (mouseY - (cy + mapSize() / 2.0)) / viewScale;
            return true;
        }
        if (mouseX >= cx && mouseX < cx + cw && mouseY >= cy && mouseY < cy + ch) {
            scroll = Math.max(0, Math.min(scrollMax, scroll - (int) (amount * LINE * 2)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, amount);
    }
}
