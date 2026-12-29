package gtnhqol.mobsinfo.jei;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.EntityPreview;
import gtnhqol.mobsinfo.client.Gfx;
import gtnhqol.mobsinfo.client.FishingPage;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import gtnhqol.mobsinfo.client.Variants;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//#if >=26.1.2
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#else
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.gui.GuiGraphics;
//#endif

/** The Fishing Loot Table category (GTNH MobHandlerFishing). */
public final class FishingCategory implements IRecipeCategory<FishingPage> {

    //#if >=26.1.2
    public static final IRecipeType<FishingPage> TYPE = IRecipeType.create(MobsInfo.id("fishing"), FishingPage.class);
    //#else
    public static final RecipeType<FishingPage> TYPE = RecipeType.create(MobsInfo.MODID, "fishing", FishingPage.class);
    //#endif

    /** JEI gives a category one height: the tallest page. Set when the pages are built. */
    public static int height = 105;

    private final IDrawable icon;

    public FishingCategory(IGuiHelper helper) {
        this.icon = helper.createDrawableItemStack(new ItemStack(Items.FISHING_ROD));
    }

    //#if >=26.1.2
    @Override
    public IRecipeType<FishingPage> getRecipeType() {
        return TYPE;
    }
    //#else
    @Override
    public RecipeType<FishingPage> getRecipeType() {
        return TYPE;
    }
    //#endif

    @Override
    public Component getTitle() {
        return Component.translatable("mobsinfo.mobhandlerfishing.title");
    }

    @Override
    public int getWidth() {
        return 168;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    //#if >=26.1.2
    @Override
    public void draw(FishingPage page, IRecipeSlotsView view, GuiGraphicsExtractor g, double mouseX, double mouseY) {
        drawPage(g, page, mouseX, mouseY);
    }

    private static void drawPage(GuiGraphicsExtractor g, FishingPage page, double mouseX, double mouseY) {
    //#else
    @Override
    public void draw(FishingPage page, IRecipeSlotsView view, GuiGraphics g, double mouseX, double mouseY) {
        drawPage(g, page, mouseX, mouseY);
    }

    private static void drawPage(GuiGraphics g, FishingPage page, double mouseX, double mouseY) {
    //#endif
        Gfx.blit(g, Gfx.FISHING_TEX, 0, 0, 0, 0, 168, 105);
        for (FishingPage.Category c : page.categories) {
            for (int row = 0; row < c.rows(); row++) {
                int y = c.y() + 11 + FishingPage.STEP_Y * row;
                Gfx.blit(g, Gfx.FISHING_TEX, 6, y, 0, 192, FishingPage.PER_ROW * FishingPage.STEP_X, FishingPage.STEP_Y);
                if (row > 0) Gfx.blit(g, Gfx.FISHING_TEX, 6, y - 1, 0, 193, FishingPage.PER_ROW * FishingPage.STEP_X, 2);
            }
        }
        int y = 0;
        for (String line : page.header) Gfx.text(g, line, 7, y += 10, 0xFF555555);
        for (FishingPage.Category c : page.categories) Gfx.text(g, c.title(), 6, c.y(), 0xFF555555);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, FishingPage page, IFocusGroup focuses) {
        for (FishingPage.Cell c : page.cells) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, c.x(), c.y())
                    .addItemStack(c.stack())
                    .addRichTooltipCallback((view, tooltip) -> {
                        tooltip.add(Component.literal(I18n.get("mobsinfo.mobhandlerfishing.tooltip_chance", gtnhqol.mobsinfo.client.Gfx.percent(c.chance() * 100d))));
                        for (String note : c.fish().notes) tooltip.add(Component.literal(gtnhqol.mobsinfo.client.MobPage.note(note)));
                    });
        }
        if (page.cells.stream().anyMatch(c -> c.fish().enchant >= 0 && c.stack().is(Items.BOOK))) Lookups.enchantedBooks(builder);
    }

    @Override
    public void onDisplayedIngredientsUpdate(FishingPage page, java.util.List<mezz.jei.api.gui.ingredient.IRecipeSlotDrawable> slots,
            IFocusGroup focuses) {
        CycleWidget.restore(slots);
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, FishingPage page, IFocusGroup focuses) {
        CycleWidget widget = new CycleWidget();
        var outputs = builder.getRecipeSlots().getSlots(RecipeIngredientRole.OUTPUT);
        for (int i = 0; i < outputs.size() && i < page.cells.size(); i++) {
            FishingPage.Cell c = page.cells.get(i);
            var f = c.fish();
            if (f.enchant >= 0 || f.damage) {
                widget.cycle(outputs.get(i), () -> Variants.roll(c.stack(), f.enchant, f.damage, f.damageMin, f.damageMax,
                        java.util.List.of()));
            }
        }
        builder.addWidget(widget);
    }
}
