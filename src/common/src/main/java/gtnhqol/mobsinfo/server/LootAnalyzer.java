package gtnhqol.mobsinfo.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns a loot table (as JSON) into the average number of each item per kill: GTNH's "chance".
 * A table is evaluated three times: a player kill at Looting 0, a kill with no player at Looting 0, and a player kill at
 * Looting 3. The first number is the chance, the second says "hard player-only", the third says "looting is applied".
 * Probabilities that depend on the mob, the weapon or the place (entity predicates and the like) count as 100 % and
 * leave a note for the tooltip. Pools whose entries are each gated by chance use the independent-gate approximation.
 */
public final class LootAnalyzer {

    /** What the analyzer needs from the game. */
    public interface Resolver {
        /** The table with this id, or null. */
        JsonObject table(String id);

        /** The item ids in this tag (without the leading #). */
        List<String> tag(String id);
    }

    public static final class Item {
        public final String id;
        /** The potion the stack holds, or empty. */
        public final String potion;
        /** Average count per kill: player kill, Looting 0. */
        public double base;
        /** The chance the item drops at all per kill (the count left out): what a fishing catch share needs. */
        public double baseProbability;
        /** Average count per kill when nobody with a player credit killed it. */
        public double noPlayer;
        /** Average count per kill with Looting 3. */
        public double looting3;
        /** Enchantment power when the stack is randomly enchanted, else -1. */
        public int enchant = -1;
        public boolean damage;
        /** Remaining durability range of a randomly damaged stack (0 to 1), or -1 when the table gives none. */
        public float damageMin = -1, damageMax = -1;
        public final Set<String> notes = new LinkedHashSet<>();

        Item(String key) {
            int hash = key.indexOf('#');
            this.id = hash < 0 ? key : key.substring(0, hash);
            this.potion = hash < 0 ? "" : key.substring(hash + 1);
        }
    }

    private static final class Ctx {
        final int looting;
        final boolean player;
        final boolean collectNotes;

        Ctx(int looting, boolean player, boolean collectNotes) {
            this.looting = looting;
            this.player = player;
            this.collectNotes = collectNotes;
        }
    }

    private static final class Acc {
        double expected;
        double prob;
        int enchant = -1;
        boolean damage;
        float damageMin = -1, damageMax = -1;
        final Set<String> notes = new LinkedHashSet<>();
    }

    private static final class Leaf {
        String item; // null: nothing (empty entry)
        JsonObject sub; // a referenced table
        double weight = 1;
        double gate = 1;
        /** Only for a kill by one particular creature (a frog's froglight). */
        boolean special;
        double count = 1;
        String potion;
        int enchant = -1;
        boolean damage;
        float damageMin = -1, damageMax = -1;
        final Set<String> notes = new LinkedHashSet<>();
    }

    private final Resolver resolver;

    public LootAnalyzer(Resolver resolver) {
        this.resolver = resolver;
    }

    public List<Item> analyze(JsonObject table) {
        oldNames(table);
        Map<String, Item> items = new LinkedHashMap<>();
        run(table, new Ctx(0, true, true), items, 0);
        run(table, new Ctx(0, false, false), items, 1);
        run(table, new Ctx(3, true, false), items, 2);
        return new ArrayList<>(items.values());
    }

    private void run(JsonObject table, Ctx ctx, Map<String, Item> items, int slot) {
        Map<String, Acc> acc = new LinkedHashMap<>();
        evalTable(table, ctx, 1.0, acc, 0);
        for (Map.Entry<String, Acc> e : acc.entrySet()) {
            Item it = items.computeIfAbsent(e.getKey(), Item::new);
            Acc a = e.getValue();
            if (slot == 0) {
                it.base = a.expected;
                it.baseProbability = a.prob;
            }
            else if (slot == 1) it.noPlayer = a.expected;
            else it.looting3 = a.expected;
            if (a.enchant >= 0) it.enchant = a.enchant;
            it.damage |= a.damage;
            if (a.damageMin >= 0) {
                it.damageMin = a.damageMin;
                it.damageMax = a.damageMax;
            }
            if (slot == 0) it.notes.addAll(a.notes);
        }
    }

    private void evalTable(JsonObject table, Ctx ctx, double scale, Map<String, Acc> out, int depth) {
        if (depth > 8 || table == null) return;
        JsonArray pools = array(table, "pools");
        JsonArray tableFunctions = array(table, "functions");
        for (JsonElement pe : pools) {
            if (pe.isJsonObject()) evalPool(pe.getAsJsonObject(), tableFunctions, ctx, scale, out, depth);
        }
    }

    private void evalPool(JsonObject pool, JsonArray tableFunctions, Ctx ctx, double scale, Map<String, Acc> out, int depth) {
        Set<String> notes = new LinkedHashSet<>();
        double pc = prob(array(pool, "conditions"), ctx, notes);
        if (pc <= 0) return;
        double rolls = mean(pool.get("rolls"), 1);
        List<Leaf> leaves = new ArrayList<>();
        for (JsonElement ee : array(pool, "entries")) {
            if (ee.isJsonObject()) expand(ee.getAsJsonObject(), ctx, 1.0, leaves, array(pool, "functions"), tableFunctions, depth);
        }
        for (int i = 0; i < leaves.size(); i++) {
            Leaf l = leaves.get(i);
            if (l.gate <= 0 || (l.item == null && l.sub == null)) continue;
            double others = 0;
            for (int j = 0; j < leaves.size(); j++) {
                // an entry for one killer only does not compete for an ordinary kill, nor the reverse
                if (j != i && !l.special && !leaves.get(j).special) others += leaves.get(j).gate * leaves.get(j).weight;
            }
            double denom = l.weight + others;
            double sel = denom <= 0 ? 0 : l.gate * l.weight / denom;
            double k = scale * pc * rolls * sel;
            if (l.sub != null) {
                evalTable(l.sub, ctx, k, out, depth + 1);
            } else if (l.count > 0) {
                Acc a = out.computeIfAbsent(l.potion == null ? l.item : l.item + "#" + l.potion, x -> new Acc());
                a.expected += k * l.count;
                a.prob += k;
                if (l.enchant >= 0) a.enchant = l.enchant;
                a.damage |= l.damage;
                if (l.damageMin >= 0) {
                    a.damageMin = l.damageMin;
                    a.damageMax = l.damageMax;
                }
                if (ctx.collectNotes) {
                    a.notes.addAll(notes);
                    a.notes.addAll(l.notes);
                }
            }
        }
    }

    private void expand(JsonObject entry, Ctx ctx, double gate, List<Leaf> leaves, JsonArray poolFunctions,
            JsonArray tableFunctions, int depth) {
        String type = bare(string(entry, "type", "item"));
        Set<String> notes = new LinkedHashSet<>();
        double g = gate * prob(array(entry, "conditions"), ctx, notes);
        if (g <= 0) return;
        switch (type) {
            case "alternatives" -> {
                double remaining = g;
                for (JsonElement ce : array(entry, "children")) {
                    if (!ce.isJsonObject()) continue;
                    JsonObject child = ce.getAsJsonObject();
                    double p = prob(array(child, "conditions"), ctx, new LinkedHashSet<>());
                    expand(child, ctx, remaining, leaves, poolFunctions, tableFunctions, depth);
                    remaining *= 1 - p;
                }
            }
            case "group" -> {
                for (JsonElement ce : array(entry, "children")) {
                    if (ce.isJsonObject()) expand(ce.getAsJsonObject(), ctx, g, leaves, poolFunctions, tableFunctions, depth);
                }
            }
            case "sequence" -> {
                double chain = g;
                for (JsonElement ce : array(entry, "children")) {
                    if (!ce.isJsonObject()) continue;
                    JsonObject child = ce.getAsJsonObject();
                    expand(child, ctx, chain, leaves, poolFunctions, tableFunctions, depth);
                    chain *= prob(array(child, "conditions"), ctx, new LinkedHashSet<>());
                }
            }
            case "item", "tag", "loot_table", "empty", "dynamic" -> {
                double weight = Math.max(0, mean(entry.get("weight"), 1));
                Leaf base = new Leaf();
                base.gate = g;
                for (JsonElement ce : array(entry, "conditions")) {
                    if (ce.isJsonObject()) base.special |= oneKiller(ce.getAsJsonObject());
                }
                base.weight = weight;
                base.notes.addAll(notes);
                if (type.equals("item")) {
                    base.item = fullId(string(entry, "name", "minecraft:air"));
                } else if (type.equals("loot_table")) {
                    JsonElement v = entry.has("value") ? entry.get("value") : entry.get("name");
                    base.sub = v != null && v.isJsonPrimitive() ? oldNames(resolver.table(fullId(v.getAsString()))) : null;
                } else if (type.equals("tag")) {
                    List<String> members = resolver.tag(fullId(string(entry, "name", "")));
                    boolean expandTag = entry.has("expand") && entry.get("expand").getAsBoolean();
                    if (members.isEmpty()) return;
                    for (String m : members) {
                        Leaf l = copy(base);
                        l.item = m;
                        if (!expandTag) l.weight = weight / members.size();
                        applyFunctions(l, entry, poolFunctions, tableFunctions, ctx);
                        leaves.add(l);
                    }
                    return;
                }
                applyFunctions(base, entry, poolFunctions, tableFunctions, ctx);
                leaves.add(base);
            }
            default -> {
            }
        }
    }

    private static Leaf copy(Leaf b) {
        Leaf l = new Leaf();
        l.gate = b.gate;
        l.special = b.special;
        l.weight = b.weight;
        l.notes.addAll(b.notes);
        return l;
    }

    private void applyFunctions(Leaf leaf, JsonObject entry, JsonArray poolFunctions, JsonArray tableFunctions, Ctx ctx) {
        leaf.count = 1;
        for (JsonArray list : new JsonArray[] {array(entry, "functions"), poolFunctions, tableFunctions}) {
            for (JsonElement fe : list) {
                if (!fe.isJsonObject()) continue;
                JsonObject f = fe.getAsJsonObject();
                double p = prob(array(f, "conditions"), ctx, leaf.notes);
                if (p <= 0) continue;
                String type = bare(string(f, "function", ""));
                double before = leaf.count;
                switch (type) {
                    case "set_count" -> {
                        boolean add = f.has("add") && f.get("add").getAsBoolean();
                        // a roll below zero gives no items, so average the rolls after clamping them
                        double m = add ? mean(f.get("count"), 1) : positiveMean(f.get("count"), 1);
                        double now = add ? leaf.count + m : m;
                        leaf.count = before + (now - before) * p;
                    }
                    case "looting_enchant", "enchanted_count_increase" -> {
                        double m = mean(f.get("count"), 0) * ctx.looting;
                        double limit = f.has("limit") ? f.get("limit").getAsDouble() : 0;
                        if (limit > 0 && m > limit) m = limit;
                        leaf.count = before + m * p;
                    }
                    case "enchant_with_levels" -> leaf.enchant = (int) Math.max(1, mean(f.get("levels"), 20));
                    case "enchant_randomly" -> leaf.enchant = 20;
                    case "set_potion" -> leaf.potion = fullId(string(f, "id", ""));
                    case "set_nbt" -> {
                        // 1.20.1 names a potion in the tag: {Potion:"minecraft:slowness"}
                        var m = java.util.regex.Pattern.compile("Potion:\\s*\"([^\"]+)\"").matcher(string(f, "tag", ""));
                        if (m.find()) leaf.potion = fullId(m.group(1));
                    }
                    case "set_damage" -> {
                        leaf.damage = true;
                        JsonElement d = f.get("damage");
                        if (d != null && d.isJsonPrimitive()) {
                            leaf.damageMin = leaf.damageMax = d.getAsFloat();
                        } else if (d != null && d.isJsonObject()) {
                            leaf.damageMin = (float) mean(d.getAsJsonObject().get("min"), 0);
                            leaf.damageMax = (float) mean(d.getAsJsonObject().get("max"), 1);
                        }
                    }
                    default -> {
                    }
                }
            }
        }
    }

    // ---- conditions ----

    private double prob(JsonArray conditions, Ctx ctx, Set<String> notes) {
        double p = 1;
        for (JsonElement ce : conditions) {
            if (ce.isJsonObject()) p *= condition(ce.getAsJsonObject(), ctx, notes);
        }
        return p;
    }

    private double condition(JsonObject c, Ctx ctx, Set<String> notes) {
        String type = bare(string(c, "condition", ""));
        switch (type) {
            case "random_chance":
                return clamp(mean(c.get("chance"), 1));
            case "random_chance_with_looting":
                return clamp(mean(c.get("chance"), 0) + ctx.looting * mean(c.get("looting_multiplier"), 0));
            case "random_chance_with_enchanted_bonus": {
                if (ctx.looting <= 0) return clamp(mean(c.get("unenchanted_chance"), 0));
                JsonElement ec = c.get("enchanted_chance");
                if (ec != null && ec.isJsonObject() && bare(string(ec.getAsJsonObject(), "type", "")).equals("linear")) {
                    JsonObject l = ec.getAsJsonObject();
                    return clamp(mean(l.get("base"), 0) + mean(l.get("per_level_above_first"), 0) * (ctx.looting - 1));
                }
                return clamp(mean(ec, 0));
            }
            case "killed_by_player":
            case "killed_by_player_or_pets":
                return ctx.player ? 1 : 0;
            case "inverted": {
                JsonElement t = c.get("term");
                if (t == null || !t.isJsonObject()) return 1;
                if (oneKiller(t.getAsJsonObject())) return 1; // an ordinary kill is not by that creature
                Set<String> inner = new LinkedHashSet<>();
                double q = condition(t.getAsJsonObject(), new Ctx(ctx.looting, ctx.player, true), inner);
                // "not <something unknown>" is as unknown as the thing itself: it counts, with the same note
                if (inner.isEmpty()) return 1 - q;
                if (ctx.collectNotes) notes.addAll(inner);
                return 1;
            }
            case "any_of": {
                double none = 1;
                for (JsonElement t : array(c, "terms")) {
                    if (t.isJsonObject()) none *= 1 - condition(t.getAsJsonObject(), ctx, notes);
                }
                return 1 - none;
            }
            case "all_of": {
                double all = 1;
                for (JsonElement t : array(c, "terms")) {
                    if (t.isJsonObject()) all *= condition(t.getAsJsonObject(), ctx, notes);
                }
                return all;
            }
            case "survives_explosion":
            case "": 
                return 1;
            case "table_bonus": {
                JsonArray chances = array(c, "chances");
                return chances.isEmpty() ? 1 : clamp(chances.get(Math.min(ctx.looting, chances.size() - 1)).getAsDouble());
            }
            default:
                // a predicate on anyone but the mob itself is about the killer (the creeper's music discs)
                if (type.equals("entity_properties") && !string(c, "entity", "this").equals("this")) type = "killer";
                if (ctx.collectNotes) notes.add("mobsinfo.note." + type);
                return 1;
        }
    }

    /** A damage source condition that names a creature other than the player as the killer. */
    private static boolean oneKiller(JsonObject c) {
        if (!bare(string(c, "condition", "")).equals("damage_source_properties")) return false;
        JsonElement p = c.get("predicate");
        if (p == null || !p.isJsonObject()) return false;
        JsonElement source = p.getAsJsonObject().get("source_entity");
        if (source == null || !source.isJsonObject()) return false;
        JsonObject entity = source.getAsJsonObject();
        // 26.2 renamed the field
        String type = bare(string(entity, "minecraft:entity_type", string(entity, "type", "")));
        return !type.isEmpty() && !type.equals("player");
    }

    // ---- JSON helpers ----

    /**
     * Rewrites a 26.3 table in the older spelling the analysis reads: "modifier" is "functions", a single "condition"
     * is "conditions", and a function or condition names itself with its own key, not "type". Older tables pass as
     * they are.
     */
    private static JsonObject oldNames(JsonObject table) {
        if (table != null) rename(table);
        return table;
    }

    private static void rename(JsonElement e) {
        if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(LootAnalyzer::rename);
            return;
        }
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        // a tag entry names its tag "items" now, with a leading '#'
        JsonElement items = o.get("items");
        if (items != null && items.isJsonPrimitive() && !o.has("name")
                && string(o, "type", "").endsWith("tag")) {
            o.addProperty("name", items.getAsString().replaceFirst("^#", ""));
        }
        JsonElement modifier = o.get("modifier");
        if (modifier != null && (modifier.isJsonObject() || modifier.isJsonArray())) {
            o.remove("modifier");
            o.add("functions", named(modifier, "function"));
        }
        JsonElement condition = o.get("condition");
        if (condition != null && (condition.isJsonObject() || condition.isJsonArray())) {
            o.remove("condition");
            o.add("conditions", named(condition, "condition"));
        }
        JsonElement term = o.get("term");
        if (term != null) named(term, "condition");
        JsonElement terms = o.get("terms");
        if (terms != null) named(terms, "condition");
        for (Map.Entry<String, JsonElement> child : o.entrySet()) rename(child.getValue());
    }

    private static JsonArray named(JsonElement one, String key) {
        JsonArray list = new JsonArray();
        if (one.isJsonArray()) list = one.getAsJsonArray();
        else list.add(one);
        for (JsonElement e : list) {
            if (e.isJsonObject() && !e.getAsJsonObject().has(key) && e.getAsJsonObject().has("type")) {
                e.getAsJsonObject().addProperty(key, e.getAsJsonObject().get("type").getAsString());
            }
        }
        return list;
    }

    /** The average of max(0, n) over the whole numbers a uniform provider rolls; other providers as {@link #mean}. */
    static double positiveMean(JsonElement e, double def) {
        if (e != null && e.isJsonObject() && bare(string(e.getAsJsonObject(), "type", "uniform")).equals("uniform")
                && e.getAsJsonObject().has("min")) {
            long min = Math.round(mean(e.getAsJsonObject().get("min"), 0));
            long max = Math.round(mean(e.getAsJsonObject().get("max"), 0));
            if (min < 0 && max >= min) {
                double sum = 0;
                for (long n = min; n <= max; n++) sum += Math.max(0, n);
                return sum / (max - min + 1);
            }
        }
        return Math.max(0, mean(e, def));
    }

    /** The average of a number provider (a number or an object with a type). */
    static double mean(JsonElement e, double def) {
        if (e == null || e.isJsonNull()) return def;
        if (e.isJsonPrimitive()) {
            try {
                return e.getAsDouble();
            } catch (NumberFormatException ex) {
                return def;
            }
        }
        if (!e.isJsonObject()) return def;
        JsonObject o = e.getAsJsonObject();
        String type = bare(string(o, "type", "constant"));
        switch (type) {
            case "constant":
                return mean(o.get("value"), def);
            case "uniform":
                return (mean(o.get("min"), 0) + mean(o.get("max"), 0)) / 2;
            case "binomial":
                return mean(o.get("n"), 0) * mean(o.get("p"), 0);
            case "linear":
                return mean(o.get("base"), 0);
            default:
                return def;
        }
    }

    private static double clamp(double p) {
        return Math.max(0, Math.min(1, p));
    }

    private static JsonArray array(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
    }

    private static String string(JsonObject o, String key, String def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    private static String bare(String id) {
        int i = id.indexOf(':');
        return i < 0 ? id : id.substring(i + 1);
    }

    private static String fullId(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }
}
