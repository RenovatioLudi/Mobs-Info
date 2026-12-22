package gtnhqol.mobsinfo.server;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.Stacks;
import gtnhqol.mobsinfo.data.SyncData;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
//#if >=26.1.2
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
//#else
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
//#endif

/**
 * Works out the trades of every villager profession by asking a real villager for its offers, level by level, many
 * times. A trade's {@code chance} is how often it was among the villager's offers at its level;
 * {@code realChance} is how often a single pick landed on it. Modern trades are random per villager, so the numbers are
 * estimates from {@link #SAMPLES} rolls.
 */
public final class VillagerScanner {

    private static final int SAMPLES = 400;

    private VillagerScanner() {}

    public static void scan(MinecraftServer server, SyncData data) {
        for (VillagerProfession profession : BuiltInRegistries.VILLAGER_PROFESSION) {
            String id = String.valueOf(BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession));
            SyncData.Villager v = new SyncData.Villager();
            v.profession = id;
            try {
                int samples = id.endsWith("cartographer") ? 20 : SAMPLES; // map listings search for structures
                for (int level = 1; level <= 5; level++) sample(server, profession, level, v, samples);
            } catch (RuntimeException | LinkageError e) {
                MobsInfo.LOGGER.warn("Mobs Info could not read the trades of {}", id, e);
                continue;
            }
            if (!v.trades.isEmpty()) data.villagers.add(v);
        }
        data.villagers.sort(java.util.Comparator.comparing((SyncData.Villager x) -> x.profession));
    }

    private static void sample(MinecraftServer server, VillagerProfession profession, int level, SyncData.Villager out, int samples) {
        //#if >=26.1.2
        Villager villager = MobsInfo.villagerType().create(server.overworld(), EntitySpawnReason.LOAD);
        //#else
        Villager villager = MobsInfo.villagerType().create(server.overworld());
        //#endif
        if (villager == null) return;
        //#if >=26.1.2
        villager.setVillagerData(villager.getVillagerData()
                .withProfession(BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(profession)).withLevel(level));
        //#else
        villager.setVillagerData(villager.getVillagerData().setProfession(profession).setLevel(level));
        //#endif
        Map<String, SyncData.Trade> seen = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        int total = 0;
        // some trades depend on where the villager is from (the fisherman buys its own kind of boat), so the rolls
        // take every villager type in turn
        var types = BuiltInRegistries.VILLAGER_TYPE.stream().toList();
        for (int i = 0; i < samples; i++) {
            var type = types.get(i % types.size());
            //#if >=26.1.2
            villager.setVillagerData(villager.getVillagerData().withType(BuiltInRegistries.VILLAGER_TYPE.wrapAsHolder(type)));
            //#else
            villager.setVillagerData(villager.getVillagerData().setType(type));
            //#endif
            villager.setOffers(null);
            Map<String, Boolean> inThisVillager = new LinkedHashMap<>();
            for (MerchantOffer offer : villager.getOffers()) {
                ItemStack a = offer.getBaseCostA(), b = offer.getCostB(), r = offer.getResult();
                String key = key(a) + "|" + key(b) + "|" + key(r);
                total++;
                if (inThisVillager.put(key, true) == null) counts.merge(key, 1, Integer::sum);
                SyncData.Trade trade = seen.computeIfAbsent(key, k -> {
                    SyncData.Trade t = new SyncData.Trade();
                    t.level = level;
                    t.in1 = key(a);
                    t.in1Count = a.getCount();
                    t.in2 = b.isEmpty() ? "" : key(b);
                    t.in2Count = b.isEmpty() ? 0 : b.getCount();
                    t.out = key(r);
                    t.outCount = r.getCount();
                    return t;
                });
                trade.in1Sizes.add(a.getCount());
                if (!b.isEmpty()) trade.in2Sizes.add(b.getCount());
                trade.outSizes.add(r.getCount());
                String potion = Stacks.potion(r);
                if (!potion.isEmpty()) trade.outPotions.add(potion);
                trade.in1Enchanted |= enchanted(a);
                trade.in2Enchanted |= enchanted(b);
                trade.outEnchanted |= enchanted(r);
            }
        }
        for (Map.Entry<String, SyncData.Trade> e : seen.entrySet()) {
            SyncData.Trade t = e.getValue();
            int c = counts.getOrDefault(e.getKey(), 0);
            t.chance = (double) c / samples;
            t.realChance = total == 0 ? 0 : (double) c / total;
            out.trades.add(t);
        }
        villager.discard();
    }

    private static boolean enchanted(ItemStack s) {
        return !s.isEmpty() && (s.isEnchanted() || s.is(net.minecraft.world.item.Items.ENCHANTED_BOOK));
    }

    private static String key(ItemStack s) {
        return String.valueOf(BuiltInRegistries.ITEM.getKey(s.getItem()));
    }
}
