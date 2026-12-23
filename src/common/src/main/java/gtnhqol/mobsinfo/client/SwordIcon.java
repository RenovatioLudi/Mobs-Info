package gtnhqol.mobsinfo.client;

/** The sword icon of the mob and villager pages, GTNH's transfer rect (7,62,16,16). */
public final class SwordIcon {

    public static final int X = 7, Y = 62, SIZE = 16;

    private SwordIcon() {}

    public static boolean inside(double mx, double my) {
        return mx >= X && mx < X + SIZE && my >= Y && my < Y + SIZE;
    }
}
