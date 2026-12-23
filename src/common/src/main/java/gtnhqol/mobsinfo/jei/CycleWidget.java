package gtnhqol.mobsinfo.jei;

import gtnhqol.mobsinfo.client.Gfx;
import gtnhqol.mobsinfo.client.Variants;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.world.item.ItemStack;
//#if >=26.1.2
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#else
import net.minecraft.client.gui.GuiGraphics;
//#endif

/**
 * Re-rolls the random slots of a page every 10 ticks unless Shift is held, and moves slots where the page needs them.
 */
final class CycleWidget implements IRecipeWidget {

    /** What each cycling slot shows now: JEI drops slot overrides about once a second, and {@link #restore} puts them back. */
    private static final Map<IRecipeSlotDrawable, ItemStack> SHOWN = new WeakHashMap<>();

    private record Cycling(IRecipeSlotDrawable slot, Supplier<ItemStack> look) {}

    private record Moving(IRecipeSlotDrawable slot, int x, int y) {}

    private final List<Cycling> cycling = new ArrayList<>();
    private final List<Moving> moving = new ArrayList<>();
    private IntUnaryOperator yOf = IntUnaryOperator.identity();
    private int ticks;

    /** A slot that shows a new {@code look} every cycle, starting now. */
    void cycle(IRecipeSlotDrawable slot, Supplier<ItemStack> look) {
        Cycling c = new Cycling(slot, look);
        cycling.add(c);
        show(c);
    }

    /** A slot laid out at (x, y), shown at the height {@link #yOf} or {@link #shiftDown} gives. */
    void move(IRecipeSlotDrawable slot, int x, int y) {
        moving.add(new Moving(slot, x, y));
    }

    /** The slots go {@code pixels} lower while Shift is held. */
    void shiftDown(IntSupplier pixels) {
        this.yOf = y -> y + (Gfx.shift() ? pixels.getAsInt() : 0);
    }

    void yOf(IntUnaryOperator yOf) {
        this.yOf = yOf;
    }

    private static void show(Cycling c) {
        ItemStack look = c.look().get();
        SHOWN.put(c.slot(), look);
        override(c.slot(), look);
    }

    private static void override(IRecipeSlotDrawable slot, ItemStack look) {
        slot.clearDisplayOverrides();
        //#if >=26.1.2
        slot.createDisplayOverrides().add(look);
        //#else
        slot.createDisplayOverrides().addItemStack(look);
        //#endif
    }

    /** For the categories' onDisplayedIngredientsUpdate: JEI has just reset these slots. */
    static void restore(List<IRecipeSlotDrawable> slots) {
        for (IRecipeSlotDrawable slot : slots) {
            ItemStack look = SHOWN.get(slot);
            if (look == null) continue;
            ItemStack now = slot.getDisplayedItemStack().orElse(ItemStack.EMPTY);
            if (!ItemStack.matches(now, look)) override(slot, look);
        }
    }

    private void place() {
        for (Moving m : moving) m.slot().setPosition(m.x(), yOf.applyAsInt(m.y()));
    }

    @Override
    public ScreenPosition getPosition() {
        return new ScreenPosition(0, 0);
    }

    @Override
    public void tick() {
        place();
        if (++ticks % Variants.TICKS == 0 && !Gfx.shift()) cycling.forEach(CycleWidget::show);
    }

    //#if >=26.1.2
    @Override
    public void drawWidget(GuiGraphicsExtractor g, double mouseX, double mouseY) {
        place();
    }
    //#else
    @Override
    public void drawWidget(GuiGraphics g, double mouseX, double mouseY) {
        place();
    }
    //#endif
}
