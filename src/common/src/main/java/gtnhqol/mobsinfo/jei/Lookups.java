package gtnhqol.mobsinfo.jei;

import gtnhqol.mobsinfo.data.Stacks;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.recipe.RecipeIngredientRole;
//#if >=1.21.1
import net.minecraft.client.Minecraft;
//#endif

/** Items that find a page without being drawn on it. */
final class Lookups {

    private Lookups() {}

    /** The page gives an enchanted book: looking up any enchanted book finds it. */
    static void enchantedBooks(IRecipeLayoutBuilder builder) {
        //#if >=1.21.1
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var books = Stacks.books(level.registryAccess());
        //#else
        var books = Stacks.books();
        //#endif
        builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStacks(books);
    }
}
