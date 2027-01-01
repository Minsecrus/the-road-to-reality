package com.trtr.process;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 笔记本的数据模型（docs/022 四）：只记玩家已经观察到的事实。纯 Java；存取档与同步在 com.trtr.knowledge.Notebook。
 * 没发现的条目不存在，也不占位。
 */
public final class NotebookData {
    public static final int MAX_CHARGES = 20;
    /** 一本写得密的本子大约记得下这么多条；再多就从最早的撕起。 */
    public static final int MAX_READINGS = 500;
    public static final int MAX_SITES = 256;
    /** 同一种矿点在这个距离内只记一次。 */
    public static final int SITE_MERGE_DISTANCE = 16;

    public static final int MAX_SHEETS = 10;
    public static final int MAX_SHEET_STEPS = 60;

    public enum Chapter { SUBSTANCES, REACTIONS, CHARGES, SHEETS, SITES, READINGS, CRAFTS }

    /** 一炉：设备、装料（物质 id → mol）、最高火色、时长（秒）、产物成色、产物主金属的重量百分数。 */
    public record Charge(String device, Map<String, Double> charge, String peakColour, int seconds, String product,
            double purityPercent) {
        public Charge {
            charge = Collections.unmodifiableMap(new TreeMap<>(charge));
        }
    }

    public record Site(String type, String dimension, int x, int y, int z) {
        boolean near(Site other) {
            return type.equals(other.type) && dimension.equals(other.dimension)
                    && Math.abs(x - other.x) <= SITE_MERGE_DISTANCE && Math.abs(y - other.y) <= SITE_MERGE_DISTANCE
                    && Math.abs(z - other.z) <= SITE_MERGE_DISTANCE;
        }
    }

    /**
     * 什么时候、在哪里、对着什么：读数、取样、化验单都要写明这三样，不然两条读数没法比。
     *
     * @param clock   世界的钟，刻；没记是 −1
     * @param subject 量的是什么（语言键）；没有写空
     * @param heat    那座炉子的第几炉；不是炉子为 0
     */
    public record Stamp(long clock, String dimension, int x, int y, int z, String subject, int heat) {
        public static final Stamp NONE = new Stamp(-1, "", 0, 0, 0, "", 0);

        public boolean known() {
            return clock >= 0;
        }

        boolean samePlace(Stamp other) {
            return x == other.x && y == other.y && z == other.z && dimension.equals(other.dimension) && subject.equals(other.subject);
        }

        /** 第几天，从 1 数。 */
        public long day() {
            return clock / 24000 + 1;
        }

        /** 几点几分：太阳钟，0 刻是清晨六点。 */
        public String hour() {
            long minutes = (clock % 24000) * 60 / 1000 + 6 * 60;
            return String.format(java.util.Locale.ROOT, "%d:%02d", minutes / 60 % 24, minutes % 60);
        }
    }

    /** 一次仪器读数：仪器 id、语言键、参数，和在什么时候、什么地方量的。 */
    public record Reading(String instrument, String key, List<String> args, Stamp stamp) {
        public Reading {
            args = List.copyOf(args);
        }

        public Reading(String instrument, String key, List<String> args) {
            this(instrument, key, args, Stamp.NONE);
        }
    }

    /** 抄下的一张配料单：设备的语言键、全程秒数、逐步的操作（每步一个语言键和参数，instrument 为空）。 */
    public record Sheet(String device, int seconds, List<Reading> steps) {
        public Sheet {
            steps = List.copyOf(steps.size() > MAX_SHEET_STEPS ? steps.subList(0, MAX_SHEET_STEPS) : steps);
        }
    }

    /** 做成过的一门手艺：id、说法（语言键）、它让抄书人写得出哪些书（# 开头的是语言键）。 */
    public record Craft(String id, String text, List<String> books) {
        public Craft {
            books = List.copyOf(books);
        }
    }

    private final Map<String, Boolean> substances = new LinkedHashMap<>();
    private final Map<String, Set<String>> properties = new LinkedHashMap<>();
    private final Set<String> reactions = new LinkedHashSet<>();
    private final Deque<Charge> charges = new ArrayDeque<>();
    private final Deque<Sheet> sheets = new ArrayDeque<>();
    private final List<Site> sites = new ArrayList<>();
    private final Deque<Reading> readings = new ArrayDeque<>();
    private final Map<String, Craft> crafts = new LinkedHashMap<>();

    /** 见到一种物质。返回是否是新条目。 */
    public boolean sawSubstance(String id) {
        return substances.putIfAbsent(id, false) == null;
    }

    /** 做过相关化验：化学式从此可见。返回是否有变化。 */
    public boolean learnFormula(String id) {
        return !Boolean.TRUE.equals(substances.put(id, true));
    }

    public boolean knowsSubstance(String id) {
        return substances.containsKey(id);
    }

    public boolean knowsFormula(String id) {
        return Boolean.TRUE.equals(substances.get(id));
    }

    /** 性质栏随观察逐条填上（"遇水发热"）。 */
    public boolean noteProperty(String substanceId, String propertyKey) {
        sawSubstance(substanceId);
        return properties.computeIfAbsent(substanceId, id -> new LinkedHashSet<>()).add(propertyKey);
    }

    public Set<String> propertiesOf(String substanceId) {
        return Collections.unmodifiableSet(properties.getOrDefault(substanceId, Set.of()));
    }

    /** 亲手引发了一个反应。返回是否是新条目。 */
    public boolean causedReaction(String id) {
        return reactions.add(id);
    }

    public boolean knowsReaction(String id) {
        return reactions.contains(id);
    }

    /** 方程式要到两边物质的化学式都已知才显示。 */
    public boolean equationVisible(Collection<String> substanceIds) {
        for (String id : substanceIds) {
            if (!knowsFormula(id)) {
                return false;
            }
        }
        return true;
    }

    /** 记一炉；只留最近 20 炉，新的在前。 */
    public void logCharge(Charge charge) {
        charges.addFirst(charge);
        while (charges.size() > MAX_CHARGES) {
            charges.removeLast();
        }
    }

    /** 记一张配料单；只留最近 10 张，新的在前。 */
    public void logSheet(Sheet sheet) {
        sheets.addFirst(sheet);
        while (sheets.size() > MAX_SHEETS) {
            sheets.removeLast();
        }
    }

    /** 记一个矿点；附近已有同类矿点时不重复记。 */
    public boolean markSite(Site site) {
        for (Site known : sites) {
            if (known.near(site)) {
                return false;
            }
        }
        sites.add(site);
        if (sites.size() > MAX_SITES) {
            sites.remove(0);
        }
        return true;
    }

    /** 同一只表前站着看，数没变就不再抄一遍；隔了一分钟再看的照记：没变也是一条读数。 */
    public void addReading(Reading reading) {
        Reading last = readings.peekFirst();
        if (last != null && last.instrument().equals(reading.instrument()) && last.key().equals(reading.key()) && last.args().equals(reading.args())
                && last.stamp().samePlace(reading.stamp()) && Math.abs(reading.stamp().clock() - last.stamp().clock()) < 1200) return;
        readings.addFirst(reading);
        while (readings.size() > MAX_READINGS) {
            readings.removeLast();
        }
    }

    /** 记下一门手艺；记过的换成新的说法。 */
    public void wroteDown(Craft craft) {
        crafts.put(craft.id(), craft);
    }

    public List<Craft> crafts() {
        return List.copyOf(crafts.values());
    }

    public List<String> substances() {
        return List.copyOf(substances.keySet());
    }

    public List<String> reactions() {
        return List.copyOf(reactions);
    }

    public List<Charge> charges() {
        return List.copyOf(charges);
    }

    public List<Sheet> sheets() {
        return List.copyOf(sheets);
    }

    public List<Site> sites() {
        return List.copyOf(sites);
    }

    public List<Reading> readings() {
        return List.copyOf(readings);
    }

    public int size(Chapter chapter) {
        return switch (chapter) {
            case SUBSTANCES -> substances.size();
            case REACTIONS -> reactions.size();
            case CHARGES -> charges.size();
            case SHEETS -> sheets.size();
            case SITES -> sites.size();
            case READINGS -> readings.size();
            case CRAFTS -> crafts.size();
        };
    }

    /** 有内容的章节；空章节不出现。 */
    public List<Chapter> chapters() {
        List<Chapter> present = new ArrayList<>();
        for (Chapter chapter : Chapter.values()) {
            if (size(chapter) > 0) {
                present.add(chapter);
            }
        }
        return present;
    }

    /** 该章按每页 perPage 条分成几页（至少 1）。 */
    public int pages(Chapter chapter, int perPage) {
        return Math.max(1, (size(chapter) + perPage - 1) / perPage);
    }

    public boolean isEmpty() {
        return chapters().isEmpty();
    }

    /** 用 other 的内容整体替换（死亡重生时复制）。 */
    public void copyFrom(NotebookData other) {
        substances.clear();
        substances.putAll(other.substances);
        properties.clear();
        other.properties.forEach((id, set) -> properties.put(id, new LinkedHashSet<>(set)));
        reactions.clear();
        reactions.addAll(other.reactions);
        charges.clear();
        charges.addAll(other.charges);
        sheets.clear();
        sheets.addAll(other.sheets);
        sites.clear();
        sites.addAll(other.sites);
        readings.clear();
        readings.addAll(other.readings);
        crafts.clear();
        crafts.putAll(other.crafts);
    }

    public NotebookData copy() {
        NotebookData copy = new NotebookData();
        copy.copyFrom(this);
        return copy;
    }

    /** 存档用：按插入顺序恢复时保持旧的在前。 */
    public void restoreCharge(Charge charge) {
        charges.addLast(charge);
    }

    public void restoreSheet(Sheet sheet) {
        sheets.addLast(sheet);
    }

    public void restoreReading(Reading reading) {
        readings.addLast(reading);
    }

    public void restoreSite(Site site) {
        sites.add(site);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof NotebookData data && substances.equals(data.substances)
                && new ArrayList<>(substances.keySet()).equals(new ArrayList<>(data.substances.keySet()))
                && properties.equals(data.properties) && reactions.equals(data.reactions)
                && charges().equals(data.charges()) && sheets().equals(data.sheets()) && sites.equals(data.sites) && readings().equals(data.readings())
                && crafts().equals(data.crafts());
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(substances, reactions, sites);
    }
}
