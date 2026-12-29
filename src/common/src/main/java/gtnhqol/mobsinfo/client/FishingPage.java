package gtnhqol.mobsinfo.client;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.Stacks;
import gtnhqol.mobsinfo.data.SyncData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** The Fishing Loot Table page and its layout (GTNH MobHandlerFishing). */
public final class FishingPage {

    public static final int PER_ROW = 8, STEP_X = 18, STEP_Y = 18, NEXT = 30, START_Y = 75;
    private static final String[] TITLES = {"fish", "junk", "treasure"};
    private static final double[] SHARE = {0.85, 0.10, 0.05};

    public record Cell(ItemStack stack, int x, int y, double chance, SyncData.Fish fish) {}

    public record Category(String title, int y, int rows) {}

    public final List<Cell> cells = new ArrayList<>();
    public final List<Category> categories = new ArrayList<>();
    public final List<String> header = new ArrayList<>();
    public final int height;

    public FishingPage(List<SyncData.Fish> fish) {
        String[] keys = {"title", "format", "format_1", "format_2", "format_3", "format_4"};
        for (String k : keys) header.add(net.minecraft.locale.Language.getInstance().getOrDefault("mobsinfo.mobhandlerfishing." + k));
        int y = START_Y;
        for (int c = 0; c < 3; c++) {
            List<SyncData.Fish> in = new ArrayList<>();
            for (SyncData.Fish f : fish) if (f.type == c) in.add(f);
            if (in.isEmpty()) continue;
            int rows = (in.size() + PER_ROW - 1) / PER_ROW;
            categories.add(new Category(I18n.get("mobsinfo.mobhandlerfishing." + TITLES[c], Gfx.percent(SHARE[c] * 100d)), y, rows));
            for (int i = 0; i < in.size(); i++) {
                SyncData.Fish f = in.get(i);
                var item = BuiltInRegistries.ITEM.getOptional(MobsInfo.parse(f.item)).orElse(null);
                if (item == null) continue;
                cells.add(new Cell(Stacks.of(item, f.count, f.potion), 7 + (i % PER_ROW) * STEP_X,
                        y + 12 + (i / PER_ROW) * STEP_Y, f.chance, f));
            }
            y += NEXT + (rows - 1) * STEP_Y;
        }
        height = y + 12;
    }
}
