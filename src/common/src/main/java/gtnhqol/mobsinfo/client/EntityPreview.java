package gtnhqol.mobsinfo.client;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
//#if >=26.1.2
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#else
import net.minecraft.client.gui.GuiGraphics;
//#endif
//#if 26.4
import org.joml.Quaternionf;
import org.joml.Vector3f;
//#endif

/**
 * The mob in the left box of the page, drawn the way MobUtils.renderMobPreview draws it: a 46 x 52
 * box at (8, 8), the model's feet on y = 54, scaled so the model fits 40 px tall and 38 px wide, looking at the mouse.
 * Everything is in page coordinates (origin at the page's top left corner).
 */
public final class EntityPreview {

    public static final int BOX_X = 8, BOX_Y = 8, BOX_W = 46, BOX_H = 52, ANCHOR_X = 31, FEET_Y = 54;
    public static final float ZOOM_MIN = 0.75f, ZOOM_MAX = 1.5f, ZOOM_STEP = 0.05f;

    private EntityPreview() {}

    private static int previewId = -1000;

    /** 26.2 and newer draw nothing for a model whose entity has no ID, and these are never added to a world. */
    public static <E extends LivingEntity> E ready(E e) {
        e.setId(previewId--);
        return e;
    }

    /** The GUI scale of the model: GTNH measures the rendered bounds, this uses the entity's box. */
    public static int scale(LivingEntity e, float zoom) {
        float h = Math.max(e.getBbHeight(), 0.1f), w = Math.max(e.getBbWidth(), 0.1f);
        return Math.max(1, Math.round(Math.min(40f / h, 38f / w) * zoom));
    }

    //#if 26.4
    public static void draw(GuiGraphicsExtractor g, LivingEntity e, float zoom, double relMX, double relMY) {
        int s = scale(e, zoom);
        float yOffset = 20f / s - e.getBbHeight() / 2f;
        Gfx.scissor(g, BOX_X, BOX_Y, BOX_X + BOX_W, BOX_Y + BOX_H);
        try {
            // the entity is drawn in screen space (it ignores the pose), so the box and the mouse move by the pose's offset
            float tx = g.pose().m20(), ty = g.pose().m21();
            extract(g, e, s, yOffset, (float) relMX + tx, (float) relMY + 9f + ty, tx, ty);
        } finally {
            Gfx.endScissor(g); // or a model that throws leaves the page clipped away
        }
    }
    //#elif >=26.1.2
    public static void draw(GuiGraphicsExtractor g, LivingEntity e, float zoom, double relMX, double relMY) {
        int s = scale(e, zoom);
        float yOffset = 20f / s - e.getBbHeight() / 2f;
        Gfx.scissor(g, BOX_X, BOX_Y, BOX_X + BOX_W, BOX_Y + BOX_H);
        try {
            // the entity is drawn in screen space (it ignores the pose), so the box and the mouse move by the pose's offset
            int tx = Math.round(g.pose().m20()), ty = Math.round(g.pose().m21());
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, BOX_X + tx, BOX_Y + ty, BOX_X + BOX_W + tx, BOX_Y + BOX_H + ty,
                    s, yOffset, (float) relMX + tx, (float) relMY + 9f + ty, e);
        } finally {
            Gfx.endScissor(g); // or a model that throws leaves the page clipped away
        }
    }
    //#elif 1.21.1
    public static void draw(GuiGraphics g, LivingEntity e, float zoom, double relMX, double relMY) {
        int s = scale(e, zoom);
        float yOffset = 20f / s - e.getBbHeight() / 2f;
        float[] o = origin(g);
        Gfx.scissor(g, (int) o[0] + BOX_X, (int) o[1] + BOX_Y, (int) o[0] + BOX_X + BOX_W, (int) o[1] + BOX_Y + BOX_H);
        try {
            follow(g, e, s, yOffset, (float) relMX, (float) relMY + 9f);
        } finally {
            Gfx.endScissor(g); // or a model that throws leaves the page clipped away
        }
    }
    //#else
    public static void draw(GuiGraphics g, LivingEntity e, float zoom, double relMX, double relMY) {
        int s = scale(e, zoom);
        float[] o = origin(g);
        Gfx.scissor(g, (int) o[0] + BOX_X, (int) o[1] + BOX_Y, (int) o[0] + BOX_X + BOX_W, (int) o[1] + BOX_Y + BOX_H);
        try {
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    g, ANCHOR_X, FEET_Y, s, (float) (ANCHOR_X - relMX), (float) (25 - relMY), e);
        } finally {
            Gfx.endScissor(g); // or a model that throws leaves the page clipped away
        }
    }
    //#endif

    //#if 1.21.1
    /** Vanilla's helper scissors its own box in raw coordinates, which misses the page; this is its body without that. */
    private static void follow(GuiGraphics g, LivingEntity e, int scale, float yOffset, float mx, float my) {
        float cx = BOX_X + BOX_W / 2f, cy = BOX_Y + BOX_H / 2f;
        float xAngle = (float) Math.atan((cx - mx) / 40f);
        float yAngle = (float) Math.atan((cy - my) / 40f);
        org.joml.Quaternionf rotation = new org.joml.Quaternionf().rotateZ((float) Math.PI);
        org.joml.Quaternionf camera = new org.joml.Quaternionf().rotateX(yAngle * 20f * ((float) Math.PI / 180f));
        rotation.mul(camera);
        float bodyRot = e.yBodyRot, yRot = e.getYRot(), xRot = e.getXRot(), headO = e.yHeadRotO, head = e.yHeadRot;
        e.yBodyRot = 180f + xAngle * 20f;
        e.setYRot(180f + xAngle * 40f);
        e.setXRot(-yAngle * 20f);
        e.yHeadRot = e.getYRot();
        e.yHeadRotO = e.getYRot();
        InventoryScreen.renderEntityInInventory(g, cx, cy, scale,
                new org.joml.Vector3f(0f, e.getBbHeight() / 2f + yOffset, 0f), rotation, camera, e);
        e.yBodyRot = bodyRot;
        e.setYRot(yRot);
        e.setXRot(xRot);
        e.yHeadRotO = headO;
        e.yHeadRot = head;
    }
    //#endif

    //#if <=1.21.1
    /** Where the page's origin is on the screen: scissor rectangles are not moved by the pose stack in these versions. */
    private static float[] origin(GuiGraphics g) {
        org.joml.Matrix4f m = g.pose().last().pose();
        return new float[] {m.m30(), m.m31()};
    }
    //#endif

    //#if 26.4
    /** 26.4 dropped InventoryScreen's helper; this is its body from 26.3, with the same maths. */
    private static void extract(GuiGraphicsExtractor g, LivingEntity e, int scale, float yOffset, float mx, float my, float tx, float ty) {
        float cx = BOX_X + tx + BOX_W / 2f, cy = BOX_Y + ty + BOX_H / 2f;
        float xAngle = (float) Math.atan((cx - mx) / 40f);
        float yAngle = (float) Math.atan((cy - my) / 40f);
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf().rotateX(yAngle * 20f * ((float) Math.PI / 180f));
        rotation.mul(camera);
        float bodyRot = e.yBodyRot, yRot = e.getYRot(), xRot = e.getXRot(), headO = e.yHeadRotO, head = e.yHeadRot;
        e.yBodyRot = 180f + xAngle * 20f;
        e.setYRot(180f + xAngle * 40f);
        e.setXRot(-yAngle * 20f);
        e.yHeadRot = e.getYRot();
        e.yHeadRotO = e.getYRot();
        var state = net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e).createRenderState(e, 1.0F);
        state.shadowPieces.clear();
        state.outlineColor = 0;
        g.entity(state, scale, new Vector3f(0f, e.getBbHeight() / 2f + yOffset, 0f), rotation, camera,
                Math.round(BOX_X + tx), Math.round(BOX_Y + ty), Math.round(BOX_X + tx + BOX_W), Math.round(BOX_Y + ty + BOX_H));
        e.yBodyRot = bodyRot;
        e.setYRot(yRot);
        e.setXRot(xRot);
        e.yHeadRotO = headO;
        e.yHeadRot = head;
    }
    //#endif
}
