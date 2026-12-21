package gtnhqol.mobsinfo.jei;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.ClientState;
import gtnhqol.mobsinfo.client.MobPage;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif

/**
 * Registers the Mob Info category with JEI (NEI Rewrite serves the same API). The category starts empty: the pages are
 * built when the server's data arrives and added to JEI's recipe manager then, replaced when the data changes.
 */
@JeiPlugin
public final class MobsInfoJeiPlugin implements IModPlugin {

    private static IJeiRuntime runtime;
    private static List<MobPage> shown = new ArrayList<>();

    //#if >=26.1.2
    @Override
    public Identifier getPluginUid() {
        return MobsInfo.id("pages");
    }
    //#else
    @Override
    public ResourceLocation getPluginUid() {
        return MobsInfo.id("pages");
    }
    //#endif

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new MobCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jei) {
        runtime = jei;
        ClientState.onChange = MobsInfoJeiPlugin::refresh;
        ClientState.open = () -> jei.getRecipesGui().showTypes(List.of(MobCategory.TYPE));
        refresh();
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
        shown = new ArrayList<>();
        ClientState.onChange = () -> {};
        ClientState.open = () -> {};
    }

    private static void refresh() {
        if (runtime == null) return;
        var manager = runtime.getRecipeManager();
        if (!shown.isEmpty()) manager.hideRecipes(MobCategory.TYPE, shown);
        shown = new ArrayList<>();
        if (ClientState.sync.mobEnabled) shown = ClientState.buildMobPages();
        MobCategory.height = 105;
        for (MobPage p : shown) MobCategory.height = Math.max(MobCategory.height, p.height);
        if (!shown.isEmpty()) manager.addRecipes(MobCategory.TYPE, shown);
    }
}
