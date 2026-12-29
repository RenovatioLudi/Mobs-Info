package gtnhqol.mobsinfo.jei;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.ClientState;
import gtnhqol.mobsinfo.client.FishingPage;
import gtnhqol.mobsinfo.client.MobPage;
import gtnhqol.mobsinfo.client.VillagerPage;
import gtnhqol.mobsinfo.data.Stacks;
import gtnhqol.mobsinfo.data.SyncData;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif

/**
 * Registers the three categories with JEI (NEI Rewrite serves the same API). The categories start empty: the pages are
 * built when the server's data arrives and added to JEI's recipe manager then, replaced when the data changes.
 */
@JeiPlugin
public final class MobsInfoJeiPlugin implements IModPlugin {

    private static IJeiRuntime runtime;
    private static List<MobPage> mobs = new ArrayList<>();
    private static List<VillagerPage> villagers = new ArrayList<>();
    private static List<FishingPage> fishing = new ArrayList<>();
    private static Object lastSync;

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

    /** A spawner's mob tells spawners apart, so that U on one shows that mob's page, and a plain one shows nothing. */
    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        registration.registerSubtypeInterpreter(net.minecraft.world.item.Items.SPAWNER, new ISubtypeInterpreter<>() {
            @Override
            public Object getSubtypeData(net.minecraft.world.item.ItemStack stack, UidContext context) {
                String mob = Stacks.spawnerMob(stack);
                return mob.isEmpty() ? null : mob;
            }
            //#if <=1.21.1

            @Override
            public String getLegacyStringSubtypeInfo(net.minecraft.world.item.ItemStack stack, UidContext context) {
                return Stacks.spawnerMob(stack);
            }
            //#endif
        });
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var helper = registration.getJeiHelpers().getGuiHelper();
        IRecipeCategory<MobPage> mobCategory;
        IRecipeCategory<VillagerPage> villagerCategory;
        try { // NEI Rewrite gives each page its own height
            mobCategory = NeiCompat.mobs(helper);
            villagerCategory = NeiCompat.villagers(helper);
        } catch (LinkageError e) {
            mobCategory = new MobCategory(helper);
            villagerCategory = new VillagerCategory(helper);
        }
        registration.addRecipeCategories(mobCategory, villagerCategory, new FishingCategory(helper));
    }

    @Override
    public void registerRecipeCatalysts(mezz.jei.api.registration.IRecipeCatalystRegistration registration) {
        // GTNH's catalysts (IMCForNEI): U on one of these opens the category's whole list
        registration.addRecipeCatalyst(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD),
                MobCategory.TYPE);
        registration.addRecipeCatalyst(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD),
                VillagerCategory.TYPE);
        registration.addRecipeCatalyst(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.VILLAGER_SPAWN_EGG),
                VillagerCategory.TYPE);
        registration.addRecipeCatalyst(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FISHING_ROD),
                FishingCategory.TYPE);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jei) {
        runtime = jei;
        try {
            NeiCompat.addDropChances();
        } catch (LinkageError e) {
            // plain JEI, or a NEI Rewrite without the call: the chances stay in the tooltips only
        }
        VillagerPage.fit = MobsInfoJeiPlugin::villagerRows;
        ClientState.onChange = MobsInfoJeiPlugin::refresh;
        ClientState.open = () -> jei.getRecipesGui().showTypes(
                List.of(MobCategory.TYPE, VillagerCategory.TYPE, FishingCategory.TYPE));
        ClientState.openMobs = () -> jei.getRecipesGui().showTypes(List.of(MobCategory.TYPE));
        ClientState.openVillagers = () -> jei.getRecipesGui().showTypes(List.of(VillagerCategory.TYPE));
        refresh();
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
        // JEI asks the categories their height while it registers them again, before there is a new runtime
        VillagerCategory.pages = List.of();
        VillagerPage.fit = () -> Integer.MAX_VALUE;
        mobs = new ArrayList<>();
        villagers = new ArrayList<>();
        fishing = new ArrayList<>();
        lastSync = null;
        ClientState.onChange = () -> {};
        ClientState.open = () -> {};
        ClientState.openMobs = () -> {};
        ClientState.openVillagers = () -> {};
    }

    private static void refresh() {
        if (runtime == null) return;
        // the killed list changes nothing unless hidden mode locks pages, and older NEI Rewrite builds cannot take pages back
        IRecipeManager manager = runtime.getRecipeManager();
        if (lastSync == ClientState.sync && !ClientState.sync.hidden) {
            replace(manager);
            return;
        }
        ClientState.REPLACED.clear();
        if (!mobs.isEmpty()) manager.hideRecipes(MobCategory.TYPE, mobs);
        mobs = ClientState.sync.mobEnabled ? ClientState.buildMobPages() : new ArrayList<>();
        MobCategory.height = 105;
        for (MobPage p : mobs) MobCategory.height = Math.max(MobCategory.height, p.height);
        if (!mobs.isEmpty()) manager.addRecipes(MobCategory.TYPE, mobs);

        // the villager and fishing pages change only with the server's data, not with the killed list
        if (lastSync == ClientState.sync) return;
        lastSync = ClientState.sync;
        if (!villagers.isEmpty()) manager.hideRecipes(VillagerCategory.TYPE, villagers);
        if (!fishing.isEmpty()) manager.hideRecipes(FishingCategory.TYPE, fishing);
        villagers = ClientState.sync.villagerEnabled ? ClientState.buildVillagerPages() : new ArrayList<>();
        fishing = new ArrayList<>();
        if (ClientState.sync.fishingEnabled && !ClientState.sync.fishing.isEmpty()) {
            fishing.add(new FishingPage(ClientState.sync.fishing));
        }
        VillagerCategory.pages = villagers;
        FishingCategory.height = 105;
        for (FishingPage p : fishing) FishingCategory.height = Math.max(FishingCategory.height, p.height);
        if (!villagers.isEmpty()) manager.addRecipes(VillagerCategory.TYPE, villagers);
        if (!fishing.isEmpty()) manager.addRecipes(FishingCategory.TYPE, fishing);
    }

    /**
     * Swaps in the pages the server has finished one at a time. A swapped page moves to the end of its category until the
     * whole data arrives again: rebuilding every page for each one would leave the viewer holding thousands of hidden ones.
     */
    private static void replace(IRecipeManager manager) {
        if (ClientState.REPLACED.isEmpty()) return;
        var places = ClientState.allPlaces();
        for (SyncData.Mob mob : ClientState.sync.mobs) {
            if (!ClientState.REPLACED.contains(mob.id)) continue;
            for (int i = 0; i < mobs.size(); i++) {
                if (!mobs.get(i).mob.id.equals(mob.id)) continue;
                MobPage page = new MobPage(mob, ClientState.isUnlocked(mob.id), places);
                manager.hideRecipes(MobCategory.TYPE, List.of(mobs.get(i)));
                MobCategory.height = Math.max(MobCategory.height, page.height);
                manager.addRecipes(MobCategory.TYPE, List.of(page));
                mobs.set(i, page);
                break;
            }
        }
        ClientState.REPLACED.clear();
    }

    /** NEI Rewrite scrolls a tall page. JEI cuts it off, so there only the rows that fit its window are shown. */
    private static int villagerRows() {
        if (runtime.getRecipesGui().getClass().getName().startsWith("codechicken.")) return Integer.MAX_VALUE;
        // JEI's window takes about 100 of the screen's height (18 more with its search bar in the middle), and by
        // default is no taller than 350 however tall the screen, which leaves 290 for a page
        int screen = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int room = Math.min(screen - 118, 290) - VillagerPage.TRADES_Y - 10;
        return Math.max(1, room / 20);
    }
}
