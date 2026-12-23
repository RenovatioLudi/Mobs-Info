package gtnhqol.mobsinfo.jei;

import codechicken.nei.api.API;
import codechicken.nei.api.RecipeFacts;
import codechicken.nei.api.RecipeHeight;
import gtnhqol.mobsinfo.client.FishingPage;
import gtnhqol.mobsinfo.client.MobPage;
import gtnhqol.mobsinfo.client.VillagerPage;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.category.IRecipeCategory;

/**
 * What NEI Rewrite offers on top of the JEI API: a height for each page, and the drop chances as numbers. Plain JEI has
 * none of these classes, and neither does NEI Rewrite up to 1.4.2, so every method here can throw a LinkageError and the
 * caller carries on without. No other class of the mod may name a NEI type.
 */
final class NeiCompat {

    private static boolean factsAdded;

    private NeiCompat() {}

    static IRecipeCategory<MobPage> mobs(IGuiHelper helper) {
        return new Mobs(helper);
    }

    static IRecipeCategory<VillagerPage> villagers(IGuiHelper helper) {
        return new Villagers(helper);
    }

    static void addDropChances() {
        if (factsAdded) return;
        Facts.add();
        factsAdded = true;
    }

    /** As GTNH's getRecipeHeight: each mob's page is as tall as its own drops need. */
    private static final class Mobs extends MobCategory implements RecipeHeight<MobPage> {

        Mobs(IGuiHelper helper) {
            super(helper);
        }

        @Override
        public int recipeHeight(MobPage page) {
            return page.height;
        }
    }

    private static final class Villagers extends VillagerCategory implements RecipeHeight<VillagerPage> {

        Villagers(IGuiHelper helper) {
            super(helper);
        }

        @Override
        public int recipeHeight(VillagerPage page) {
            return page.height();
        }
    }

    private static final class Facts {

        static void add() {
            API.addRecipeFactsProvider(Facts::of);
        }

        /** The chances of a mob or fishing page's items; null for every other recipe. */
        private static RecipeFacts of(Object recipe) {
            List<RecipeFacts.Entry> drops = new ArrayList<>();
            if (recipe instanceof MobPage page) {
                for (MobPage.Cell c : page.cells) {
                    drops.add(RecipeFacts.Entry.output(c.stack(), chance(c.drop().chance / 10000f)));
                }
            } else if (recipe instanceof FishingPage page) {
                for (FishingPage.Cell c : page.cells) drops.add(RecipeFacts.Entry.output(c.stack(), chance((float) c.chance())));
            } else {
                return null;
            }
            return new RecipeFacts(List.of(), drops);
        }

        /**
         * NEI reads a chance of 0 as certain. A mob drop that rounds to 0 ("&lt;0.01" on the page) is under 0.005 %, so
         * that bound stands in for it.
         */
        private static float chance(float share) {
            return share > 0 ? share : 0.00005f;
        }
    }
}
