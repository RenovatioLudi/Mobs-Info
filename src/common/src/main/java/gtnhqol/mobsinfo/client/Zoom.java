package gtnhqol.mobsinfo.client;

/**
 * The mouse wheel zoom of the preview box. JEI gives a category no wheel callback and no
 * page position, so the category notes which preview the cursor is over each time it draws, and the loader's screen
 * scroll event asks {@link #scroll} whether to consume the wheel.
 */
public final class Zoom {

    /** Something with a zoom that is kept per page. */
    public interface Target {
        float zoom();

        void zoom(float zoom);
    }

    private static Target hovered;
    private static long stamp;

    private Zoom() {}

    /** Called by a category's draw with the cursor relative to the page. */
    public static void check(Target page, double mx, double my) {
        if (mx >= EntityPreview.BOX_X && mx < EntityPreview.BOX_X + EntityPreview.BOX_W
                && my >= EntityPreview.BOX_Y && my < EntityPreview.BOX_Y + EntityPreview.BOX_H) {
            hovered = page;
            stamp = System.nanoTime();
        }
    }

    /** Forgets the page, which holds an entity of the world just left. */
    public static void clear() {
        hovered = null;
    }

    /** True when the wheel moved a preview's zoom and must not scroll anything else. */
    public static boolean scroll(double delta) {
        if (hovered == null || delta == 0 || System.nanoTime() - stamp > 200_000_000L) return false;
        float z = hovered.zoom() + (delta > 0 ? EntityPreview.ZOOM_STEP : -EntityPreview.ZOOM_STEP);
        hovered.zoom(Math.max(EntityPreview.ZOOM_MIN, Math.min(EntityPreview.ZOOM_MAX, z)));
        return true;
    }
}
