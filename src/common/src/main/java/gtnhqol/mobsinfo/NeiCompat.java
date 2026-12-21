package gtnhqol.mobsinfo;

import codechicken.nei.api.API;

/**
 * Everything that calls NEI Rewrite's API. NEI is optional: only call into this class after checking that the mod
 * notenoughitems is loaded, so the JVM never has to load NEI's classes when NEI is missing.
 */
final class NeiCompat {

    private NeiCompat() {
    }

    static String describe() {
        return "NEI Rewrite found, " + API.subsets().size() + " item subsets";
    }
}
