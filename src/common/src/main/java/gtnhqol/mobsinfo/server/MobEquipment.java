package gtnhqol.mobsinfo.server;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.SyncData;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/**
 * GTNH's Additional drops: what a mob may carry, times the 8.5 % equipment drop chance (MobRecipeLoader). Only mobs
 * that override the vanilla equipment method count, as in GTNH. The equipment is rolled {@link #SAMPLES} times with a
 * fixed seed, over more than one tick when that takes long.
 */
final class MobEquipment {

    /** Enough to resolve the 1 % weapon chance of a zombie. */
    private static final int SAMPLES = 100_000;
    private static final long SEED = 0x6d6f6273L;

    /** Mob's methods of the shape (RandomSource, DifficultyInstance) -> void: the equipment roll (found by shape, not name). */
    private static final List<Method> METHODS = methods();

    private static List<Method> methods() {
        List<Method> out = new ArrayList<>();
        for (Method m : Mob.class.getDeclaredMethods()) {
            if (Modifier.isStatic(m.getModifiers()) || m.getReturnType() != void.class) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 2 || p[0] != RandomSource.class || p[1] != DifficultyInstance.class) continue;
            m.setAccessible(true);
            out.add(m);
        }
        return out;
    }

    private static boolean overrides(Class<?> mobClass) {
        for (Class<?> c = mobClass; c != null && c != Mob.class; c = c.getSuperclass()) {
            for (Method base : METHODS) {
                try {
                    c.getDeclaredMethod(base.getName(), base.getParameterTypes());
                    return true;
                } catch (NoSuchMethodException ignored) {
                    // try the next one
                }
            }
        }
        return false;
    }

    private final String id;
    private final Mob mob;
    private final RandomSource random = RandomSource.create(SEED);
    private final DifficultyInstance difficulty = new DifficultyInstance(Difficulty.NORMAL, 0L, 0L, 0f);
    /** What the mob wore before the first roll; a Looting check may still kill it afterwards. */
    private final Map<EquipmentSlot, ItemStack> worn = new LinkedHashMap<>();
    private final Map<EquipmentSlot, Map<String, Integer>> seen = new LinkedHashMap<>();
    private final Map<String, Boolean> damageable = new LinkedHashMap<>();
    private final List<SyncData.Drop> result = new ArrayList<>();
    private int samples;
    private boolean failed;
    /** Time spent rolling equipment. */
    long nanos;

    MobEquipment(String id, Mob mob) {
        this.id = id;
        this.mob = mob;
        if (!overrides(mob.getClass())) samples = SAMPLES;
    }

    boolean failed() {
        return failed;
    }

    /** The Additional drops; only after {@link #run} returned true. */
    List<SyncData.Drop> result() {
        return result;
    }

    /** Rolls until {@code deadline} ({@link System#nanoTime}); true once every sample is in. */
    boolean run(long deadline) {
        if (samples >= SAMPLES) {
            if (result.isEmpty()) add();
            return true;
        }
        long start = System.nanoTime();
        try {
            if (samples == 0) {
                for (EquipmentSlot slot : EquipmentSlot.values()) worn.put(slot, mob.getItemBySlot(slot));
            }
            do {
                for (int i = 0; i < 64 && samples < SAMPLES; i++, samples++) sample();
            } while (samples < SAMPLES && System.nanoTime() < deadline);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            MobsInfo.LOGGER.warn("Mobs Info could not roll the equipment of {}", id, e);
            failed = true;
            seen.clear();
            samples = SAMPLES;
        }
        nanos += System.nanoTime() - start;
        if (samples < SAMPLES) return false;
        undress();
        add();
        return true;
    }

    private void undress() {
        try {
            worn.forEach(mob::setItemSlot);
        } catch (RuntimeException | LinkageError e) {
            MobsInfo.LOGGER.warn("Mobs Info could not take the rolled equipment off {}", id, e);
            failed = true;
        }
    }

    private void sample() throws ReflectiveOperationException {
        for (EquipmentSlot slot : EquipmentSlot.values()) mob.setItemSlot(slot, ItemStack.EMPTY);
        for (Method m : METHODS) m.invoke(mob, random, difficulty);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = mob.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            String item = String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
            seen.computeIfAbsent(slot, s -> new LinkedHashMap<>()).merge(item, 1, Integer::sum);
            damageable.put(item, stack.isDamageableItem());
        }
    }

    private void add() {
        boolean witherSkeleton = id.equals("minecraft:wither_skeleton");
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            Map<String, Integer> items = seen.get(slot);
            if (items == null) continue;
            for (Map.Entry<String, Integer> e : items.entrySet()) {
                double p = (double) e.getValue() / SAMPLES;
                boolean hand = slot == EquipmentSlot.MAINHAND;
                // GTNH: a plain and an enchanted entry, split 75/25 for the hand and 50/50 for armour
                if (witherSkeleton) {
                    result.add(drop(e.getKey(), p, -1, damageable.get(e.getKey())));
                } else {
                    result.add(drop(e.getKey(), p * (hand ? 0.75 : 0.5), -1, damageable.get(e.getKey())));
                    result.add(drop(e.getKey(), p * (hand ? 0.25 : 0.5), 14, damageable.get(e.getKey())));
                }
            }
        }
    }

    private static SyncData.Drop drop(String item, double p, int enchant, boolean damage) {
        SyncData.Drop d = new SyncData.Drop();
        d.item = item;
        d.type = SyncData.Drop.ADDITIONAL;
        d.chance = (int) Math.round(p * 850d);
        d.enchant = enchant;
        d.randomDamage = damage;
        return d;
    }
}
