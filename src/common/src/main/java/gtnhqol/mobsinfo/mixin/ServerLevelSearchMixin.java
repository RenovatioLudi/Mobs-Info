package gtnhqol.mobsinfo.mixin;

import com.mojang.datafixers.util.Pair;
import gtnhqol.mobsinfo.server.WorldSearch;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No structure or biome searches while {@link WorldSearch} is off. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelSearchMixin {

    /**
     * Before the generator, whichever class it is, and after the level's own checks (unknown tag, and until 26.2
     * structures turned off; later the generator checks that one, so it is checked here).
     */
    //#if >=26.3
    // the search is in the HolderSet method; the name alone would pick the TagKey one, which only passes on to it
    @Inject(method = "findNearestMapStructure(Lnet/minecraft/core/HolderSet;Lnet/minecraft/core/BlockPos;IZ)Lnet/minecraft/core/BlockPos;",
    //#else
    @Inject(method = "findNearestMapStructure",
    //#endif
            cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerChunkCache;getGenerator()Lnet/minecraft/world/level/chunk/ChunkGenerator;"))
    private void mobsinfo$noStructureSearch(CallbackInfoReturnable<BlockPos> cir) {
        if (!WorldSearch.off()) return;
        //#if >=26.3
        if (!((ServerLevel) (Object) this).getServer().getWorldGenSettings().options().generateStructures()) {
            cir.setReturnValue(null);
            return;
        }
        //#endif
        cir.setReturnValue(BlockPos.ZERO);
    }

    @Inject(method = "findClosestBiome3d", at = @At("HEAD"), cancellable = true)
    private void mobsinfo$noBiomeSearch(Predicate<Holder<Biome>> test, BlockPos origin, int radius, int horizontal,
            int vertical, CallbackInfoReturnable<Pair<BlockPos, Holder<Biome>>> cir) {
        if (!WorldSearch.off()) return;
        ServerLevel level = (ServerLevel) (Object) this;
        cir.setReturnValue(level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes().stream().filter(test)
                .findFirst().map(biome -> Pair.of(BlockPos.ZERO, biome)).orElse(null));
    }
}
