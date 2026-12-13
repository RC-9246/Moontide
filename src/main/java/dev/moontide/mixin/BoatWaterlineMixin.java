package dev.moontide.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.moontide.TideWater;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Boat bottoms can be in vanilla water while the actual surface is one block above them. */
@Mixin(BoatEntity.class)
abstract class BoatWaterlineMixin {
    // Vanilla samples the highest corner *before* applying buoyancy. A bow hitting even
    // depth 1 can therefore switch the entire hull into the sinking branch. Allow a small
    // freeboard tolerance on the exposed tide only; truly submerged boats still sink.
    @WrapOperation(method = "getUnderWaterLocation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/fluid/FluidState;getHeight(Lnet/minecraft/world/BlockView;Lnet/minecraft/util/math/BlockPos;)F"))
    private float moontide$bowClearance(FluidState state, BlockView view, BlockPos pos, Operation<Float> original) {
        float height = original.call(state,view,pos);
        return state.isOf(TideWater.FLUID) && height < 1f ? Math.max(0f,height - 0.25f) : height;
    }

    @WrapOperation(method = {"checkBoatInWater", "getWaterHeightBelow"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/fluid/FluidState;getHeight(Lnet/minecraft/world/BlockView;Lnet/minecraft/util/math/BlockPos;)F"))
    private float moontide$surface(FluidState state, BlockView view, BlockPos pos, Operation<Float> original) {
        if (state.isOf(Fluids.WATER) || state.isOf(Fluids.FLOWING_WATER)) {
            var above = view.getFluidState(pos.up());
            if (above.isOf(TideWater.FLUID)) return 1f + above.getHeight();
        }
        return original.call(state, view, pos);
    }
}
