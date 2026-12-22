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


    private Gfx() {}

    //#if >=26.1.2
    public static final Identifier MOB_TEX = gtnhqol.mobsinfo.MobsInfo.id("textures/gui/mob_handler.png");
    public static final Identifier VILLAGER_TEX = gtnhqol.mobsinfo.MobsInfo.id("textures/gui/villager_trades.png");
    public static final Identifier FISHING_TEX = gtnhqol.mobsinfo.MobsInfo.id("textures/gui/mob_handler_infernal.png");

    public static void text(GuiGraphicsExtractor g, String s, int x, int y, int argb) {
        g.text(font(), s, x, y, argb, false);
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
        g.drawString(font(), s, x, y, argb, false);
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
    //#elif >=26.3
    public static boolean shift() {
        return testShift || com.mojang.blaze3d.platform.InputConstants.isKeyDown(340)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(344);
    }
    //#else
    public static boolean shift() {
        var w = Minecraft.getInstance().getWindow();
        return testShift || com.mojang.blaze3d.platform.InputConstants.isKeyDown(w, 340)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(w, 344);
    }
    //#endif

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    public static int width(String s) {
        return font().width(s);
    }
}
