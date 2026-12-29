package gtnhqol.mobsinfo.client;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.Stacks;
import gtnhqol.mobsinfo.data.SyncData;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * One Mob Info page: the data of a mob and its layout, computed the way GTNH's MobHandler computes it.
 * Positions are in the 168 px wide cell, origin at the cell's top left.
 */
public final class MobPage implements Zoom.Target {

    public static final int WIDTH = 168;
    public static final int COLOR_DEFAULT = 0xFF555555;
    public static final int COLOR_DANGER = 0xFFFF0000;
    public static final int COLOR_BOSS = 0xFFD68F00;
    public static final int COLOR_POSITIVE = 0xFF005500;

    private static final int ITEMS_PER_ROW = 8, ITEM_X = 18, ITEM_Y = 18, NEXT_ROW = 35, ITEMS_Y_MIN = 83;

    /** A line of text at a position. */
    public record Line(String text, int x, int y, int color) {}

    /** One drop cell. */
    public record Cell(ItemStack stack, int x, int y, SyncData.Drop drop) {}

    /** The text of the page for one state of the Shift key. */
    public static final class TextLayout {
        public final List<Line> lines = new ArrayList<>();
        public int itemsYStart;
        /** The "still counting" line of a pending page, and the line that takes its place once the count is in. */
        public final List<Line> counting = new ArrayList<>(), counted = new ArrayList<>();
        /** The hover rectangle of the spawn line: x, y, width, height; null when there is none. */
        public int[] spawnRect;
        public List<String> spawnTip = List.of();
    }

    public final SyncData.Mob mob;
    public final boolean unlocked;
    public final EntityType<?> type;
    public final String name;
    public final String modName;
    public final TextLayout plain;
    /** The Shift text without and with the registry id line (F3+H). */
    private final TextLayout shiftedPlain, shiftedAdvanced;
    public final List<Cell> cells = new ArrayList<>();
    /** The y of every drop-row strip (the strip is drawn at x = 6) and the category title lines. */
    public final List<Integer> stripYs = new ArrayList<>();
    public final List<Line> titles = new ArrayList<>();
    public final int height;
    private LivingEntity entity;
    /** How many times drawing the mob failed; the category logs the first. */
    public int previewFailed;
    /** The zoom of each mob's preview, kept for the session while its pages are rebuilt (GTNH previewZooms). */
    private static final java.util.Map<String, Float> ZOOMS = new java.util.HashMap<>();

    @Override
    public float zoom() {
        return ZOOMS.getOrDefault(mob.id, 1f);
    }

    @Override
    public void zoom(float zoom) {
        ZOOMS.put(mob.id, zoom);
    }

    public MobPage(SyncData.Mob mob, boolean unlocked, Set<String> allPlaces) {
        this.mob = mob;
        this.unlocked = unlocked;
        this.type = BuiltInRegistries.ENTITY_TYPE.getOptional(MobsInfo.parse(mob.id)).orElse(null);
        this.name = type == null ? mob.id : type.getDescription().getString();
        String ns = mob.id.substring(0, Math.max(0, mob.id.indexOf(':')));
        this.modName = ns.equals("minecraft") ? "Minecraft" : MobsInfo.modName.apply(ns);
        this.plain = text(allPlaces, false, false);
        this.shiftedPlain = text(allPlaces, true, false);
        this.shiftedAdvanced = text(allPlaces, true, true);
        // a locked page's second line starts at 103, below the 105 of the background
        this.height = unlocked ? drops() + Math.max(0, shiftedAdvanced.itemsYStart - plain.itemsYStart) : 115;
    }

    /** The text while Shift is held; F3+H is read every frame, as GTNH does. */
    public TextLayout shifted() {
        return advancedTooltips() ? shiftedAdvanced : shiftedPlain;
    }

    /** How far the drops move down while Shift is held, when the Shift text is taller. */
    public int shiftDown() {
        return unlocked ? shifted().itemsYStart - plain.itemsYStart : 0;
    }

    public LivingEntity entity() {
        if (entity == null && type != null) {
            net.minecraft.world.level.Level level = Minecraft.getInstance().level;
            if (level != null) {
                try {
                    //#if >=26.2
                    // ignoring the spawn checks: on Peaceful they refuse every hostile mob
                    var e = type.create(level, new net.minecraft.world.entity.EntitySpawnRequest(
                            net.minecraft.world.entity.EntitySpawnReason.LOAD, true));
                    //#elif >=26.1.2
                    var e = type.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
                    //#else
                    var e = type.create(level);
                    //#endif
                    if (e instanceof LivingEntity le) {
                        Stacks.size(le);
                        entity = EntityPreview.ready(le);
                    }
                } catch (RuntimeException | LinkageError ex) {
                    entity = null;
                }
            }
        }
        return entity;
    }

    private TextLayout text(Set<String> allPlaces, boolean shift, boolean advanced) {
        TextLayout t = new TextLayout();
        int y = 7, ys = 10, x = 57;
        List<String> nameLines = wrap(name, WIDTH - x);
        for (int i = 0; i < nameLines.size(); i++) {
            t.lines.add(new Line((i > 0 ? " " : "") + nameLines.get(i), x, y + ys * i, COLOR_DEFAULT));
        }
        y += ys * nameLines.size() - ys;
        if (advanced) t.lines.add(new Line(mob.id, x, y += ys, COLOR_DEFAULT));
        t.lines.add(new Line(I18n.get("mobsinfo.mobhandler.mod") + modName, x, y += ys, COLOR_DEFAULT));
        if (!unlocked) {
            t.itemsYStart = ITEMS_Y_MIN;
            int cx = WIDTH / 2;
            t.lines.add(new Line(I18n.get("mobsinfo.mobhandler.locked"), cx - Gfx.width(I18n.get("mobsinfo.mobhandler.locked")) / 2, 93, COLOR_DEFAULT));
            t.lines.add(new Line(I18n.get("mobsinfo.mobhandler.locked_1"), cx - Gfx.width(I18n.get("mobsinfo.mobhandler.locked_1")) / 2, 103, COLOR_DEFAULT));
            return t;
        }
        t.lines.add(new Line(I18n.get("mobsinfo.mobhandler.max_health") + fmt(mob.maxHealth), x, y += ys, COLOR_DEFAULT));
        if (mob.boss) {
            t.lines.add(new Line(ChatFormatting.BOLD + I18n.get("mobsinfo.mobhandler.boss"), x, y += ys, COLOR_BOSS));
        }
        if (mob.peaceful) {
            t.lines.add(new Line(I18n.get("mobsinfo.mobhandler.peaceful_allowed"), x, y += ys, COLOR_POSITIVE));
        }
        int possible = allPlaces.size();
        int n = mob.spawns.size();
        if (n > 0) {
            if (n >= possible && !shift) {
                t.lines.add(new Line(I18n.get("mobsinfo.mobhandler.spawns_everywhere"), x, y += ys, COLOR_DEFAULT));
            } else if (n < possible / 2 || shift) {
                String s = I18n.get("mobsinfo.mobhandler.spawns_in", n);
                t.lines.add(new Line(ChatFormatting.UNDERLINE + s, x, y += ys, COLOR_DEFAULT));
                t.spawnRect = new int[] {x, y, Gfx.width(s), 8};
                t.spawnTip = places(mob.spawns);
            } else {
                String s = I18n.get("mobsinfo.mobhandler.spawns_not_in", possible - n);
                List<String> w = wrap(ChatFormatting.UNDERLINE + s, WIDTH - x);
                for (int i = 0; i < w.size(); i++) {
                    t.lines.add(new Line((i > 0 ? " " + ChatFormatting.UNDERLINE : "") + w.get(i), x, y + ys + ys * i, COLOR_DEFAULT));
                }
                y += ys * w.size();
                t.spawnRect = new int[] {x, y - ys, WIDTH - x, 18};
                List<String> others = new ArrayList<>();
                for (String p : allPlaces) if (!mob.spawns.contains(p)) others.add(p);
                t.spawnTip = places(others);
            }
        }
        if (mob.pending) {
            for (String s : wrap(I18n.get("mobsinfo.mobhandler.counting"), WIDTH - x)) {
                t.counting.add(new Line(s, x, y + ys * (t.counting.size() + 1), COLOR_DEFAULT));
            }
            for (String s : wrap(I18n.get("mobsinfo.mobhandler.counted"), WIDTH - x)) {
                t.counted.add(new Line(s, x, y + ys * (t.counted.size() + 1), COLOR_POSITIVE));
            }
            y += ys * Math.max(t.counting.size(), t.counted.size());
        }
        y += ys;
        t.itemsYStart = Math.max(y, ITEMS_Y_MIN);
        return t;
    }

    /** Lays the drops out like MobHandler.addRecipe and returns the cell height. */
    private int drops() {
        int ys = plain.itemsYStart;
        int xorigin = 7, xoffset = xorigin, yoffset = 12;
        int[] counts = new int[3];
        int last = -1;
        for (SyncData.Drop d : mob.drops) {
            Item known = BuiltInRegistries.ITEM.getOptional(MobsInfo.parse(d.item)).orElse(null);
            if (known == null) continue;
            if (last == d.type) {
                xoffset += ITEM_X;
                if (xoffset >= xorigin + ITEM_X * ITEMS_PER_ROW) {
                    xoffset = xorigin;
                    yoffset += ITEM_Y;
                }
            }
            if (last != -1 && last != d.type) {
                xoffset = xorigin;
                yoffset += NEXT_ROW;
            }
            last = d.type;
            counts[d.type]++;
            Item item = BuiltInRegistries.ITEM.getOptional(MobsInfo.parse(d.item)).orElse(null);
            if (item == null) continue;
            cells.add(new Cell(Stacks.of(item, d.count, d.potion), xoffset, yoffset + ys, d));
        }
        String[] keys = {"normal_drops", "rare_drops", "additional_drops"};
        int y = ys;
        for (int c = 0; c < 3; c++) {
            if (counts[c] == 0) continue;
            titles.add(new Line(I18n.get("mobsinfo.mobhandler." + keys[c]), 6, y, COLOR_DEFAULT));
            for (int i = 0; i < (counts[c] - 1) / ITEMS_PER_ROW + 1; i++) stripYs.add(y + 11 + 18 * i);
            y += NEXT_ROW + ((counts[c] - 1) / ITEMS_PER_ROW) * 18;
        }
        return Math.max(105, yoffset + ys + 30);
    }

    private static List<String> places(List<String> ids) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            String kind = id.substring(0, 1);
            String rest = id.substring(2);
            if (kind.equals("b")) {
                int c = rest.indexOf(':');
                String key = "biome." + rest.substring(0, c) + "." + rest.substring(c + 1);
                out.add(I18n.get("mobsinfo.spawninfo.biome") + (net.minecraft.locale.Language.getInstance().has(key) ? I18n.get(key) : rest));
            } else if (kind.equals("s")) {
                out.add(I18n.get("mobsinfo.spawninfo.structure") + rest);
            } else {
                out.add(I18n.get("mobsinfo.spawninfo.event") + rest);
            }
        }
        return out;
    }

    private static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        Gfx.font().getSplitter().splitLines(text, width, Style.EMPTY).forEach(t -> out.add(
                //#if 26.4
                t.getString(4096)
                //#else
                t.getString()
                //#endif
        ));
        if (out.isEmpty()) out.add("");
        return out;
    }

    public static boolean advancedTooltips() {
        return Minecraft.getInstance().options.advancedItemTooltips;
    }

    private static String fmt(float f) {
        return Float.toString(f);
    }

    /** A condition note's text. */
    public static String note(String key) {
        if (net.minecraft.locale.Language.getInstance().has(key)) return I18n.get(key);
        // anything else is a line written in the overrides file
        return key.startsWith("mobsinfo.note.") ? I18n.get("mobsinfo.note.unknown", key.replace("mobsinfo.note.", ""))
                : key;
    }

    /** The lines under an item's own tooltip (MobPositionedStack's extraTooltip). */
    public List<String> dropTooltip(SyncData.Drop d) {
        List<String> out = new ArrayList<>();
        double pct = d.chance / 100.0;
        out.add("\u00a7r" + (d.chance == 0
                // the translated chance line with "<0.01" for the number; the line brings its own percent sign
                ? String.format(Gfx.text("mobsinfo.mobhandler.chance").replace("%.2f", "%s"), "<0.01")
                : I18n.get("mobsinfo.mobhandler.chance", Gfx.percent(pct))));
        // GTNH's chance modifier lines (the slime and magma cube size rule) come right under the chance
        for (String n : d.notes) if (n.startsWith("mobsinfo.extras.")) out.add("\u00a7r" + I18n.get(n));
        if (d.lootable) out.add("\u00a7r" + I18n.get("mobsinfo.mobhandler.lootable"));
        if (d.playerOnly) out.add("\u00a7r" + I18n.get("mobsinfo.mobhandler.player_only"));
        for (String n : d.notes) if (!n.startsWith("mobsinfo.extras.")) out.add(note(n));
        out.add("\u00a7r" + I18n.get("mobsinfo.mobhandler.average_reminder"));
        return out;
    }
}
