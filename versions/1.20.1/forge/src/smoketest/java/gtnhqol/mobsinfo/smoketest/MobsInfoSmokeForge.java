package gtnhqol.mobsinfo.smoketest;

import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** Forge entry of MobsInfo's test driver ({@link MobsInfoSmoke}). */
@Mod("mobsinfo_smoketest")
public final class MobsInfoSmokeForge {
    public MobsInfoSmokeForge() {
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        // stands in for another mod that adds a drop through the loader's event
        MinecraftForge.EVENT_BUS.addListener((LivingDropsEvent e) -> {
            var mob = e.getEntity();
            if (!BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString().equals("minecraft:glow_squid")) return;
            e.getDrops().add(new ItemEntity(mob.level(), mob.getX(), mob.getY(), mob.getZ(), new ItemStack(Items.BARRIER, 2)));
        });
        MobsInfoSmoke core = new MobsInfoSmoke();
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) core.tick();
        });
    }
}
