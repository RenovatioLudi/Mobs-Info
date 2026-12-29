package gtnhqol.mobsinfo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//#if >=26.1.2
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
//#endif
//#if 26.4
import net.minecraft.client.gui.GuiPipeline;
//#elif >=26.1.2
import net.minecraft.client.renderer.RenderPipelines;
//#endif

/**
 * The few drawing calls the pages use, with the version differences kept in one place: 1.21.1 and older draw into a
 * GuiGraphics, 26.1 and newer extract into a GuiGraphicsExtractor.
 */
public final class Gfx {

    /** A number for a lang string's "%.2f": Minecraft turns those into "%s", so it has to arrive already formatted. */
    public static String dec(double value, int places) {
        return String.format("%." + places + "f", value);
    }

    /** A percentage as GTNH writes it (TranslationHelper): the smaller it is, the more decimals. */
    public static String percent(double value) {
        return dec(value, value > 0.05 || value == 0 ? 2 : value > 0.0005 ? 4 : 8);
    }

    private Gfx() {}

    /**
     * GTNH's four page colours, which a resource pack changes with a lang entry
     * {@code color.resource.mobsinfo.<name>=AARRGGBB} (GTNHLib ColorResource).
     */
    private static int themed(int argb) {
        String name = switch (argb) {
            case MobPage.COLOR_DEFAULT -> "textDefault";
            case MobPage.COLOR_DANGER -> "textDanger";
            case MobPage.COLOR_BOSS -> "textBoss";
            case MobPage.COLOR_POSITIVE -> "textPositive";
            default -> null;
        };
        if (name == null) return argb;
        String key = "color.resource.mobsinfo." + name;
        var language = net.minecraft.locale.Language.getInstance();
        if (!language.has(key)) return argb;
        String hex = language.getOrDefault(key).trim().replaceFirst("^(0[xX]|#)", "");
        try {
            int color = (int) Long.parseLong(hex, 16);
            // 1.7.10 drew text without an alpha as opaque
            return (color & 0xFC000000) == 0 ? color | 0xFF000000 : color;
        } catch (NumberFormatException e) {
            return argb;
        }
    }

    //#if >=26.1.2
    public static final Identifier MOB_TEX = gtnhqol.mobsinfo.MobsInfo.id("textures/gui/mob_handler.png");
    public static final Identifier VILLAGER_TEX = gtnhqol.mobsinfo.MobsInfo.id("textures/gui/villager_trades.png");
    public static final Identifier FISHING_TEX = gtnhqol.mobsinfo.MobsInfo.id("textures/gui/mob_handler_infernal.png");

    public static void text(GuiGraphicsExtractor g, String s, int x, int y, int argb) {
        g.text(font(), s, x, y, themed(argb), false);
    }

    public static void push(GuiGraphicsExtractor g, float x, float y, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
    }

    public static void pop(GuiGraphicsExtractor g) {
        g.pose().popMatrix();
    }

    public static void scissor(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0, x1, y1);
    }

    public static void endScissor(GuiGraphicsExtractor g) {
        g.disableScissor();
    }
    //#else
    public static final ResourceLocation MOB_TEX = gtnhqol.mobsinfo.MobsInfo.id("textures/gui/mob_handler.png");
    public static final ResourceLocation VILLAGER_TEX = gtnhqol.mobsinfo.MobsInfo.id("textures/gui/villager_trades.png");
    public static final ResourceLocation FISHING_TEX = gtnhqol.mobsinfo.MobsInfo.id("textures/gui/mob_handler_infernal.png");

    public static void text(GuiGraphics g, String s, int x, int y, int argb) {
        g.drawString(font(), s, x, y, themed(argb), false);
    }

    public static void push(GuiGraphics g, float x, float y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
    }

    public static void pop(GuiGraphics g) {
        g.pose().popPose();
    }

    public static void scissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0, x1, y1);
    }

    public static void endScissor(GuiGraphics g) {
        g.disableScissor();
    }
    //#endif

    //#if 26.4
    /** Draws (u, v, w, h) of a 256 x 256 sheet at (x, y). */
    public static void blit(GuiGraphicsExtractor g, Identifier tex, int x, int y, int u, int v, int w, int h) {
        g.blit(GuiPipeline.TEXTURED, tex, x, y, (float) u, (float) v, w, h, 256, 256);
    }
    //#elif >=26.1.2
    /** Draws (u, v, w, h) of a 256 x 256 sheet at (x, y). */
    public static void blit(GuiGraphicsExtractor g, Identifier tex, int x, int y, int u, int v, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, (float) u, (float) v, w, h, 256, 256);
    }
    //#else
    /** Draws (u, v, w, h) of a 256 x 256 sheet at (x, y). */
    public static void blit(GuiGraphics g, ResourceLocation tex, int x, int y, int u, int v, int w, int h) {
        g.blit(tex, x, y, (float) u, (float) v, w, h, 256, 256);
    }
    //#endif

    /** The test driver's stand-in for a held Shift key, which it cannot press. */
    public static boolean testShift;

    //#if <=1.21.1
    public static boolean shift() {
        return testShift || net.minecraft.client.gui.screens.Screen.hasShiftDown();
    }
    //#else
    public static boolean shift() {
        // never key numbers: from 26.3 the game's codes are SDL's
        return testShift || Minecraft.getInstance().hasShiftDown();
    }
    //#endif

    /** A text as written: I18n.get runs String.format, which breaks on a lone "%" (GTNH's translate does not). */
    public static String text(String key) {
        return net.minecraft.locale.Language.getInstance().getOrDefault(key);
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    public static int width(String s) {
        return font().width(s);
    }
}
