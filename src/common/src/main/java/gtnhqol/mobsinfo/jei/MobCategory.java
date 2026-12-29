package gtnhqol.mobsinfo.jei;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.ClientState;
import gtnhqol.mobsinfo.client.EntityPreview;
import gtnhqol.mobsinfo.client.Gfx;
import gtnhqol.mobsinfo.client.MobPage;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import gtnhqol.mobsinfo.client.SwordIcon;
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

/** The Mob Info category: one page per mob, drawn the way GTNH's MobHandler draws it. */
public class MobCategory implements IRecipeCategory<MobPage> {

    //#if >=26.1.2
    public static final IRecipeType<MobPage> TYPE = IRecipeType.create(MobsInfo.id("mob_info"), MobPage.class);
    //#else
    public static final RecipeType<MobPage> TYPE = RecipeType.create(MobsInfo.MODID, "mob_info", MobPage.class);
    //#endif

    /** JEI gives a category one height: the tallest page. Set when the pages are built. */
    public static int height = 105;

    private final IDrawable icon;

    public MobCategory(IGuiHelper helper) {
        this.icon = helper.createDrawableItemStack(new ItemStack(Items.DIAMOND_SWORD));
    }

    //#if >=26.1.2
    @Override
    public IRecipeType<MobPage> getRecipeType() {
        return TYPE;
    }
    //#else
    @Override
    public RecipeType<MobPage> getRecipeType() {
        return TYPE;
    }
    //#endif

    @Override
    public Component getTitle() {
        return Component.translatable("gui.mobsinfo.mob_info");
    }

    @Override
    public int getWidth() {
        return MobPage.WIDTH;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MobPage page, IFocusGroup focuses) {
        // GTNH's spawn egg slot: using a spawn egg or a spawner opens the mob's page
        java.util.List<ItemStack> spawners = new java.util.ArrayList<>();
        //#if >=26.1.2
        net.minecraft.world.item.SpawnEggItem.byId(page.type).ifPresent(egg -> spawners.add(new ItemStack(egg.value())));
        //#else
        net.minecraft.world.item.SpawnEggItem egg = gtnhqol.mobsinfo.MobsInfo.spawnEgg.apply(page.type);
        if (egg != null) spawners.add(new ItemStack(egg));
        //#endif
        spawners.add(gtnhqol.mobsinfo.data.Stacks.spawner(
                String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(page.type))));
        builder.addSlot(RecipeIngredientRole.INPUT, 38, 44).addItemStacks(spawners);
        if (!page.unlocked) return; // a locked page shows no drops
        for (MobPage.Cell c : page.cells) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, c.x(), c.y())
                    .addItemStack(c.stack())
                    .addRichTooltipCallback((view, tooltip) -> {
                        for (String line : page.dropTooltip(c.drop())) tooltip.add(Component.literal(line));
                    });
        }
    }

    @Override
    public void onDisplayedIngredientsUpdate(MobPage page, java.util.List<mezz.jei.api.gui.ingredient.IRecipeSlotDrawable> slots,
            IFocusGroup focuses) {
        CycleWidget.restore(slots);
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, MobPage page, IFocusGroup focuses) {
        PageInput.sword(builder, () -> ClientState.openMobs.run());
        if (page.unlocked) PageInput.zoom(builder, page);
        CycleWidget widget = new CycleWidget();
        widget.shiftDown(page::shiftDown);
        // the spawn egg slot changes between egg and spawner on GTNH's clock
        var inputs = builder.getRecipeSlots().getSlots(RecipeIngredientRole.INPUT);
        if (!inputs.isEmpty()) {
            java.util.List<ItemStack> spawners = inputs.get(0).getItemStacks().toList();
            int[] next = {0};
            if (spawners.size() > 1) widget.cycle(inputs.get(0), () -> spawners.get(next[0]++ % spawners.size()));
        }
        // a locked page has no drop slots
        var outputs = builder.getRecipeSlots().getSlots(RecipeIngredientRole.OUTPUT);
        for (int i = 0; i < outputs.size() && i < page.cells.size(); i++) {
            MobPage.Cell c = page.cells.get(i);
            widget.move(outputs.get(i), c.x(), c.y());
            var d = c.drop();
            if (d.enchant >= 0 || d.randomDamage) {
                widget.cycle(outputs.get(i), () -> Variants.roll(c.stack(), d.enchant, d.randomDamage, d.damageMin,
                        d.damageMax, java.util.List.of()));
            }
        }
        builder.addWidget(widget);
    }

    //#if >=26.1.2
    @Override
    public void draw(MobPage page, IRecipeSlotsView view, GuiGraphicsExtractor g, double mouseX, double mouseY) {
        drawPage(g, page, mouseX, mouseY);
    }
    //#else
    @Override
    public void draw(MobPage page, IRecipeSlotsView view, GuiGraphics g, double mouseX, double mouseY) {
        drawPage(g, page, mouseX, mouseY);
    }
    //#endif

    //#if >=26.1.2
    private static void drawPage(GuiGraphicsExtractor g, MobPage page, double mouseX, double mouseY) {
    //#else
    private static void drawPage(GuiGraphics g, MobPage page, double mouseX, double mouseY) {
    //#endif
        // a viewer keeps drawing the page it opened after the finished one has replaced it
        boolean counted = page.mob.pending && !ClientState.sync.mobs.contains(page.mob);
        // being looked at: the server counts this mob before the others
        if (page.unlocked && (page.mob.pending && !counted || page.mob.lootingUnchecked)) ClientState.want(page.mob.id);
        Gfx.blit(g, Gfx.MOB_TEX, 0, 0, 0, 0, MobPage.WIDTH, 105);
        MobPage.TextLayout text = Gfx.shift() ? page.shifted() : page.plain;
        int dy = Gfx.shift() ? page.shiftDown() : 0;
        if (!page.unlocked) {
            Gfx.push(g, 20, 20, 4);
            Gfx.text(g, "?", 0, 0, MobPage.COLOR_DEFAULT);
            Gfx.pop(g);
        } else {
            for (int y : page.stripYs) {
                Gfx.blit(g, Gfx.MOB_TEX, 6, y + dy, 0, 192, 144, 18);
                boolean first = false;
                for (MobPage.Line t : page.titles) first |= t.y() + 11 == y;
                if (!first) Gfx.blit(g, Gfx.MOB_TEX, 6, y - 1 + dy, 0, 193, 144, 2);
            }
            var entity = page.entity();
            if (entity != null) {
                try {
                    EntityPreview.draw(g, entity, page.zoom(), mouseX, mouseY);
                } catch (RuntimeException | LinkageError e) {
                    if (page.previewFailed++ == 0 && gtnhqol.mobsinfo.MobsInfoConfig.SHOW_RENDER_ERRORS) MobsInfo.LOGGER.warn("Mobs Info could not draw {}", page.mob.id, e);
                }
            }
            for (MobPage.Line t : page.titles) Gfx.text(g, t.text(), t.x(), t.y() + dy, t.color());
        }
        for (MobPage.Line t : text.lines) Gfx.text(g, t.text(), t.x(), t.y(), t.color());
        for (MobPage.Line t : counted ? text.counted : text.counting) Gfx.text(g, t.text(), t.x(), t.y(), t.color());
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, MobPage page, IRecipeSlotsView view, double mx, double my) {
        if (SwordIcon.inside(mx, my)) tooltip.add(Component.literal(I18n.get("mobsinfo.recipes")));
        if (mx >= 28 && mx < 36 && my >= 62 && my < 78) {
            tooltip.add(Component.literal(gtnhqol.mobsinfo.client.Gfx.text("mobsinfo.mobhandler.extended_info")));
            for (int i = 1; i <= 5; i++) tooltip.add(Component.literal(gtnhqol.mobsinfo.client.Gfx.text("mobsinfo.mobhandler.extended_info_" + i)));
        }
        MobPage.TextLayout text = Gfx.shift() ? page.shifted() : page.plain;
        int[] r = text.spawnRect;
        if (page.unlocked && r != null && mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
            for (String s : text.spawnTip) tooltip.add(Component.literal(s));
        }
    }
}
