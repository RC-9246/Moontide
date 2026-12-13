package dev.moontide.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.moontide.TideWater;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Close the physical 1/9 block air gap. Do not merge fluid types in flow/source-generation rules. */
@Mixin(FlowableFluid.class)
abstract class UnderTideMixin {
    @WrapOperation(method = "isFluidAboveEqual", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/fluid/Fluid;matchesType(Lnet/minecraft/fluid/Fluid;)Z"))
    private static boolean moontide$fullLowerCell(Fluid below, Fluid above, Operation<Boolean> original) {
        return (above == TideWater.FLUID && (below == Fluids.WATER || below == Fluids.FLOWING_WATER))
                || original.call(below, above);
    }
}
