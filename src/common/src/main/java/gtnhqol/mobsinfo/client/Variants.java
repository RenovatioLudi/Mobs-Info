package gtnhqol.mobsinfo.client;

import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
//#if >=1.21.1
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.Enchantment;
//#endif

/**
 * The random looks GTNH re-rolls every 10 ticks: another enchantment, another damage, another stack size
 * (MobPositionedStack and PositionedTradeItem setPermutationToRender).
 */
public final class Variants {

    /** GTNH's cycle: a new look every this many ticks, held while Shift is down. */
    public static final int TICKS = 10;

    private static final RandomSource RANDOM = RandomSource.create();

    private Variants() {}

    /** A new look of {@code base}; {@code enchant} below 0 leaves it unenchanted, an empty {@code sizes} keeps the count. */
    public static ItemStack roll(ItemStack base, int enchant, boolean damage, float damageMin, float damageMax,
            Collection<Integer> sizes) {
        ItemStack stack = base.copy();
        if (enchant >= 0) stack = enchant(stack, enchant);
        if (damage && stack.isDamageableItem()) {
            int max = stack.getMaxDamage();
            int lost;
            if (damageMin >= 0) {
                // the loot table gives the durability that remains
                float remaining = damageMin + RANDOM.nextFloat() * Math.max(0, damageMax - damageMin);
                lost = Math.round((1 - remaining) * max);
            } else {
                // GTNH's equipment range
                int high = Math.max(max - 25, 1);
                int low = Math.min(high, 25);
                lost = low + RANDOM.nextInt(high - low + 1);
            }
            stack.setDamageValue(Math.max(0, Math.min(max - 1, lost)));
        }
        if (!sizes.isEmpty()) {
            int pick = RANDOM.nextInt(sizes.size());
            for (int size : sizes) {
                if (pick-- == 0) stack.setCount(size);
            }
        }
        return stack;
    }

    private static ItemStack enchant(ItemStack stack, int level) {
        ItemStack plain = stack.is(Items.ENCHANTED_BOOK) ? new ItemStack(Items.BOOK, stack.getCount()) : stack;
        var world = Minecraft.getInstance().level;
        if (world == null) return stack;
        try {
            //#if >=1.21.1
            return EnchantmentHelper.enchantItem(RANDOM, plain, Math.max(1, level),
                    world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()
                            .map(h -> (Holder<Enchantment>) h));
            //#else
            return EnchantmentHelper.enchantItem(RANDOM, plain, Math.max(1, level), false);
            //#endif
        } catch (RuntimeException | LinkageError e) {
            return stack;
        }
    }
}
