package dev.moontide.mixin;

import dev.moontide.TideScheduler;
import net.minecraft.server.network.ChunkDataSender;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Last chance before vanilla takes its chunk snapshot. Never cancel or hold a network packet. */
@Mixin(ChunkDataSender.class)
abstract class BeforeChunkSendMixin {
    @Inject(method = "sendChunkData", at = @At("HEAD"))
    private static void moontide$beforeSnapshot(ServerPlayNetworkHandler handler, ServerWorld world, WorldChunk chunk, CallbackInfo ci) {
        TideScheduler.INSTANCE.beforeSend(world, chunk, handler.player);
    }
}
