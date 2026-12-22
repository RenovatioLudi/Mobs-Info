package gtnhqol.mobsinfo.smoketest;

import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge entry of MobsInfo's test driver ({@link MobsInfoSmoke}). */
@Mod(value = "mobsinfo_smoketest", dist = Dist.CLIENT)
public final class MobsInfoSmokeNeoForge {
    public MobsInfoSmokeNeoForge() {
        // stands in for another mod that adds a drop through the loader's event
        NeoForge.EVENT_BUS.addListener((LivingDropsEvent e) -> {
            var mob = e.getEntity();
            if (!BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString().equals("minecraft:glow_squid")) return;
            e.getDrops().add(new ItemEntity(mob.level(), mob.getX(), mob.getY(), mob.getZ(), new ItemStack(Items.BARRIER, 2)));
        });
        MobsInfoSmoke core = new MobsInfoSmoke();
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> core.tick());
    }
}
