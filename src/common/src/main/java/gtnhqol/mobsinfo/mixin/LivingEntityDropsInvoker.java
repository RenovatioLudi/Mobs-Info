package gtnhqol.mobsinfo.mixin;

//#if >=1.21.1
import net.minecraft.server.level.ServerLevel;
//#endif
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The drop code a death runs, so that {@link gtnhqol.mobsinfo.server.CodeDrops} can run it without a death. */
@Mixin(LivingEntity.class)
public interface LivingEntityDropsInvoker {

    //#if >=26.1.2
    @Invoker("dropFromLootTable")
    void mobsinfo$dropFromLootTable(ServerLevel level, DamageSource source, boolean hitByPlayer);

    @Invoker("dropCustomDeathLoot")
    void mobsinfo$dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hitByPlayer);

    @Invoker("dropEquipment")
    void mobsinfo$dropEquipment(ServerLevel level);
    //#elif >=1.21.1
    @Invoker("dropFromLootTable")
    void mobsinfo$dropFromLootTable(DamageSource source, boolean hitByPlayer);

    @Invoker("dropCustomDeathLoot")
    void mobsinfo$dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hitByPlayer);

    @Invoker("dropEquipment")
    void mobsinfo$dropEquipment();
    //#else
    @Invoker("dropFromLootTable")
    void mobsinfo$dropFromLootTable(DamageSource source, boolean hitByPlayer);

    @Invoker("dropCustomDeathLoot")
    void mobsinfo$dropCustomDeathLoot(DamageSource source, int looting, boolean hitByPlayer);

    @Invoker("dropEquipment")
    void mobsinfo$dropEquipment();
    //#endif
}
