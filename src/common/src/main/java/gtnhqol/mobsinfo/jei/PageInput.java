package gtnhqol.mobsinfo.jei;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.mobsinfo.client.EntityPreview;
import gtnhqol.mobsinfo.client.SwordIcon;
import gtnhqol.mobsinfo.client.VillagerPage;
import gtnhqol.mobsinfo.client.Zoom;
import mezz.jei.api.gui.inputs.IJeiInputHandler;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/**
 * The two mouse spots of a mob or villager page, as JEI input handlers so the recipe viewer passes them on: a click on
 * the sword icon (GTNH's transfer rect) opens all pages of the kind, and the wheel over the preview box zooms it.
 */
final class PageInput {

    private PageInput() {}

    static void sword(IRecipeExtrasBuilder builder, Runnable opens) {
        ScreenRectangle area = new ScreenRectangle(SwordIcon.X, SwordIcon.Y, SwordIcon.SIZE, SwordIcon.SIZE);
        builder.addInputHandler(new IJeiInputHandler() {
            @Override
            public ScreenRectangle getArea() {
                return area;
            }

            @Override
            public boolean handleInput(double mouseX, double mouseY, IJeiUserInput input) {
                InputConstants.Key key = input.getKey();
                if (key.getType() != InputConstants.Type.MOUSE || key.getValue() != InputConstants.MOUSE_BUTTON_LEFT) return false;
                if (!input.isSimulate()) opens.run();
                return true;
            }
        });
    }

    /** The wheel over the trade rows of a villager page that does not fit the screen. */
    static void rows(IRecipeExtrasBuilder builder, VillagerPage page) {
        ScreenRectangle area = new ScreenRectangle(0, VillagerPage.TRADES_Y - 1, 168, 20 * page.visibleRows());
        builder.addInputHandler(new IJeiInputHandler() {
            @Override
            public ScreenRectangle getArea() {
                return area;
            }

            //#if 1.20.1
            @Override
            public boolean handleMouseScrolled(double mouseX, double mouseY, double delta) {
                return step(delta);
            }
            //#else
            @Override
            public boolean handleMouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
                return step(deltaY);
            }
            //#endif

            private boolean step(double delta) {
                if (delta == 0) return false;
                page.scrollBy(delta > 0 ? -1 : 1);
                return true;
            }
        });
    }

    static void zoom(IRecipeExtrasBuilder builder, Zoom.Target page) {
        ScreenRectangle area = new ScreenRectangle(EntityPreview.BOX_X, EntityPreview.BOX_Y, EntityPreview.BOX_W, EntityPreview.BOX_H);
        builder.addInputHandler(new IJeiInputHandler() {
            @Override
            public ScreenRectangle getArea() {
                return area;
            }

            //#if 1.20.1
            @Override
            public boolean handleMouseScrolled(double mouseX, double mouseY, double delta) {
                return Zoom.scroll(page, delta);
            }
            //#else
            @Override
            public boolean handleMouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
                return Zoom.scroll(page, deltaY);
            }
            //#endif
        });
    }
}
