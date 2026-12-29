package gtnhqol.mobsinfo.client;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.Stacks;
import gtnhqol.mobsinfo.data.SyncData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
//#if >=26.1.2
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.npc.villager.Villager;
//#else
import net.minecraft.world.entity.npc.Villager;
//#endif

/** One Villager Trades page: a profession and its trade grid (GTNH VillagerTradesHandler). */
public final class VillagerPage implements Zoom.Target {

    public record Cell(ItemStack in1, ItemStack in2, ItemStack out, int x, int y, int stripX, int stripY, SyncData.Trade trade) {}

    public final SyncData.Villager villager;
    public final String name;
    public final String modName;
    public final List<Cell> cells = new ArrayList<>();
    /** The y of the first trade row. */
    public static final int TRADES_Y = 12 + 83;
    /**
     * The trade rows the screen has room for right now; {@link Integer#MAX_VALUE} where the viewer scrolls itself. Plain
     * JEI has no scroll bar of its own, so there a page shows this many rows and the wheel moves them.
     */
    public static java.util.function.IntSupplier fit = () -> Integer.MAX_VALUE;

    private final int fullHeight, rows;
    /**
     * The rows the layout JEI made last has room for. It keeps a layout through a window resize, so a page shows no more
     * than this, and fewer if the window has since shrunk.
     */
    private int shown = -1;
    private int scroll;
    private LivingEntity entity;
    public int previewFailed;
    /** The zoom of each profession's preview, kept for the session while the pages are rebuilt. */
    private static final java.util.Map<String, Float> ZOOMS = new java.util.HashMap<>();

    @Override
    public float zoom() {
        return ZOOMS.getOrDefault(villager.profession, 1f);
    }

    @Override
    public void zoom(float zoom) {
        ZOOMS.put(villager.profession, zoom);
    }

    public VillagerPage(SyncData.Villager v) {
        this.villager = v;
        String ns = v.profession.substring(0, Math.max(0, v.profession.indexOf(':')));
        String path = v.profession.substring(v.profession.indexOf(':') + 1);
        String key = "entity." + ns + ".villager." + path;
        this.name = net.minecraft.locale.Language.getInstance().has(key) ? I18n.get(key)
                : Character.toUpperCase(path.charAt(0)) + path.substring(1).replace('_', ' ');
        this.modName = ns.equals("minecraft") ? "Minecraft" : MobsInfo.modName.apply(ns);
        int x = 7, y = TRADES_Y;
        boolean second = false;
        for (SyncData.Trade t : v.trades) {
            ItemStack in1 = stack(t.in1, t.in1Count), out = stack(t.out, t.outCount);
            if (!t.outPotions.isEmpty()) out = Stacks.of(out.getItem(), t.outCount, t.outPotions.first());
            ItemStack in2 = t.in2.isEmpty() ? ItemStack.EMPTY : stack(t.in2, t.in2Count);
            if (!in1.isEmpty() && !out.isEmpty()) cells.add(new Cell(in1, in2, out, x, y, x - 1, y - 1, t));
            if (!second) {
                x += 59 + 20;
                second = true;
            } else {
                x = 7;
                y += 20;
                second = false;
            }
        }
        this.rows = (v.trades.size() + 1) / 2;
        this.fullHeight = y + 30;
    }

    /** The height a layout made now gets. */
    public int height() {
        int room = fit.getAsInt();
        return room == Integer.MAX_VALUE ? fullHeight : Math.min(fullHeight, TRADES_Y + 20 * Math.min(room, rows) + 10);
    }

    /** Called when JEI makes a layout of this page. */
    public void layOut() {
        shown = Math.min(fit.getAsInt(), rows);
    }

    public boolean scrolls() {
        return visibleRows() < rows;
    }

    public int visibleRows() {
        int now = Math.min(fit.getAsInt(), rows);
        return shown < 0 ? now : Math.min(shown, now);
    }

    public int rows() {
        return rows;
    }

    /** The first row shown; a window resize can leave less to scroll than before. */
    public int scroll() {
        return Math.min(scroll, rows - visibleRows());
    }

    /** One row per wheel notch. */
    public void scrollBy(int by) {
        scroll = Math.max(0, Math.min(rows - visibleRows(), scroll() + by));
    }

    /** Where something laid out at {@code y} is now; rows scrolled out of sight are moved far off the screen. */
    public int shownY(int y) {
        if (!scrolls()) return y;
        int first = scroll();
        int row = (y - TRADES_Y + 1) / 20 - first;
        return row >= 0 && row < visibleRows() ? y - 20 * first : -10000;
    }

    private static ItemStack stack(String id, int count) {
        Item item = BuiltInRegistries.ITEM.getOptional(MobsInfo.parse(id)).orElse(null);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
    }

    public LivingEntity entity() {
        if (entity == null) {
            net.minecraft.world.level.Level level = Minecraft.getInstance().level;
            var profession = BuiltInRegistries.VILLAGER_PROFESSION.getOptional(MobsInfo.parse(villager.profession)).orElse(null);
            if (level != null && profession != null) {
                try {
                    //#if >=26.1.2
                    Villager e = MobsInfo.villagerType().create(level, EntitySpawnReason.LOAD);
                    if (e != null) e.setVillagerData(e.getVillagerData()
                            .withProfession(BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(profession)));
                    //#else
                    Villager e = MobsInfo.villagerType().create(level);
                    if (e != null) e.setVillagerData(e.getVillagerData().setProfession(profession));
                    //#endif
                    entity = e == null ? null : EntityPreview.ready(e);
                } catch (RuntimeException | LinkageError ex) {
                    entity = null;
                }
            }
        }
        return entity;
    }
}
