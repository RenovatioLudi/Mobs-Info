package gtnhqol.mobsinfo.jei;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.EntityPreview;
import gtnhqol.mobsinfo.client.Gfx;
import gtnhqol.mobsinfo.client.VillagerPage;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import gtnhqol.mobsinfo.client.Variants;
import gtnhqol.mobsinfo.data.Stacks;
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

/** The Villager Trades category (GTNH VillagerTradesHandler). */
public final class VillagerCategory implements IRecipeCategory<VillagerPage> {

    //#if >=26.1.2
    public static final IRecipeType<VillagerPage> TYPE = IRecipeType.create(MobsInfo.id("villager_trades"), VillagerPage.class);
    //#else
    public static final RecipeType<VillagerPage> TYPE = RecipeType.create(MobsInfo.MODID, "villager_trades", VillagerPage.class);
    //#endif

    /** JEI gives a category one height: the tallest page, which follows the window size on plain JEI. */
    public static java.util.List<VillagerPage> pages = java.util.List.of();

    private final IDrawable icon;

    public VillagerCategory(IGuiHelper helper) {
        this.icon = helper.createDrawableItemStack(new ItemStack(Items.EMERALD));
    }

    //#if >=26.1.2
    @Override
    public IRecipeType<VillagerPage> getRecipeType() {
        return TYPE;
    }
    //#else
    @Override
    public RecipeType<VillagerPage> getRecipeType() {
        return TYPE;
    }
    //#endif

    @Override
    public Component getTitle() {
        return Component.translatable("gui.mobsinfo.villager_trades");
    }

    @Override
    public int getWidth() {
        return 168;
    }

    @Override
    public int getHeight() {
        int tallest = 105;
        for (VillagerPage p : pages) tallest = Math.max(tallest, p.height());
        return tallest;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    //#if >=26.1.2
    @Override
    public void draw(VillagerPage page, IRecipeSlotsView view, GuiGraphicsExtractor g, double mouseX, double mouseY) {
        drawPage(g, page, mouseX, mouseY);
    }

    private static void drawPage(GuiGraphicsExtractor g, VillagerPage page, double mouseX, double mouseY) {
    //#else
    @Override
    public void draw(VillagerPage page, IRecipeSlotsView view, GuiGraphics g, double mouseX, double mouseY) {
        drawPage(g, page, mouseX, mouseY);
    }

    private static void drawPage(GuiGraphics g, VillagerPage page, double mouseX, double mouseY) {
    //#endif
        Gfx.blit(g, Gfx.VILLAGER_TEX, 0, 0, 0, 0, 168, 105);
        for (VillagerPage.Cell c : page.cells) Gfx.blit(g, Gfx.VILLAGER_TEX, c.stripX(), page.shownY(c.stripY()), 0, 192, 77, 18);
        if (page.scrolls()) {
            int top = VillagerPage.TRADES_Y - 1, length = 20 * page.visibleRows() - 2;
            int thumb = Math.max(8, length * page.visibleRows() / page.rows());
            int at = top + (length - thumb) * page.scroll() / (page.rows() - page.visibleRows());
            g.fill(164, top, 167, top + length, 0xFF8B8B8B);
            g.fill(164, at, 167, at + thumb, 0xFF373737);
        }
        var entity = page.entity();
        if (entity != null) {
            try {
                EntityPreview.draw(g, entity, page.zoom(), mouseX, mouseY);
            } catch (RuntimeException | LinkageError e) {
                if (page.previewFailed++ == 0 && gtnhqol.mobsinfo.MobsInfoConfig.SHOW_RENDER_ERRORS) MobsInfo.LOGGER.warn("Mobs Info could not draw {}", page.villager.profession, e);
            }
        }
        int x = 57, y = 17;
        Gfx.text(g, I18n.get("mobsinfo.villagertradeshandler.name") + page.name, x, y, 0xFF555555);
        if (gtnhqol.mobsinfo.client.MobPage.advancedTooltips() && Gfx.shift()) {
            Gfx.text(g, "ID: " + page.villager.profession, x, y += 10, 0xFF555555);
        }
        Gfx.text(g, I18n.get("mobsinfo.villagertradeshandler.mod") + page.modName, x, y + 10, 0xFF555555);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, VillagerPage page, IFocusGroup focuses) {
        for (VillagerPage.Cell c : page.cells) {
            builder.addSlot(RecipeIngredientRole.INPUT, c.x(), c.y()).addItemStack(c.in1());
            if (!c.in2().isEmpty()) builder.addSlot(RecipeIngredientRole.INPUT, c.x() + 18, c.y()).addItemStack(c.in2());
            builder.addSlot(RecipeIngredientRole.OUTPUT, c.x() + 59, c.y()).addItemStack(c.out());
            // the other potions a tipped arrow trade can hold
            for (String potion : c.trade().outPotions) {
                builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT)
                        .addItemStack(Stacks.of(c.out().getItem(), c.out().getCount(), potion));
            }
        }
        if (page.cells.stream().anyMatch(c -> c.out().is(Items.ENCHANTED_BOOK))) Lookups.enchantedBooks(builder);
    }

    @Override
    public void onDisplayedIngredientsUpdate(VillagerPage page, java.util.List<mezz.jei.api.gui.ingredient.IRecipeSlotDrawable> slots,
            IFocusGroup focuses) {
        CycleWidget.restore(slots);
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, VillagerPage page, IFocusGroup focuses) {
        PageInput.sword(builder, () -> gtnhqol.mobsinfo.client.ClientState.openVillagers.run());
        PageInput.zoom(builder, page);
        page.layOut();
        CycleWidget widget = new CycleWidget();
        widget.yOf(page::shownY);
        PageInput.rows(builder, page);
        var inputs = builder.getRecipeSlots().getSlots(RecipeIngredientRole.INPUT);
        var outputs = builder.getRecipeSlots().getSlots(RecipeIngredientRole.OUTPUT);
        int in = 0, out = 0;
        int nextIn = 0, nextOut = 0;
        for (VillagerPage.Cell c : page.cells) {
            if (nextIn < inputs.size()) widget.move(inputs.get(nextIn++), c.x(), c.y());
            if (!c.in2().isEmpty() && nextIn < inputs.size()) widget.move(inputs.get(nextIn++), c.x() + 18, c.y());
            if (nextOut < outputs.size()) widget.move(outputs.get(nextOut++), c.x() + 59, c.y());
        }
        for (VillagerPage.Cell c : page.cells) {
            var t = c.trade();
            if (in < inputs.size()) cycle(widget, inputs.get(in++), c.in1(), t.in1Enchanted, t.in1Sizes, java.util.Set.of());
            if (!c.in2().isEmpty() && in < inputs.size()) cycle(widget, inputs.get(in++), c.in2(), t.in2Enchanted, t.in2Sizes, java.util.Set.of());
            if (out < outputs.size()) cycle(widget, outputs.get(out++), c.out(), t.outEnchanted, t.outSizes, t.outPotions);
        }
        builder.addWidget(widget);
    }

    private static void cycle(CycleWidget widget, mezz.jei.api.gui.ingredient.IRecipeSlotDrawable slot, ItemStack base,
            boolean enchanted, java.util.Set<Integer> sizes, java.util.Set<String> potions) {
        if (!enchanted && sizes.size() < 2 && potions.size() < 2) return;
        java.util.List<String> kinds = java.util.List.copyOf(potions);
        // vanilla enchants its traded gear at 5 to 19 levels
        widget.cycle(slot, () -> Variants.roll(
                kinds.size() < 2 ? base : Stacks.of(base.getItem(), base.getCount(), kinds.get((int) (Math.random() * kinds.size()))),
                enchanted ? 5 + (int) (Math.random() * 15) : -1, false, -1, -1, sizes));
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, VillagerPage page, IRecipeSlotsView view, double mx, double my) {
        if (gtnhqol.mobsinfo.client.SwordIcon.inside(mx, my)) tooltip.add(Component.literal(I18n.get("mobsinfo.recipes")));
        for (VillagerPage.Cell c : page.cells) {
            if (mx >= c.stripX() + 35 && mx < c.stripX() + 59 && my >= page.shownY(c.stripY()) && my < page.shownY(c.stripY()) + 18) {
                tooltip.add(Component.literal(I18n.get("mobsinfo.villagertradeshandler.chance", gtnhqol.mobsinfo.client.Gfx.dec(c.trade().chance * 100d, 2))));
                tooltip.add(Component.literal(I18n.get("mobsinfo.villagertradeshandler.real_chance", gtnhqol.mobsinfo.client.Gfx.dec(c.trade().realChance * 100d, 2))));
                break;
            }
        }
    }
}
