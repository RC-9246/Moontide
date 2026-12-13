package dev.moontide.mixin;

import dev.moontide.TideScheduler;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerWorld.class)
abstract class TerrainChangedMixin {
    // The vanilla POI implementation returns early for most terrain changes.
    @Inject(method = "onBlockChanged", at = @At("HEAD"))
    private void moontide$invalidateCoast(BlockPos pos, BlockState old, BlockState state, CallbackInfo ci) {
        TideScheduler.INSTANCE.terrainChanged((ServerWorld)(Object)this, pos, old, state);
    }
}
