package com.maitreyoshi.mcavie.village;

import com.maitreyoshi.mcavie.compat.Nbt;
import net.conczin.mca.server.world.data.Building;
import net.conczin.mca.server.world.data.Village;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class VillageState {
    public static final String NBT_KEY = "better_mca";
    public static final long NONE = Long.MIN_VALUE;
    private static final int HISTORY_SIZE = 8;
    private static final int JOURNAL_SIZE = 40;

    public int[] founded;
    public net.minecraft.nbt.ListTag pendingDrawn = new net.minecraft.nbt.ListTag();
    public VillageRank rank = VillageRank.HAMLET;
    public int descentDaysLeft = -1;
    public long lastDay = NONE;
    public boolean rightsHolderSeenToday;

    public boolean economyActive;
    public long treasury;
    public double taxRemainder;
    public int appliedRate = -1;
    public long lastLevyWeek = NONE;
    public int overdraftWeeks;
    public final Set<Long> decayed = new HashSet<>();
    public int cachedEquilibrium = -1;
    public double cachedApprenticeXp = 1;
    public double cachedIllness = 1;
    public long shareBase;
    public long withdrawnThisWeek;
    public long withdrawnToday;
    public long shareDay = NONE;
    public int natureShare;
    public long depositPool;
    public long depositedThisWeek;
    public final LinkedList<WeekRecord> history = new LinkedList<>();
    public final LinkedList<Withdrawal> journal = new LinkedList<>();

    public final Set<Decree> activeDecrees = EnumSet.noneOf(Decree.class);
    public final Map<Decree, Long> lastLaunch = new EnumMap<>(Decree.class);
    public final Map<Decree, Long> paidWeek = new EnumMap<>(Decree.class);
    public long decreeSpending;

    public double immigrationProgress;
    public int pendingFamilies;
    public long lastArrivalDay = NONE;

    public final Map<UUID, TaxEntry> taxRoll = new HashMap<>();
    public final Set<UUID> deadResidents = new HashSet<>();

    public boolean marketActive;
    public long lastMarketWeek = NONE;
    public long lastMerchantWeek = NONE;
    public double marketRemainder;
    public long lastMarketSales;
    public long lastMarketOrders;
    public final Map<String, Integer> stock = new java.util.TreeMap<>();
    public final List<Order> orders = new java.util.ArrayList<>();
    public final LinkedList<CivilRegistry.Entry> registry = new LinkedList<>();
    public final List<Case> cases = new java.util.ArrayList<>();
    public boolean prisonActive;
    public final Set<UUID> pendingRelease = new HashSet<>();
    public final Map<UUID, Prisoner> prisoners = new java.util.LinkedHashMap<>();
    public final Map<UUID, net.conczin.mca.resources.Rank> forcedTitles = new HashMap<>();

    public static final class Case {
        public UUID suspect;
        public String name = "";
        public long day;
        public long amount;

        CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            Nbt.putUUID(nbt, "suspect", suspect);
            nbt.putString("name", name);
            nbt.putLong("day", day);
            nbt.putLong("amount", amount);
            return nbt;
        }

        static Case fromNbt(CompoundTag nbt) {
            Case c = new Case();
            c.suspect = Nbt.getUUID(nbt, "suspect");
            c.name = com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "name", "");
            c.day = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "day", 0L);
            c.amount = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "amount", 0L);
            return c;
        }
    }

    public static final class Prisoner {
        public String name = "";
        public long releaseDay;
    }

    public static final class Order {
        public UUID player;
        public String playerName = "";
        public String item = "";
        public int lots;
        public int units;
        public int paid;
        public int delivered;
        public int refund;
        public boolean ready;

        CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            Nbt.putUUID(nbt, "player", player);
            nbt.putString("name", playerName);
            nbt.putString("item", item);
            nbt.putInt("lots", lots);
            nbt.putInt("units", units);
            nbt.putInt("paid", paid);
            nbt.putInt("delivered", delivered);
            nbt.putInt("refund", refund);
            nbt.putBoolean("ready", ready);
            return nbt;
        }

        static Order fromNbt(CompoundTag nbt) {
            Order order = new Order();
            order.player = Nbt.getUUID(nbt, "player");
            order.playerName = com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "name", "");
            order.item = com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "item", "");
            order.lots = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "lots", 0);
            order.units = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "units", 0);
            order.paid = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "paid", 0);
            order.delivered = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "delivered", 0);
            order.refund = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "refund", 0);
            order.ready = com.maitreyoshi.mcavie.util.Nbt.getBoolean(nbt, "ready", false);
            return order;
        }
    }

    public record TaxEntry(int job, int level, double amount) {
    }

    public record WeekRecord(long week, long income, long upkeep, long decrees, long withdrawn, long balance, double nature, long deposited) {
        CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putLong("week", week);
            nbt.putLong("income", income);
            nbt.putLong("upkeep", upkeep);
            nbt.putLong("decrees", decrees);
            nbt.putLong("withdrawn", withdrawn);
            nbt.putLong("balance", balance);
            nbt.putDouble("nature", nature);
            nbt.putLong("deposited", deposited);
            return nbt;
        }

        static WeekRecord fromNbt(CompoundTag nbt) {
            return new WeekRecord(com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "week", 0L), com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "income", 0L), com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "upkeep", 0L), com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "decrees", 0L), com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "withdrawn", 0L), com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "balance", 0L),
                    com.maitreyoshi.mcavie.util.Nbt.getDouble(nbt, "nature", 0d), com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "deposited", 0L));
        }
    }

    public record Withdrawal(long day, String player, long amount, boolean deposit) {
        CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putLong("day", day);
            nbt.putString("player", player);
            nbt.putLong("amount", amount);
            nbt.putBoolean("deposit", deposit);
            return nbt;
        }

        static Withdrawal fromNbt(CompoundTag nbt) {
            return new Withdrawal(com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "day", 0L), com.maitreyoshi.mcavie.util.Nbt.getString(nbt, "player", ""), com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "amount", 0L), com.maitreyoshi.mcavie.util.Nbt.getBoolean(nbt, "deposit", false));
        }
    }

    public static VillageState of(Village village) {
        return ((Holder) village).mcavie$getState();
    }

    public Set<Integer> decayedIds(Village village) {
        Set<Integer> ids = new HashSet<>();
        for (long packed : decayed) {
            owner(village, BlockPos.of(packed)).ifPresent(b -> ids.add(b.getId()));
        }
        return ids;
    }

    public boolean isDecayed(Village village, Building building) {
        for (long packed : decayed) {
            BlockPos pos = BlockPos.of(packed);
            if (building.containsPos(pos) && owner(village, pos).map(b -> b.getId() == building.getId()).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    public boolean clearDecay(Village village, Building building) {
        return decayed.removeIf(packed -> owner(village, BlockPos.of(packed)).map(b -> b.getId() == building.getId()).orElse(false));
    }

    private static java.util.Optional<Building> owner(Village village, BlockPos pos) {
        return village.getBuildings().values().stream()
                .filter(b -> b.containsPos(pos))
                .min(java.util.Comparator.comparingLong(VillageState::volume).thenComparingInt(Building::getId));
    }

    private static long volume(Building building) {
        BlockPos p0 = building.getPos0();
        BlockPos p1 = building.getPos1();
        return (long) (Math.abs(p1.getX() - p0.getX()) + 1) * (Math.abs(p1.getY() - p0.getY()) + 1) * (Math.abs(p1.getZ() - p0.getZ()) + 1);
    }

    public boolean hasLastDay() {
        return lastDay != NONE;
    }

    public void addHistory(WeekRecord record) {
        history.addFirst(record);
        while (history.size() > HISTORY_SIZE) {
            history.removeLast();
        }
    }

    public void addWithdrawal(Withdrawal withdrawal) {
        journal.addFirst(withdrawal);
        while (journal.size() > JOURNAL_SIZE) {
            journal.removeLast();
        }
    }

    public void addRegistry(CivilRegistry.Entry entry) {
        registry.addFirst(entry);
        trimRegistry();
    }

    private void trimRegistry() {
        int max = Math.max(10, Math.min(1000, VillageConfig.get().registrySize));
        while (registry.size() > max) {
            registry.removeLast();
        }
    }

    public void merge(VillageState other) {
        pendingDrawn.addAll(other.pendingDrawn.copy());
        if (founded == null) {
            founded = other.founded;
        } else if (other.founded != null) {
            int[] a = founded, b = other.founded;
            founded = new int[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2]), Math.max(a[3], b[3]), Math.max(a[4], b[4]), Math.max(a[5], b[5])};
        }
        treasury += other.treasury;
        taxRemainder += other.taxRemainder;
        depositPool += other.depositPool;
        marketRemainder += other.marketRemainder;
        orders.addAll(other.orders);
        registry.addAll(other.registry);
        cases.addAll(other.cases);
        prisoners.putAll(other.prisoners);
        pendingRelease.addAll(other.pendingRelease);
        other.forcedTitles.forEach(forcedTitles::putIfAbsent);
        registry.sort(java.util.Comparator.comparingLong(CivilRegistry.Entry::day).reversed());
        trimRegistry();
        economyActive |= other.economyActive;
        decayed.addAll(other.decayed);
        pendingFamilies = Math.min(VillageImmigration.MAX_PENDING, pendingFamilies + other.pendingFamilies);
        overdraftWeeks = Math.max(overdraftWeeks, other.overdraftWeeks);
        if (other.rank.ordinal() > rank.ordinal()) {
            rank = other.rank;
            descentDaysLeft = other.descentDaysLeft;
        }
        activeDecrees.addAll(other.activeDecrees);
        other.lastLaunch.forEach((decree, day) -> lastLaunch.merge(decree, day, Math::max));
        other.paidWeek.forEach((decree, week) -> paidWeek.merge(decree, week, Math::max));
        other.stock.forEach((item, count) -> stock.merge(item, count, Integer::sum));
        Map<Long, WeekRecord> weeks = new java.util.TreeMap<>(java.util.Comparator.reverseOrder());
        for (WeekRecord record : history) {
            weeks.put(record.week(), record);
        }
        for (WeekRecord record : other.history) {
            weeks.merge(record.week(), record, (a, b) -> new WeekRecord(a.week(), a.income() + b.income(), a.upkeep() + b.upkeep(),
                    a.decrees() + b.decrees(), a.withdrawn() + b.withdrawn(), a.balance() + b.balance(), a.nature() + b.nature(), a.deposited() + b.deposited()));
        }
        history.clear();
        weeks.values().forEach(history::addLast);
        while (history.size() > HISTORY_SIZE) {
            history.removeLast();
        }
        journal.addAll(other.journal);
        journal.sort(java.util.Comparator.comparingLong(Withdrawal::day).reversed());
        while (journal.size() > JOURNAL_SIZE) {
            journal.removeLast();
        }
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        if (founded != null) {
            nbt.putIntArray("founded", founded);
        }
        if (!pendingDrawn.isEmpty()) {
            nbt.put(DrawnStructures.PENDING, pendingDrawn.copy());
        }
        nbt.putInt("rank", rank.ordinal());
        nbt.putInt("descentDaysLeft", descentDaysLeft);
        if (hasLastDay()) {
            nbt.putLong("lastDay", lastDay);
        }
        nbt.putBoolean("rightsSeen", rightsHolderSeenToday);

        nbt.putBoolean("economyActive", economyActive);
        nbt.putLong("treasury", treasury);
        nbt.putDouble("taxRemainder", taxRemainder);
        nbt.putInt("appliedRate", appliedRate);
        if (lastLevyWeek != NONE) {
            nbt.putLong("lastLevyWeek", lastLevyWeek);
        }
        nbt.putInt("overdraftWeeks", overdraftWeeks);
        nbt.putLongArray("decayedPos", decayed.stream().mapToLong(Long::longValue).toArray());
        nbt.putLong("shareBase", shareBase);
        nbt.putLong("withdrawnThisWeek", withdrawnThisWeek);
        nbt.putLong("withdrawnToday", withdrawnToday);
        nbt.putLong("shareDay", shareDay);
        nbt.putInt("natureShare", natureShare);
        nbt.putLong("depositPool", depositPool);
        nbt.putLong("depositedThisWeek", depositedThisWeek);
        ListTag historyList = new ListTag();
        history.forEach(r -> historyList.add(r.toNbt()));
        nbt.put("history", historyList);
        ListTag journalList = new ListTag();
        journal.forEach(w -> journalList.add(w.toNbt()));
        nbt.put("journal", journalList);

        nbt.putIntArray("activeDecrees", activeDecrees.stream().mapToInt(Enum::ordinal).toArray());
        CompoundTag launches = new CompoundTag();
        lastLaunch.forEach((decree, period) -> launches.putLong(decree.id(), period));
        nbt.put("lastLaunch", launches);
        CompoundTag paid = new CompoundTag();
        paidWeek.forEach((decree, week) -> paid.putLong(decree.id(), week));
        nbt.put("paidWeek", paid);
        nbt.putLong("decreeSpending", decreeSpending);
        nbt.putDouble("immigrationProgress", immigrationProgress);
        nbt.putInt("pendingFamilies", pendingFamilies);
        nbt.putLong("lastArrivalDay", lastArrivalDay);
        CompoundTag roll = new CompoundTag();
        taxRoll.forEach((uuid, entry) -> {
            CompoundTag e = new CompoundTag();
            e.putInt("job", entry.job());
            e.putInt("level", entry.level());
            e.putDouble("amount", entry.amount());
            roll.put(uuid.toString(), e);
        });
        nbt.put("taxRoll", roll);
        ListTag dead = new ListTag();
        deadResidents.forEach(uuid -> dead.add(net.minecraft.nbt.StringTag.valueOf(uuid.toString())));
        nbt.put("deadResidents", dead);

        nbt.putBoolean("marketActive", marketActive);
        if (lastMarketWeek != NONE) {
            nbt.putLong("lastMarketWeek", lastMarketWeek);
            nbt.putLong("lastMerchantWeek", lastMerchantWeek);
        }
        nbt.putDouble("marketRemainder", marketRemainder);
        nbt.putLong("lastMarketSales", lastMarketSales);
        nbt.putLong("lastMarketOrders", lastMarketOrders);
        CompoundTag stockNbt = new CompoundTag();
        stock.forEach(stockNbt::putInt);
        nbt.put("stock", stockNbt);
        ListTag orderList = new ListTag();
        orders.forEach(o -> orderList.add(o.toNbt()));
        nbt.put("orders", orderList);
        ListTag registryList = new ListTag();
        registry.forEach(e -> registryList.add(e.toNbt()));
        nbt.put("registry", registryList);
        ListTag caseList = new ListTag();
        cases.forEach(c -> caseList.add(c.toNbt()));
        nbt.put("cases", caseList);
        nbt.putBoolean("prisonActive", prisonActive);
        ListTag releaseList = new ListTag();
        pendingRelease.forEach(uuid -> releaseList.add(com.maitreyoshi.mcavie.compat.Nbt.uuidTag(uuid)));
        nbt.put("pendingRelease", releaseList);
        CompoundTag prisonerNbt = new CompoundTag();
        prisoners.forEach((uuid, p) -> {
            CompoundTag e = new CompoundTag();
            e.putString("name", p.name);
            e.putLong("release", p.releaseDay);
            prisonerNbt.put(uuid.toString(), e);
        });
        nbt.put("prisoners", prisonerNbt);
        CompoundTag titleNbt = new CompoundTag();
        forcedTitles.forEach((uuid, title) -> titleNbt.putString(uuid.toString(), title.name()));
        nbt.put("forcedTitles", titleNbt);
        return nbt;
    }

    public void readNbt(CompoundTag nbt) {
        int[] area = nbt.getIntArray("founded");
        founded = area.length == 6 ? area : null;
        pendingDrawn = nbt.getList(DrawnStructures.PENDING, net.minecraft.nbt.Tag.TAG_COMPOUND).copy();
        rank = VillageRank.byIndex(com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "rank", 0));
        descentDaysLeft = nbt.contains("descentDaysLeft") ? com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "descentDaysLeft", 0) : -1;
        lastDay = nbt.contains("lastDay") ? com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "lastDay", 0L) : NONE;
        rightsHolderSeenToday = com.maitreyoshi.mcavie.util.Nbt.getBoolean(nbt, "rightsSeen", false);

        economyActive = com.maitreyoshi.mcavie.util.Nbt.getBoolean(nbt, "economyActive", false);
        treasury = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "treasury", 0L);
        taxRemainder = com.maitreyoshi.mcavie.util.Nbt.getDouble(nbt, "taxRemainder", 0d);
        appliedRate = nbt.contains("appliedRate") ? com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "appliedRate", 0) : -1;
        lastLevyWeek = nbt.contains("lastLevyWeek") ? com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "lastLevyWeek", 0L) : NONE;
        overdraftWeeks = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "overdraftWeeks", 0);
        decayed.clear();
        for (long pos : nbt.getLongArray("decayedPos")) {
            decayed.add(pos);
        }
        shareBase = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "shareBase", 0L);
        withdrawnThisWeek = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "withdrawnThisWeek", 0L);
        withdrawnToday = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "withdrawnToday", 0L);
        shareDay = nbt.contains("shareDay") ? com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "shareDay", 0L) : NONE;
        natureShare = Math.max(0, Math.min(100, com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "natureShare", 0)));
        depositPool = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "depositPool", 0L);
        depositedThisWeek = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "depositedThisWeek", 0L);
        history.clear();
        com.maitreyoshi.mcavie.util.Nbt.list(nbt, "history", Tag.TAG_COMPOUND).forEach(e -> history.add(WeekRecord.fromNbt((CompoundTag) e)));
        journal.clear();
        com.maitreyoshi.mcavie.util.Nbt.list(nbt, "journal", Tag.TAG_COMPOUND).forEach(e -> journal.add(Withdrawal.fromNbt((CompoundTag) e)));

        activeDecrees.clear();
        for (int index : nbt.getIntArray("activeDecrees")) {
            Decree decree = Decree.byIndex(index);
            if (decree != null) {
                activeDecrees.add(decree);
            }
        }
        lastLaunch.clear();
        paidWeek.clear();
        CompoundTag launches = com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "lastLaunch");
        CompoundTag paid = com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "paidWeek");
        for (Decree decree : Decree.values()) {
            if (launches.contains(decree.id())) {
                lastLaunch.put(decree, com.maitreyoshi.mcavie.util.Nbt.getLong(launches, decree.id(), 0L));
            }
            if (paid.contains(decree.id())) {
                paidWeek.put(decree, com.maitreyoshi.mcavie.util.Nbt.getLong(paid, decree.id(), 0L));
            }
        }
        decreeSpending = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "decreeSpending", 0L);
        immigrationProgress = com.maitreyoshi.mcavie.util.Nbt.getDouble(nbt, "immigrationProgress", 0d);
        pendingFamilies = com.maitreyoshi.mcavie.util.Nbt.getInt(nbt, "pendingFamilies", 0);
        lastArrivalDay = nbt.contains("lastArrivalDay") ? com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "lastArrivalDay", 0L) : NONE;
        taxRoll.clear();
        CompoundTag roll = com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "taxRoll");
        for (String key : roll.getAllKeys()) {
            try {
                CompoundTag e = com.maitreyoshi.mcavie.util.Nbt.compound(roll, key);
                taxRoll.put(UUID.fromString(key), new TaxEntry(com.maitreyoshi.mcavie.util.Nbt.getInt(e, "job", 0), com.maitreyoshi.mcavie.util.Nbt.getInt(e, "level", 0), com.maitreyoshi.mcavie.util.Nbt.getDouble(e, "amount", 0d)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        deadResidents.clear();
        for (Tag e : com.maitreyoshi.mcavie.util.Nbt.list(nbt, "deadResidents", Tag.TAG_STRING)) {
            try {
                deadResidents.add(UUID.fromString(e.getAsString()));
            } catch (IllegalArgumentException ignored) {
            }
        }

        marketActive = com.maitreyoshi.mcavie.util.Nbt.getBoolean(nbt, "marketActive", false);
        lastMarketWeek = nbt.contains("lastMarketWeek") ? com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "lastMarketWeek", 0L) : NONE;
        lastMerchantWeek = nbt.contains("lastMerchantWeek") ? com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "lastMerchantWeek", 0L) : NONE;
        marketRemainder = com.maitreyoshi.mcavie.util.Nbt.getDouble(nbt, "marketRemainder", 0d);
        lastMarketSales = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "lastMarketSales", 0L);
        lastMarketOrders = com.maitreyoshi.mcavie.util.Nbt.getLong(nbt, "lastMarketOrders", 0L);
        stock.clear();
        CompoundTag stockNbt = com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "stock");
        for (String key : stockNbt.getAllKeys()) {
            stock.put(key, com.maitreyoshi.mcavie.util.Nbt.getInt(stockNbt, key, 0));
        }
        orders.clear();
        com.maitreyoshi.mcavie.util.Nbt.list(nbt, "orders", Tag.TAG_COMPOUND).forEach(e -> {
            CompoundTag o = (CompoundTag) e;
            if (Nbt.hasUUID(o, "player")) {
                orders.add(Order.fromNbt(o));
            }
        });
        registry.clear();
        com.maitreyoshi.mcavie.util.Nbt.list(nbt, "registry", Tag.TAG_COMPOUND).forEach(e -> registry.add(CivilRegistry.Entry.fromNbt((CompoundTag) e)));
        trimRegistry();
        prisonActive = com.maitreyoshi.mcavie.util.Nbt.getBoolean(nbt, "prisonActive", false);
        forcedTitles.clear();
        CompoundTag titleNbt = com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "forcedTitles");
        for (String key : titleNbt.getAllKeys()) {
            try {
                forcedTitles.put(UUID.fromString(key), net.conczin.mca.resources.Rank.valueOf(com.maitreyoshi.mcavie.util.Nbt.getString(titleNbt, key, "")));
            } catch (IllegalArgumentException ignored) {
            }
        }
        pendingRelease.clear();
        com.maitreyoshi.mcavie.util.Nbt.list(nbt, "pendingRelease", Tag.TAG_INT_ARRAY).forEach(e -> pendingRelease.add(com.maitreyoshi.mcavie.compat.Nbt.uuidOf(e)));
        cases.clear();
        com.maitreyoshi.mcavie.util.Nbt.list(nbt, "cases", Tag.TAG_COMPOUND).forEach(e -> {
            CompoundTag c = (CompoundTag) e;
            if (Nbt.hasUUID(c, "suspect")) {
                cases.add(Case.fromNbt(c));
            }
        });
        prisoners.clear();
        CompoundTag prisonerNbt = com.maitreyoshi.mcavie.util.Nbt.compound(nbt, "prisoners");
        for (String key : prisonerNbt.getAllKeys()) {
            try {
                Prisoner p = new Prisoner();
                p.name = com.maitreyoshi.mcavie.util.Nbt.getString(com.maitreyoshi.mcavie.util.Nbt.compound(prisonerNbt, key), "name", "");
                p.releaseDay = com.maitreyoshi.mcavie.util.Nbt.getLong(com.maitreyoshi.mcavie.util.Nbt.compound(prisonerNbt, key), "release", 0L);
                prisoners.put(UUID.fromString(key), p);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public interface Holder {
        VillageState mcavie$getState();
    }
}
