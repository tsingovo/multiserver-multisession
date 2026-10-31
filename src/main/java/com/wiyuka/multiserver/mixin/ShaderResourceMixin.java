package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.gl.ShaderLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderLoader.class)
abstract class ShaderResourceMixin {
    @Inject(method = "apply(Lnet/minecraft/client/gl/ShaderLoader$Definitions;Lnet/minecraft/resource/ResourceManager;Lnet/minecraft/util/profiler/Profiler;)V", at = @At("HEAD"))
    private void multiserver$retainShaders(CallbackInfo ci) {
        var cache = MultiServerClient.manager().resourcePacks().cache();
        if (cache.isPreparing()) cache.detachShaders();
    }
}
