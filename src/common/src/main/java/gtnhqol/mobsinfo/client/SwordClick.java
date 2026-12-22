package gtnhqol.mobsinfo.client;

/**
 * The sword icon of the mob and villager pages, GTNH's transfer rect (7,62,16,16): a click opens all pages of the kind. JEI gives a
 * category no click callback with its place on screen, so as with {@link Zoom} the draw notes that the cursor is on it
 * and the loader's screen click event asks here.
 */
public final class SwordClick {

    private static long stamp;
    private static boolean over;
    private static Runnable action = () -> {};

    private SwordClick() {}

    public static boolean inside(double mx, double my) {
        return mx >= 7 && mx < 23 && my >= 62 && my < 78;
    }

    /** Called by a category's draw with the cursor relative to the page and what a click opens. */
    public static void check(double mx, double my, Runnable opens) {
        if (inside(mx, my)) {
            action = opens;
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
        action.run();
        return true;
    }
}
