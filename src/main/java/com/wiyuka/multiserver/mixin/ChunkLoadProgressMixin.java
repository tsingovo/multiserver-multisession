package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.world.ClientChunkLoadProgress$LoadChunks")
abstract class ChunkLoadProgressMixin {
    @Shadow @Final private ClientPlayerEntity player;
    @Shadow @Final private ClientWorld world;

    @Inject(method = "isReady", at = @At("HEAD"), cancellable = true)
    private void multiserver$readyWithoutRendering(CallbackInfoReturnable<Boolean> cir) {
        if (MultiServerClient.inBackground()) {
            var pos = player.getChunkPos();
            cir.setReturnValue(world.getChunkManager().getChunk(pos.x, pos.z, ChunkStatus.FULL, false) != null);
        }
    }
}
