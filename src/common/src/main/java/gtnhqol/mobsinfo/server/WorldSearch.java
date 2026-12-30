package gtnhqol.mobsinfo.server;

/**
 * Off while Mobs Info runs other code to read it (villager offers, drop simulations). A treasure map trade or loot
 * function searches the world for a structure, which can generate chunks and hold the server thread for good, and every
 * map it makes is saved in the world and marks its structure as found. While this is on, the search mixins answer at once
 * with a made-up place and no map data is stored, so the offer still comes out as a filled map.
 */
public final class WorldSearch {

    private static final ThreadLocal<Boolean> OFF = new ThreadLocal<>();

    private WorldSearch() {}

    /** True when a search on this thread must not touch the world. */
    public static boolean off() {
        return OFF.get() != null;
    }

    static void set(boolean off) {
        if (off) OFF.set(Boolean.TRUE);
        else OFF.remove();
    }
}
