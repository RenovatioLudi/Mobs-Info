package gtnhqol.mobsinfo.server;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.Stacks;
import gtnhqol.mobsinfo.data.SyncData;
import gtnhqol.mobsinfo.mixin.LivingEntityDropsInvoker;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Drops that exist only in code: the mob's own drop methods, the loader's death-drop event and loot modifiers. GTNH
 * finds them by running that code 10000 times with a fake player as the killer (MobRecipeLoader.makeCustomDrops), and
 * so does this. Items the loot table already lists keep the table's exact chance; only new items are added.
 */
public final class CodeDrops {

    private static final int ROLLS = 10000;
    private static final ThreadLocal<List<ItemStack>> CAPTURE = new ThreadLocal<>();

    private CodeDrops() {}

    /** True when {@code entity} was spawned by a simulation and must not reach the world. */
    public static boolean capture(Entity entity) {
        List<ItemStack> list = CAPTURE.get();
        if (list == null) return false;
        if (entity instanceof ItemEntity item) list.add(item.getItem().copy());
        return true;
    }

    static void add(SyncData.Mob m, Mob mob, ServerLevel level) {
        Set<String> listed = new HashSet<>();
        for (SyncData.Drop d : m.drops) listed.add(d.item + "#" + d.potion);
        Map<String, Long> totals = new LinkedHashMap<>();
        List<ItemStack> rolled = new ArrayList<>();
        int rolls = 0;
        CAPTURE.set(rolled);
        try {
            ServerPlayer killer = MobsInfo.fakePlayer.apply(level);
            DamageSource source = level.damageSources().playerAttack(killer);
            //#if >=26.1.2
            mob.setLastHurtByPlayer(killer, 100);
            //#else
            mob.setLastHurtByPlayer(killer);
            //#endif
            Runnable drop = () -> roll((LivingEntityDropsInvoker) mob, level, source);
            for (; rolls < ROLLS; rolls++) {
                rolled.clear();
                MobsInfo.dropEvent.run(mob, source, drop);
                for (ItemStack stack : rolled) {
                    if (stack.isEmpty()) continue;
                    String key = BuiltInRegistries.ITEM.getKey(stack.getItem()) + "#" + Stacks.potion(stack);
                    totals.merge(key, (long) stack.getCount(), Long::sum);
                }
            }
        } catch (Exception | LinkageError e) {
            MobsInfo.LOGGER.warn("Mobs Info: could not simulate the drops of {}", m.id, e);
        } finally {
            CAPTURE.remove();
        }
        if (rolls == 0) return;
        for (Map.Entry<String, Long> total : totals.entrySet()) {
            if (listed.contains(total.getKey())) continue;
            SyncData.Drop d = new SyncData.Drop();
            int split = total.getKey().indexOf('#');
            d.item = total.getKey().substring(0, split);
            d.potion = total.getKey().substring(split + 1);
            double e = total.getValue() / (double) rolls;
            int chance = (int) Math.round(e * 10000d);
            int count = 1;
            if (chance > 10000) {
                int div = (int) Math.ceil(chance / 10000d);
                count *= div;
                chance /= div;
            }
            d.count = count;
            d.chance = chance;
            d.type = e >= 0.05 ? SyncData.Drop.NORMAL : SyncData.Drop.RARE;
            m.drops.add(d);
            MobsInfo.LOGGER.info("Mobs Info: {} drops {} from code ({}/10000)", m.id, d.item, chance);
        }
        m.drops.sort(java.util.Comparator.comparingInt((SyncData.Drop d) -> d.type));
    }

    private static void roll(LivingEntityDropsInvoker mob, ServerLevel level, DamageSource source) {
        //#if >=26.1.2
        mob.mobsinfo$dropFromLootTable(level, source, true);
        mob.mobsinfo$dropCustomDeathLoot(level, source, true);
        mob.mobsinfo$dropEquipment(level);
        //#elif >=1.21.1
        mob.mobsinfo$dropFromLootTable(source, true);
        mob.mobsinfo$dropCustomDeathLoot(level, source, true);
        mob.mobsinfo$dropEquipment();
        //#else
        mob.mobsinfo$dropFromLootTable(source, true);
        mob.mobsinfo$dropCustomDeathLoot(source, 0, true);
        mob.mobsinfo$dropEquipment();
        //#endif
    }
}
