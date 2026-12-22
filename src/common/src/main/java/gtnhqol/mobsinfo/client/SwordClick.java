package gtnhqol.mobsinfo.client;

/**
 * The sword icon of the mob page, GTNH's transfer rect (7,62,16,16): a click opens every Mob Info page. JEI gives a
 * category no click callback with its place on screen, so as with {@link Zoom} the draw notes that the cursor is on it
 * and the loader's screen click event asks here.
 */
public final class SwordClick {

    private static long stamp;
    private static boolean over;

    private SwordClick() {}

    public static boolean inside(double mx, double my) {
        return mx >= 7 && mx < 23 && my >= 62 && my < 78;
    }

    /** Called by the category's draw with the cursor relative to the page. */
    public static void check(double mx, double my) {
        if (inside(mx, my)) {
            over = true;
            stamp = System.nanoTime();
        }
    }

    public static void clear() {
        over = false;
    }

    /** True when the click was on the icon and has been handled. */
    public static boolean click(int button) {
        if (button != 0 || !over || System.nanoTime() - stamp > 200_000_000L) return false;
        over = false;
        ClientState.openMobs.run();
        return true;
    }
}
