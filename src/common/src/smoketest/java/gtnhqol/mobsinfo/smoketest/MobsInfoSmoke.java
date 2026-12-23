package gtnhqol.mobsinfo.smoketest;

import gtnhqol.mobsinfo.MobsInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import com.mojang.blaze3d.platform.Window;
import gtnhqol.mobsinfo.client.ClientState;
import gtnhqol.mobsinfo.client.MobPage;
import gtnhqol.mobsinfo.client.VillagerPage;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mobs Info's test driver. Never part of the mod's jar: each loader builds it with a small entry class into its own jar
 * ({@code tools/build.sh <mc> --driver}).
 *
 * <p>Runs the commands of {@code <game dir>/mobsinfo-smoketest/script.txt} one per tick and writes PASS / FAIL lines to
 * {@code mobsinfo-smoketest/out.log}. Mouse positions are GUI-scaled. Commands: section, world, wait, cmd, inv, close,
 * guiscale, key, move, shot, page, expect, expectmin, print, quit.
 */
public final class MobsInfoSmoke {

    private static final Logger LOG = LoggerFactory.getLogger("MOBSINFO-SMOKE");
    private static final String WORLD = "mobsinfotest";

    private final Deque<String> queue = new ArrayDeque<>();
    private final Path dir = Path.of("mobsinfo-smoketest").toAbsolutePath();
    private final Path out = dir.resolve("out.log");
    private int waitTicks, menuTicks, errors, passes, fails, shiftWaits;
    private boolean started, waitingForWorld;
    private String section = "";
    private double lastX = -1, lastY = -1;

    public MobsInfoSmoke() {
        try {
            Files.createDirectories(dir.resolve("shots"));
            Files.writeString(out, "");
            Path script = dir.resolve("script.txt");
            if (Files.exists(script)) queue.addAll(Files.readAllLines(script));
        } catch (IOException e) {
            throw new RuntimeException("Mobs Info smoke test: cannot set up " + dir, e);
        }
        report("driver loaded");
    }

    /** Call at the end of every client tick. */
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (!SmokeVersion.menuUp(mc)) {
                menuTicks = 0;
                return;
            }
            if (++menuTicks < 40) return;
            started = true;
            report("READY title screen");
        }
        if (waitingForWorld) {
            if (mc.player == null || mc.level == null || SmokeVersion.screen(mc) != null) return;
            waitingForWorld = false;
            waitTicks = 60;
            report("IN_WORLD " + WORLD);
            return;
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        while (!queue.isEmpty()) {
            String line = queue.poll().strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            try {
                run(mc, line);
            } catch (Throwable t) {
                errors++;
                StringWriter sw = new StringWriter();
                t.printStackTrace(new PrintWriter(sw));
                report("ERROR in '" + line + "': " + sw);
            }
            break;
        }
    }

    private void run(Minecraft mc, String line) throws Exception {
        String[] a = line.split("\\s+");
        Window w = mc.getWindow();
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "section" -> {
                section = line.substring(8).strip();
                report("== " + section);
            }
            case "world" -> {
                SmokeVersion.openWorld(mc, WORLD);
                waitingForWorld = true;
                report("opening world " + WORLD);
            }
            case "wait" -> waitTicks = Integer.parseInt(a[1]);
            case "cmd" -> {
                String c = line.substring(line.indexOf(' ') + 1);
                mc.player.connection.sendCommand(c.startsWith("/") ? c.substring(1) : c);
                waitTicks = 4;
            }
            case "close" -> {
                Screen s = SmokeVersion.screen(mc);
                if (s != null) s.onClose();
                waitTicks = 5;
            }
            case "guiscale" -> {
                mc.options.guiScale().set(Integer.parseInt(a[1]));
                SmokeVersion.resizeGui(mc);
                waitTicks = 20;
                report("gui scale " + w.getGuiScale() + " (" + w.getGuiScaledWidth() + "x" + w.getGuiScaledHeight() + ")");
            }
            case "move" -> moveMouse(mc, Double.parseDouble(a[1]), Double.parseDouble(a[2])); // move <gui x> <gui y>
            case "show1" -> { // show1 <mob id>: showRecipes with that one page (NEI request 6)
                var rt = SmokeJei.runtime;
                var one = rt.getRecipeManager().createRecipeLookup(gtnhqol.mobsinfo.jei.MobCategory.TYPE).get()
                        .filter(p -> p.mob.id.equals(a[1])).toList();
                rt.getRecipesGui().showRecipes(rt.getRecipeManager().getRecipeCategory(gtnhqol.mobsinfo.jei.MobCategory.TYPE),
                        one, List.of());
                waitTicks = 30;
                report("showRecipes " + one.size());
            }
            case "hide1" -> { // hide1 <mob id>: hideRecipes on that page, then open the category (NEI request 7)
                var rt = SmokeJei.runtime;
                var one = rt.getRecipeManager().createRecipeLookup(gtnhqol.mobsinfo.jei.MobCategory.TYPE).get()
                        .filter(p -> p.mob.id.equals(a[1])).toList();
                rt.getRecipeManager().hideRecipes(gtnhqol.mobsinfo.jei.MobCategory.TYPE, one);
                rt.getRecipesGui().showTypes(List.of(gtnhqol.mobsinfo.jei.MobCategory.TYPE));
                waitTicks = 30;
                report("hidden " + one.size());
            }
            case "waitscan" -> { // waitscan: until the server's spread-out scan is done and has reached the client
                if (gtnhqol.mobsinfo.server.ServerState.scanning()) queue.addFirst(line);
                waitTicks = 20;
            }
            case "scroll" -> { // scroll <notches>: the wheel where the mouse is, negative is down
                SmokeVersion.scroll(mc, Double.parseDouble(a[1]));
                waitTicks = 5;
            }
            case "tab2" -> { // NEI's second category tab: 47 gui px left of the middle, at every GUI scale
                moveMouse(mc, mc.getWindow().getGuiScaledWidth() / 2 - 47, 32);
                SmokeVersion.click(mc);
                waitTicks = 10;
                report("second tab");
            }
            case "click" -> { // click: left click where the mouse is, through the game's mouse handler
                SmokeVersion.click(mc);
                waitTicks = 10;
                report("clicked");
            }
            case "awaitshift" -> { // awaitshift: until a real Shift key is seen held (sent from outside the game), 2 minutes at most
                if (!gtnhqol.mobsinfo.client.Gfx.shift() && ++shiftWaits < 2400) { queue.addFirst(line); waitTicks = 1; }
                else check("a held Shift key is seen", gtnhqol.mobsinfo.client.Gfx.shift(), "");
            }
            case "shift" -> { // shift on|off
                gtnhqol.mobsinfo.client.Gfx.testShift = a[1].equals("on");
                waitTicks = 5;
                report("shift " + a[1]);
            }
            case "key" -> {
                if (lastX >= 0) moveMouse(mc, lastX, lastY);
                SmokeVersion.pressKey(mc, SmokeVersion.keyCode(a[1]));
                waitTicks = 2;
                report("pressed " + a[1]);
            }
            case "page" -> page(a); // page mob <id> | page villager <profession> | page fishing
            case "shot" -> {
                if (lastX >= 0) moveMouse(mc, lastX, lastY);
                shot(mc, a[1]);
                waitTicks = 8;
            }
            case "view" -> { // view <name> <x y w h at scale 2> <x y w h at scale 3>: that part of the screen, at 0,0
                int o = mc.getWindow().getGuiScale() == 3 ? 6 : 2;
                if (lastX >= 0) moveMouse(mc, lastX, lastY);
                crop(mc, a[1], Integer.parseInt(a[o]), Integer.parseInt(a[o + 1]), Integer.parseInt(a[o + 2]), Integer.parseInt(a[o + 3]));
                waitTicks = 8;
            }
            case "expect" -> { // expect <probe> <value>
                String got = probe(a);
                // the expected value is everything after the probe and its arguments ("drop" takes two)
                String want = String.join(" ", java.util.Arrays.copyOfRange(a, a[1].equals("drop") || a[1].equals("buys") || a[1].equals("note") ? 4 : a[1].equals("health") || a[1].equals("fishdrop") || a[1].equals("entity") || a[1].equals("spawneruses") || a[1].equals("preview") ? 3 : 2, a.length));
                check(line + " (" + want + ")", got.equals(want), got);
            }
            case "print" -> report("PROBE " + line.substring(6) + " = " + probe(a));
            case "quit" -> {
                report("QUIT errors=" + errors + " passes=" + passes + " fails=" + fails);
                mc.stop();
            }
            default -> {
                errors++;
                report("ERROR unknown command '" + line + "'");
            }
        }
    }

    // ---- pages ----

    /** Opens one page in the recipe viewer: JEI's recipe screen with that page's category and recipe. */
    private void page(String[] a) {
        var rt = SmokeJei.runtime;
        if (rt == null) {
            errors++;
            report("ERROR no JEI runtime");
            return;
        }
        String cat = switch (a[1]) { case "mob" -> "mob_info"; case "villager" -> "villager_trades"; default -> "fishing"; };
        IRecipeCategory<Object> category = null;
        for (IRecipeCategory<?> c : (Iterable<IRecipeCategory<?>>) rt.getRecipeManager().createRecipeCategoryLookup().get().toList()) {
            if (c.getRecipeType().getUid().toString().endsWith(":" + cat)) category = (IRecipeCategory<Object>) c;
        }
        if (category == null) {
            check("category " + cat + " is registered", false, "none");
            return;
        }
        var type = category.getRecipeType();
        if (a[1].equals("fishing")) {
            rt.getRecipesGui().showTypes(List.of(type));
        } else {
            // NEI Rewrite shows a whole category for showTypes, so a page is opened by a lookup only it answers:
            // a mob's spawn egg, or for a villager the item given as the last argument (something only it trades)
            String item = a.length > 3 ? a[3] : a[2] + "_spawn_egg";
            var stack = BuiltInRegistries.ITEM.getOptional(MobsInfo.parse(item)).map(net.minecraft.world.item.ItemStack::new);
            if (stack.isEmpty()) {
                check("item " + item + " exists", false, "none");
                return;
            }
            var role = a[1].equals("mob") ? mezz.jei.api.recipe.RecipeIngredientRole.INPUT
                    : mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT;
            rt.getRecipesGui().show(rt.getJeiHelpers().getFocusFactory()
                    .createFocus(role, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, stack.get()));
        }
        waitTicks = 30;
        report("opened page " + String.join(" ", a));
    }

    private String probe(String[] a) {
        return switch (a[1]) {
            case "mobs" -> String.valueOf(ClientState.sync.mobs.size());
            case "villagers" -> String.valueOf(ClientState.sync.villagers.size());
            case "mobs-nonzero" -> ClientState.sync.mobs.isEmpty() ? "0" : "1";
            case "entity" -> { // entity <mob id>: whether the page can make its preview entity
                for (MobPage p : ClientState.buildMobPages()) {
                    if (p.mob.id.equals(a[2])) yield p.type + " -> " + p.entity();
                }
                yield "no page";
            }
            case "health" -> { // health <mob id>
                for (var m : ClientState.sync.mobs) if (m.id.equals(a[2])) yield String.valueOf(m.maxHealth);
                yield "none";
            }
            case "fishdrop" -> { // fishdrop <item id>: count and potion of the first fishing entry of that item
                for (var f : ClientState.sync.fishing) {
                    if (f.item.equals(a[2])) yield "x" + f.count + (f.potion.isEmpty() ? "" : " " + f.potion);
                }
                yield "none";
            }
            case "bookfinds" -> { // how many fishing pages looking up an enchanted book finds
                var rt = SmokeJei.runtime;
                //#if >=1.21.1
                var books = gtnhqol.mobsinfo.data.Stacks.books(Minecraft.getInstance().level.registryAccess());
                //#else
                var books = gtnhqol.mobsinfo.data.Stacks.books();
                //#endif
                yield String.valueOf(rt.getRecipeManager().createRecipeLookup(gtnhqol.mobsinfo.jei.FishingCategory.TYPE)
                        .limitFocus(java.util.List.of(rt.getJeiHelpers().getFocusFactory().createFocus(
                                mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT, mezz.jei.api.constants.VanillaTypes.ITEM_STACK,
                                books.get(books.size() - 1))))
                        .get().count());
            }
            case "spawneruses" -> { // spawneruses <mob id|plain>: mob pages a usage lookup of that spawner finds
                var rt = SmokeJei.runtime;
                var spawner = a[2].equals("plain")
                        ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SPAWNER)
                        : gtnhqol.mobsinfo.data.Stacks.spawner(a[2]);
                yield String.valueOf(rt.getRecipeManager().createRecipeLookup(gtnhqol.mobsinfo.jei.MobCategory.TYPE)
                        .limitFocus(java.util.List.of(rt.getJeiHelpers().getFocusFactory().createFocus(
                                mezz.jei.api.recipe.RecipeIngredientRole.INPUT,
                                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, spawner)))
                        .get().count());
            }
            case "preview" -> String.valueOf(ClientState.buildMobPages().stream() // preview <mob id>: is it drawable
                    .anyMatch(p -> String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                            .getKey(p.type)).equals(a[2]) && p.entity() != null));
            case "buys" -> String.valueOf(ClientState.sync.villagers.stream() // buys <profession> <item id>
                    .anyMatch(v -> v.profession.equals(a[2]) && v.trades.stream().anyMatch(t -> t.in1.equals(a[3]))));
            case "note" -> { // note <mob id> <item id>: the first note line of the first matching drop
                for (var m : ClientState.sync.mobs) {
                    if (!m.id.equals(a[2])) continue;
                    for (var d : m.drops) if (d.item.equals(a[3])) yield d.notes.isEmpty() ? "none" : d.notes.get(0);
                }
                yield "none";
            }
            case "alldrops" -> { // every mob's drops, a line each, to compare versions
                StringBuilder sb = new StringBuilder();
                for (var m : ClientState.sync.mobs) {
                    var parts = new java.util.TreeSet<String>();
                    for (var d : m.drops) parts.add(d.item.replace("minecraft:", "") + ":" + d.chance + "x" + d.count
                            + (d.lootable ? "L" : "") + (d.playerOnly ? "P" : ""));
                    sb.append("\nDROPS ").append(m.id.replace("minecraft:", "")).append(' ').append(String.join(" ", parts));
                }
                for (var f : ClientState.sync.fishing) sb.append("\nDROPS fishing ").append(f.type).append(' ').append(f.item);
                yield sb.toString();
            }
            case "shepherd" -> ClientState.sync.villagers.stream().filter(v -> v.profession.equals("minecraft:shepherd"))
                    .map(v -> v.trades.size() + " trades, last " + v.trades.get(v.trades.size() - 1).in1 + " -> "
                            + v.trades.get(v.trades.size() - 1).out + " and " + v.trades.get(v.trades.size() - 2).in1 + " -> "
                            + v.trades.get(v.trades.size() - 2).out).findFirst().orElse("none");
            case "fish" -> String.valueOf(ClientState.sync.fishing.size());
            case "screen" -> SmokeVersion.screen(Minecraft.getInstance()) == null ? "none"
                    : SmokeVersion.screen(Minecraft.getInstance()).getClass().getSimpleName();
            case "drop" -> { // drop <mob id> <item id>: "<chance> <min>-<max>" of the first matching drop, 1/10000 chance units
                for (var m : ClientState.sync.mobs) {
                    if (!m.id.equals(a[2])) continue;
                    for (var d : m.drops) if (d.item.equals(a[3])) yield d.chance + " x" + d.count + " type" + d.type;
                }
                yield "none";
            }
            case "drops" -> {
                StringBuilder sb = new StringBuilder();
                for (var m : ClientState.sync.mobs) {
                    if (!m.id.equals(a[2])) continue;
                    for (var d : m.drops) sb.append(d.item).append(' ').append(d.chance).append(" x").append(d.count).append(" t").append(d.type).append("; ");
                }
                yield sb.toString();
            }
            default -> "unknown probe " + a[1];
        };
    }

    // ---- plumbing ----

    private void moveMouse(Minecraft mc, double gx, double gy) throws ReflectiveOperationException {
        Window w = mc.getWindow();
        lastX = gx;
        lastY = gy;
        SmokeVersion.move(mc, gx * w.getScreenWidth() / w.getGuiScaledWidth(), gy * w.getScreenHeight() / w.getGuiScaledHeight());
    }

    private void shot(Minecraft mc, String name) {
        Path file = dir.resolve("shots").resolve(name + ".png");
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
        }
        SmokeVersion.screenshot(mc, image -> {
            try (image) {
                image.writeToFile(file);
                report("SHOT " + name + " " + image.getWidth() + "x" + image.getHeight() + " gui=" + mc.getWindow().getGuiScale());
            } catch (IOException e) {
                errors++;
                report("ERROR screenshot " + file + ": " + e);
            }
        });
    }

    /** A screenshot with only the given rectangle, moved to the top left of a black image of the screen's size. */
    private void crop(Minecraft mc, String name, int x, int y, int w, int h) {
        Path file = dir.resolve("shots").resolve(name + ".png");
        SmokeVersion.screenshot(mc, image -> {
            try (image) {
                image.writeToFile(file);
                java.awt.image.BufferedImage full = javax.imageio.ImageIO.read(file.toFile());
                var out = new java.awt.image.BufferedImage(full.getWidth(), full.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
                out.createGraphics().drawImage(full.getSubimage(x, y, w, h), 0, 0, null);
                javax.imageio.ImageIO.write(out, "png", file.toFile());
                report("VIEW " + name + " " + x + "," + y + " " + w + "x" + h);
            } catch (IOException e) {
                errors++;
                report("ERROR view " + file + ": " + e);
            }
        });
    }

    private void check(String what, boolean ok, String got) {
        if (ok) passes++;
        else fails++;
        report((ok ? "PASS " : "FAIL ") + section + ": " + what + (ok ? "" : "  -> got: " + got) + (ok && got != null && !got.isEmpty() ? "  (" + got + ")" : ""));
    }

    private synchronized void report(String msg) {
        LOG.info("[MOBSINFO-SMOKE] {}", msg);
        try {
            Files.writeString(out, msg + "\n", StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }
}
