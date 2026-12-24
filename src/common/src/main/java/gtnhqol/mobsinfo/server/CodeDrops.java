package gtnhqol.mobsinfo.server;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.Stacks;
import gtnhqol.mobsinfo.data.SyncData;
import gtnhqol.mobsinfo.mixin.LivingEntityDropsInvoker;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
//#if >=1.21.1
import net.minecraft.core.registries.Registries;
//#endif

/**
 * Drops that exist only in code: the mob's own drop methods, the loader's death-drop event and loot modifiers. They are
 * found by killing the mob 10000 times on paper with a fake player as the killer, as GTNH's custom drops command does.
 * Items the loot table already lists keep the table's exact chance; only new items are added.
 *
 * <p>In a large pack one mob takes seconds, so the count stops when its time is up and goes on in a later tick.
 */
public final class CodeDrops {

    private static final int ROLLS = 10000;
    private static final ThreadLocal<Capture> CAPTURE = new ThreadLocal<>();

    /** What the running simulation collects. */
    private static final class Capture {
        final List<ItemStack> rolled = new ArrayList<>();
        /** Totals of what the drop code itself gave, before any death event; null when nobody asks. */
        Map<String, Long> own;
        boolean inDropCode;
    }

    /** True when {@code entity} was spawned by a simulation and must not reach the world. */
    public static boolean capture(Entity entity) {
        Capture c = CAPTURE.get();
        if (c == null) return false;
        if (entity instanceof ItemEntity item) {
            c.rolled.add(item.getItem().copy());
            if (c.inDropCode && c.own != null) merge(c.own, item.getItem());
        }
        return true;
    }

    /** True while a simulation runs on this thread, so what it sets off can be kept quiet. */
    public static boolean simulating() {
        return CAPTURE.get() != null;
    }

    /** For the loaders that collect a death's drops for their event: what the drop code gave, before the event. */
    public static void own(Collection<ItemEntity> drops) {
        Capture c = CAPTURE.get();
        if (c == null || c.own == null) return;
        for (ItemEntity item : drops) merge(c.own, item.getItem());
    }

    private final String id;
    private final Mob mob;
    private final ServerLevel level;
    private final Set<String> listed = new HashSet<>();
    private final Map<String, Long> totals = new LinkedHashMap<>();
    private final Map<String, Long> own = new HashMap<>();
    private final Map<String, Long> plain = new HashMap<>(), looting = new HashMap<>();
    private int rolls, plainRolls, lootingRolls;
    private boolean counted, failed;
    private List<SyncData.Drop> result;
    /** The new items that {@link #checkLooting} has to decide on; null when there are none. */
    private Set<String> lootingItems;
    /** Time spent in kills with the death event and in the kills of the Looting check. */
    long deathNanos, lootingNanos;

    /** @param table the mob's drops from its loot table, which keep their chances */
    CodeDrops(String id, List<SyncData.Drop> table, Mob mob, ServerLevel level) {
        this.id = id;
        this.mob = mob;
        this.level = level;
        for (SyncData.Drop d : table) listed.add(d.item + "#" + d.potion);
    }

    /** A mob counted before, whose Looting check is still to be done. */
    CodeDrops(String id, List<SyncData.Drop> counted, Set<String> lootingItems, Mob mob, ServerLevel level) {
        this(id, List.of(), mob, level);
        this.counted = true;
        this.result = counted;
        this.lootingItems = lootingItems;
    }

    /** True when a simulation threw; what was counted up to then is used, but not saved. */
    boolean failed() {
        return failed;
    }

    /**
     * Kills the mob until {@code deadline} ({@link System#nanoTime}); true once {@link #result()} has every drop and its
     * chance. Whether Looting adds to them is left to {@link #checkLooting}.
     */
    boolean run(long deadline) {
        if (result != null) return true;
        long start = System.nanoTime();
        deaths(deadline);
        deathNanos += System.nanoTime() - start;
        if (!counted) return false;
        // only new items have a Looting line to decide, and only ones the drop code gives can gain from Looting
        totals.keySet().removeAll(listed);
        if (!totals.isEmpty() && !java.util.Collections.disjoint(totals.keySet(), own.keySet())) {
            lootingItems = new java.util.LinkedHashSet<>(totals.keySet());
        }
        result = drops();
        return true;
    }

    /** What {@link #checkLooting} still has to decide on, or null when there is nothing. */
    Set<String> lootingItems() {
        return lootingItems;
    }

    /**
     * Kills the mob without and then with Looting III until {@code deadline}; true once the drops that Looting adds to
     * are marked in {@link #result()}. Only after {@link #run} returned true.
     */
    boolean checkLooting(long deadline) {
        if (lootingItems == null) return true;
        long start = System.nanoTime();
        // both halves run now, so a check made long after the count compares like with like
        if (plainRolls < ROLLS) plainRolls = kills(deadline, 0, plain, plainRolls);
        if (plainRolls >= ROLLS && System.nanoTime() < deadline) lootingRolls = kills(deadline, 3, looting, lootingRolls);
        lootingNanos += System.nanoTime() - start;
        if (lootingRolls < ROLLS) return false;
        for (SyncData.Drop d : result) {
            String item = d.item + "#" + d.potion;
            if (!lootingItems.contains(item)) continue;
            double base = plain.getOrDefault(item, 0L);
            // a margin for the luck of the rolls
            d.lootable = looting.getOrDefault(item, 0L) > base + 4 * Math.sqrt(base + 1);
        }
        lootingItems = null;
        return true;
    }

    /** The drops the loot table does not list; only after {@link #run} returned true. */
    List<SyncData.Drop> result() {
        return result;
    }

    private void deaths(long deadline) {
        Capture c = new Capture();
        c.own = own;
        CAPTURE.set(c);
        try {
            ServerPlayer killer = MobsInfo.fakePlayer.apply(level);
            DamageSource source = level.damageSources().playerAttack(killer);
            //#if >=26.1.2
            mob.setLastHurtByPlayer(killer, 100);
            //#else
            mob.setLastHurtByPlayer(killer);
            //#endif
            Runnable drop = () -> {
                c.inDropCode = true;
                try {
                    roll((LivingEntityDropsInvoker) mob, level, source, 0);
                } finally {
                    c.inDropCode = false;
                }
            };
            do {
                c.rolled.clear();
                MobsInfo.dropEvent.run(mob, source, drop);
                for (ItemStack stack : c.rolled) {
                    if (!stack.isEmpty()) merge(totals, stack);
                }
                rolls++;
            } while (rolls < ROLLS && System.nanoTime() < deadline);
            counted = rolls >= ROLLS;
        } catch (Exception | LinkageError e) {
            MobsInfo.LOGGER.warn("Mobs Info: could not simulate the drops of {}", id, e);
            failed = true;
            counted = true;
        } finally {
            CAPTURE.remove();
        }
    }

    /**
     * The mob's own code killing, with no Looting or with Looting III, as GTNH does for its Looting line. GTNH does not
     * look for this in drops added by events, so no event is run here. Returns the kills made so far.
     */
    private int kills(long deadline, int lootingLevel, Map<String, Long> into, int done) {
        if (done >= ROLLS) return done;
        Capture c = new Capture();
        CAPTURE.set(c);
        ServerPlayer killer = null;
        try {
            killer = MobsInfo.fakePlayer.apply(level);
            DamageSource source = level.damageSources().playerAttack(killer);
            if (lootingLevel > 0) killer.setItemInHand(InteractionHand.MAIN_HAND, lootingSword(level));
            //#if >=26.1.2
            mob.setLastHurtByPlayer(killer, 100);
            //#else
            mob.setLastHurtByPlayer(killer);
            //#endif
            do {
                c.rolled.clear();
                roll((LivingEntityDropsInvoker) mob, level, source, lootingLevel);
                for (ItemStack stack : c.rolled) {
                    if (!stack.isEmpty()) merge(into, stack);
                }
                done++;
            } while (done < ROLLS && System.nanoTime() < deadline);
        } catch (Exception | LinkageError e) {
            MobsInfo.LOGGER.warn("Mobs Info: could not simulate Looting for {}", id, e);
            failed = true;
            looting.clear();
            done = lootingRolls = ROLLS;
        } finally {
            // the fake player is shared with other mods, so it holds the sword only while this runs
            if (killer != null) killer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CAPTURE.remove();
        }
        return done;
    }

    private List<SyncData.Drop> drops() {
        List<SyncData.Drop> out = new ArrayList<>();
        if (rolls == 0) return out;
        for (Map.Entry<String, Long> total : totals.entrySet()) {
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
            out.add(d);
            MobsInfo.LOGGER.info("Mobs Info: {} drops {} from code ({}/10000)", id, d.item, chance);
        }
        return out;
    }

    private static void merge(Map<String, Long> totals, ItemStack stack) {
        totals.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()) + "#" + Stacks.potion(stack),
                (long) stack.getCount(), Long::sum);
    }

    private static ItemStack lootingSword(ServerLevel level) {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        //#if >=1.21.1
        sword.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), 3);
        //#else
        sword.enchant(Enchantments.MOB_LOOTING, 3);
        //#endif
        return sword;
    }

    private static void roll(LivingEntityDropsInvoker mob, ServerLevel level, DamageSource source, int looting) {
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
        mob.mobsinfo$dropCustomDeathLoot(source, looting, true);
        mob.mobsinfo$dropEquipment();
        //#endif
    }
}
