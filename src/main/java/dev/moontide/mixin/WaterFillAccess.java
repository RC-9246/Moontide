package dev.moontide.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.Fluid;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Ask vanilla whether flowing water may enter, without scheduling uncontrolled water ticks. */
@Mixin(FlowableFluid.class)
public interface WaterFillAccess {
    @Invoker("canFill")
    boolean moontide$canFill(BlockView view, BlockPos pos, BlockState state, Fluid fluid);
}
