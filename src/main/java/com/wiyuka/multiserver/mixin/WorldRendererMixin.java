package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.memory.ObjectAllocator;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
abstract class WorldRendererMixin {
    @Inject(method = "render", at = @At("RETURN"))
    private void multiserver$glitchChunks(ObjectAllocator allocator, RenderTickCounter counter, boolean outline,
            Camera camera, Matrix4f view, Matrix4f projection, Matrix4f cullingProjection,
            GpuBufferSlice fog, Vector4f fogColor, boolean sky, CallbackInfo ci) {
        MultiServerClient.manager().animation().renderWorld(camera, view, projection);
    }

    @Inject(method = "reload(Lnet/minecraft/resource/ResourceManager;)V", at = @At("HEAD"))
    private void multiserver$retainSky(CallbackInfo ci) {
        var cache = MultiServerClient.manager().resourcePacks().cache();
        if (cache.isPreparing()) cache.detachSky();
    }
    // 隐藏世界保留区块数据，切到前台时才构建网格
    @Inject(method = {"updateBlock", "scheduleBlockRenders", "scheduleBlockRerenderIfNeeded",
            "scheduleChunkRenders3x3x3", "scheduleChunkRenders", "scheduleChunkRender*",
            "onChunkUnload", "setBlockBreakingInfo", "scheduleNeighborUpdates", "scheduleTerrainUpdate"},
            at = @At("HEAD"), cancellable = true)
    private void multiserver$skipHiddenMeshUpdates(CallbackInfo ci) {
        if (MultiServerClient.inBackground()) ci.cancel();
    }
}
