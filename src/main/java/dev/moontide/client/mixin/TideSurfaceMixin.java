package dev.moontide.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.moontide.TideWater;
import net.minecraft.client.render.block.FluidRenderer;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Join the meshes, NOT the simulation types: vanilla still must not count tidal cells as source water. */
@Mixin(FluidRenderer.class)
abstract class TideSurfaceMixin {
    @Inject(method = "isSameFluid", at = @At("HEAD"), cancellable = true)
    private static void moontide$hideInternalFace(FluidState a, FluidState b, CallbackInfoReturnable<Boolean> cir) {
        if (TideWater.joinsVanilla(a.getFluid(), b.getFluid())) cir.setReturnValue(true);
    }

    // A thin tide and the original sea are in different vertical mesh cells. When they meet,
    // taper every shared corner to the block boundary, not to a raised vertical skirt.
    @Inject(method = "getFluidHeight(Lnet/minecraft/world/BlockRenderView;Lnet/minecraft/fluid/Fluid;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;Lnet/minecraft/fluid/FluidState;)F",
            at = @At("HEAD"), cancellable = true)
    private void moontide$tagSeaEdge(net.minecraft.world.BlockRenderView view, Fluid fluid, net.minecraft.util.math.BlockPos p,
            net.minecraft.block.BlockState state, FluidState sample, CallbackInfoReturnable<Float> result) {
        if (fluid == TideWater.FLUID && state.isAir() && TideWater.joinsVanilla(fluid, view.getFluidState(p.down()).getFluid()))
            result.setReturnValue(-2f); // sentinel distinct from solid (-1) and dry air (0)
    }

    @Inject(method = "calculateFluidHeight", at = @At("HEAD"), cancellable = true)
    private void moontide$meetSea(net.minecraft.world.BlockRenderView view, Fluid fluid, float center, float a, float b,
            net.minecraft.util.math.BlockPos diagonal, CallbackInfoReturnable<Float> result) {
        if (fluid == TideWater.FLUID && (a == -2f || b == -2f || (view.getBlockState(diagonal).isAir()
                && TideWater.joinsVanilla(fluid, view.getFluidState(diagonal.down()).getFluid())))) result.setReturnValue(0.001f);
    }

    @WrapOperation(method = "getFluidHeight(Lnet/minecraft/world/BlockRenderView;Lnet/minecraft/fluid/Fluid;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;Lnet/minecraft/fluid/FluidState;)F",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/fluid/Fluid;matchesType(Lnet/minecraft/fluid/Fluid;)Z"))
    private boolean moontide$joinCornerHeights(Fluid a, Fluid b, Operation<Boolean> original) {
        return TideWater.joinsVanilla(a, b) || original.call(a, b);
    }
}
