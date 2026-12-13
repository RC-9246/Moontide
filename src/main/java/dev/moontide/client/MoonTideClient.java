package dev.moontide.client;

import dev.moontide.TideWater;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.fluid.Fluids;

public final class MoonTideClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        var handlers = FluidRenderHandlerRegistry.INSTANCE;
        handlers.register(TideWater.FLUID, handlers.get(Fluids.WATER));
        BlockRenderLayerMap.INSTANCE.putFluid(TideWater.FLUID, RenderLayer.getTranslucent());
    }
}
