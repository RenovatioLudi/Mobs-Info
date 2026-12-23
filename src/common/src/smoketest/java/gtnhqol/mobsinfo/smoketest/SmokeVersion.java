package gtnhqol.mobsinfo.smoketest;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
//#if >=26.1.2
import net.minecraft.client.input.KeyEvent;
//#else
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
//#endif
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * The game calls of the test driver that differ between Minecraft versions. Up to 1.21.1 the runtime names of the game's
 * private methods differ per loader (Mojang's on NeoForge and in the dev run, SRG on Forge, intermediary on Fabric), so they
 * are looked up by all three.
 */
final class SmokeVersion {

    private static final int RELEASE = 0, PRESS = 1;

    private SmokeVersion() {
    }

    /** True on 1.20.1: item NBT in commands is still the old form (Count:1b). */
    static boolean oldNbt() {
        //#if 1.20.1
        return true;
        //#else
        return false;
        //#endif
    }

    // ---- screens ----

    static Screen screen(Minecraft mc) {
        //#if <=26.1.2
        return mc.screen;
        //#else
        return mc.gui.screen();
        //#endif
    }

    static void setScreen(Minecraft mc, Screen screen) {
        //#if <=26.1.2
        mc.setScreen(screen);
        //#else
        mc.gui.setScreen(screen);
        //#endif
    }

    /** True once the game has finished loading and shows a screen with no world behind it. */
    static boolean menuUp(Minecraft mc) {
        //#if <=1.21.1
        return mc.getOverlay() == null && mc.level == null && mc.screen != null;
        //#else
        return mc.isGameLoadFinished() && mc.level == null && screen(mc) != null;
        //#endif
    }

    static void resizeGui(Minecraft mc) {
        //#if <=1.21.1
        mc.resizeDisplay();
        //#else
        mc.resizeGui();
        //#endif
    }

    static long handle(Window w) {
        //#if <=1.21.1
        return w.getWindow();
        //#else
        return w.handle();
        //#endif
    }

    // ---- world ----

    static void openWorld(Minecraft mc, String name) {
        if (mc.getLevelSource().levelExists(name)) {
            //#if 1.20.1
            mc.createWorldOpenFlows().loadLevel(new TitleScreen(), name);
            //#else
            mc.createWorldOpenFlows().openWorld(name, () -> setScreen(mc, new TitleScreen()));
            //#endif
            return;
        }
        //#if <=1.21.1
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(),
                WorldDataConfiguration.DEFAULT);
        //#else
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true,
                WorldDataConfiguration.DEFAULT);
        //#endif
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                //#if 1.20.1
                WorldPresets::createNormalWorldDimensions);
                //#else
                WorldPresets::createNormalWorldDimensions, new TitleScreen());
                //#endif
    }

    // ---- input ----

    /** GLFW key code (or, from 26.3, SDL scancode) of a letter or "esc". */
    static int keyCode(String name) {
        String n = name.equalsIgnoreCase("esc") ? "escape" : name.toLowerCase(java.util.Locale.ROOT);
        return InputConstants.getKey("key.keyboard." + n).getValue();
    }

    /** Moves the game's mouse to window pixel (rx, ry); the real cursor stays where it is. */
    static void move(Minecraft mc, double rx, double ry) throws ReflectiveOperationException {
        Window w = mc.getWindow();
        //#if <=1.21.1
        method(mc.mouseHandler.getClass(), new String[] {"onMove", "m_91561_", "method_1600"}, long.class, double.class,
                double.class).invoke(mc.mouseHandler, handle(w), rx, ry);
        //#elif <=26.2
        method(mc.mouseHandler.getClass(), new String[] {"onMove"}, long.class, double.class, double.class)
                .invoke(mc.mouseHandler, handle(w), rx, ry);
        //#else
        method(mc.mouseHandler.getClass(), new String[] {"onMove"}, long.class, double.class, double.class, double.class,
                double.class).invoke(mc.mouseHandler, handle(w), rx, ry, 0.0, 0.0); // SDL events carry the relative move too
        //#endif
    }

    /** A left click (press and release) in the game's mouse handler. */
    static void click(Minecraft mc) throws ReflectiveOperationException {
        Window w = mc.getWindow();
        //#if <=1.21.1
        Method press = method(mc.mouseHandler.getClass(), new String[] {"onPress", "m_91530_", "method_1601"}, long.class,
                int.class, int.class, int.class);
        press.invoke(mc.mouseHandler, handle(w), InputConstants.MOUSE_BUTTON_LEFT, PRESS, 0);
        press.invoke(mc.mouseHandler, handle(w), InputConstants.MOUSE_BUTTON_LEFT, RELEASE, 0);
        //#else
        Method button = method(mc.mouseHandler.getClass(), new String[] {"onButton"}, long.class,
                net.minecraft.client.input.MouseButtonInfo.class, int.class);
        var info = new net.minecraft.client.input.MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
        button.invoke(mc.mouseHandler, handle(w), info, PRESS);
        button.invoke(mc.mouseHandler, handle(w), info, RELEASE);
        //#endif
    }

    /** Turns the wheel where the mouse is, through the game's mouse handler; negative is down. */
    static void scroll(Minecraft mc, double notches) throws ReflectiveOperationException {
        method(mc.mouseHandler.getClass(), new String[] {"onScroll", "m_91526_", "method_1598"}, long.class, double.class,
                double.class).invoke(mc.mouseHandler, handle(mc.getWindow()), 0.0, notches);
    }

    /** True when the game's mouse is at window pixel x (26.4's mouse handler has no getters: always true there). */
    static boolean mouseAt(Minecraft mc, double rx) {
        //#if 26.4
        return true;
        //#else
        return Math.abs(mc.mouseHandler.xpos() - rx) < 0.01;
        //#endif
    }

    /** Presses and releases a key in the game's keyboard handler. */
    static void pressKey(Minecraft mc, int key) throws ReflectiveOperationException {
        Window w = mc.getWindow();
        //#if <=1.21.1
        Method keyPress = method(mc.keyboardHandler.getClass(), new String[] {"keyPress", "m_90893_", "method_1466"}, long.class,
                int.class, int.class, int.class, int.class);
        int scan = org.lwjgl.glfw.GLFW.glfwGetKeyScancode(key);
        keyPress.invoke(mc.keyboardHandler, handle(w), key, scan, PRESS, 0);
        keyPress.invoke(mc.keyboardHandler, handle(w), key, scan, RELEASE, 0);
        //#else
        Method keyPress = method(mc.keyboardHandler.getClass(), new String[] {"keyPress"}, long.class, int.class, KeyEvent.class);
        KeyEvent ev = keyEvent(key);
        keyPress.invoke(mc.keyboardHandler, handle(w), PRESS, ev);
        keyPress.invoke(mc.keyboardHandler, handle(w), RELEASE, ev);
        //#endif
    }

    //#if <=1.21.1
    //#elif <=26.2
    private static KeyEvent keyEvent(int key) {
        return new KeyEvent(key, org.lwjgl.glfw.GLFW.glfwGetKeyScancode(key), 0);
    }
    //#elif 26.3
    private static KeyEvent keyEvent(int key) {
        return new KeyEvent(key, key, 0);
    }
    //#else
    private static KeyEvent keyEvent(int key) {
        return new KeyEvent(key, key, 0, false);
    }
    //#endif

    private static Method method(Class<?> owner, String[] names, Class<?>... params) throws NoSuchMethodException {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            for (String n : names) {
                try {
                    Method m = c.getDeclaredMethod(n, params);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException ignored) {
                }
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + names[0]);
    }

    // ---- screenshots ----

    /** Takes a screenshot of the game's frame. The consumer gets the image (and closes it) once it has been read back. */
    static void screenshot(Minecraft mc, Consumer<NativeImage> then) {
        //#if <=1.21.1
        then.accept(Screenshot.takeScreenshot(mc.getMainRenderTarget()));
        //#elif 26.1.2
        Screenshot.takeScreenshot(mc.getMainRenderTarget(), then);
        //#else
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), then);
        //#endif
    }

    /** The pixel as 0xAARRGGBB (1.20.1 and 1.21.1 store it as ABGR). */
    static int argb(NativeImage image, int x, int y) {
        //#if <=1.21.1
        int p = image.getPixelRGBA(x, y);
        return p & 0xFF00FF00 | (p >> 16 & 255) | (p & 255) << 16;
        //#else
        return image.getPixel(x, y);
        //#endif
    }
}
