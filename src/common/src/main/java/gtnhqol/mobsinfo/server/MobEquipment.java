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
 * fixed seed.
 */
final class MobEquipment {

    /** Enough to resolve the 1 % weapon chance of a zombie. */
    private static final int SAMPLES = 100_000;
    private static final long SEED = 0x6d6f6273L;

    /** Mob's methods of the shape (RandomSource, DifficultyInstance) -> void: the equipment roll (found by shape, not name). */
    private static final List<Method> METHODS = methods();

    private MobEquipment() {}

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

    static void add(SyncData.Mob out, Mob mob) {
        if (!overrides(mob.getClass())) return;
        RandomSource random = RandomSource.create(SEED);
        DifficultyInstance difficulty = new DifficultyInstance(Difficulty.NORMAL, 0L, 0L, 0f);
        Map<EquipmentSlot, Map<String, Integer>> seen = new LinkedHashMap<>();
        Map<String, Boolean> damageable = new LinkedHashMap<>();
        try {
            for (int i = 0; i < SAMPLES; i++) {
                for (EquipmentSlot slot : EquipmentSlot.values()) mob.setItemSlot(slot, ItemStack.EMPTY);
                for (Method m : METHODS) m.invoke(mob, random, difficulty);
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    ItemStack stack = mob.getItemBySlot(slot);
                    if (stack.isEmpty()) continue;
                    String id = String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
                    seen.computeIfAbsent(slot, s -> new LinkedHashMap<>()).merge(id, 1, Integer::sum);
                    damageable.put(id, stack.isDamageableItem());
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            MobsInfo.LOGGER.warn("Mobs Info could not roll the equipment of {}", out.id, e);
            return;
        }
        boolean witherSkeleton = out.id.equals("minecraft:wither_skeleton");
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            Map<String, Integer> items = seen.get(slot);
            if (items == null) continue;
            for (Map.Entry<String, Integer> e : items.entrySet()) {
                double p = (double) e.getValue() / SAMPLES;
                boolean hand = slot == EquipmentSlot.MAINHAND;
                // GTNH: a plain and an enchanted entry, split 75/25 for the hand and 50/50 for armour
                if (witherSkeleton) {
                    out.drops.add(drop(e.getKey(), p, -1, damageable.get(e.getKey())));
                } else {
                    out.drops.add(drop(e.getKey(), p * (hand ? 0.75 : 0.5), -1, damageable.get(e.getKey())));
                    out.drops.add(drop(e.getKey(), p * (hand ? 0.25 : 0.5), 14, damageable.get(e.getKey())));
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
