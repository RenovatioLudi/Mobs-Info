package gtnhqol.mobsinfo.data;

import gtnhqol.mobsinfo.MobsInfo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//#if >=1.21.1
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.alchemy.PotionContents;
//#else
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
//#endif

/** What an item id alone does not say: the potion a stack holds, and the sizes GTNH gives its cube mobs. */
public final class Stacks {

    private Stacks() {}

    /** A stack of {@code item}; {@code potion} is a potion id, or empty. */
    public static ItemStack of(Item item, int count, String potion) {
        ItemStack stack = new ItemStack(item, count);
        if (potion.isEmpty()) return stack;
        //#if >=26.1.2
        BuiltInRegistries.POTION.get(MobsInfo.parse(potion))
                .ifPresent(h -> stack.set(DataComponents.POTION_CONTENTS, new PotionContents(h)));
        //#elif >=1.21.1
        BuiltInRegistries.POTION.getHolder(MobsInfo.parse(potion))
                .ifPresent(h -> stack.set(DataComponents.POTION_CONTENTS, new PotionContents(h)));
        //#else
        stack.getOrCreateTag().putString("Potion", potion);
        //#endif
        return stack;
    }

    /** The potion id of a stack, or empty. */
    public static String potion(ItemStack stack) {
        //#if >=1.21.1
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null || contents.potion().isEmpty()) return "";
        return String.valueOf(BuiltInRegistries.POTION.getKey(contents.potion().get().value()));
        //#else
        return stack.getTag() == null ? "" : stack.getTag().getString("Potion");
        //#endif
    }

    /**
     * Every enchanted book there is, so that looking up any of them finds a page that gives an enchanted book
     * (GTNH MobHandlerFishing.containsWithNBT).
     */
    //#if >=1.21.1
    public static List<ItemStack> books(HolderLookup.Provider registries) {
        List<ItemStack> out = new ArrayList<>();
        registries.lookupOrThrow(Registries.ENCHANTMENT).listElements().forEach(h -> {
            for (int level = 1; level <= h.value().getMaxLevel(); level++) {
                ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
                book.enchant(h, level);
                out.add(book);
            }
        });
        return out;
    }
    //#else
    public static List<ItemStack> books() {
        List<ItemStack> out = new ArrayList<>();
        BuiltInRegistries.ENCHANTMENT.forEach(e -> {
            for (int level = 1; level <= e.getMaxLevel(); level++) {
                out.add(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(e, level)));
            }
        });
        return out;
    }
    //#endif

    /** GTNH's preGenerationEntityModifiers: the slime is shown at size 1 and the magma cube at size 2. */
    public static void size(Entity entity) {
        //#if >=26.2
        if (!(entity instanceof net.minecraft.world.entity.monster.cubemob.AbstractCubeMob cube)) return;
        //#else
        if (!(entity instanceof net.minecraft.world.entity.monster.Slime cube)) return;
        //#endif
        String id = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(cube.getType()));
        if (id.equals("minecraft:slime")) cube.setSize(1, true);
        else if (id.equals("minecraft:magma_cube")) cube.setSize(2, true);
    }
}
