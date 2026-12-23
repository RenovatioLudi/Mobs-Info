package gtnhqol.mobsinfo.client;

/** The mouse wheel zoom of the preview box. */
public final class Zoom {

    /** Something with a zoom that is kept per page. */
    public interface Target {
        float zoom();

        void zoom(float zoom);
    }

    private Zoom() {}

    /** One wheel step on a preview. True when the wheel was used and must not scroll anything else. */
    public static boolean scroll(Target page, double delta) {
        if (delta == 0) return false;
        float z = page.zoom() + (delta > 0 ? EntityPreview.ZOOM_STEP : -EntityPreview.ZOOM_STEP);
        page.zoom(Math.max(EntityPreview.ZOOM_MIN, Math.min(EntityPreview.ZOOM_MAX, z)));
        return true;
    }
}
