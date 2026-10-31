package com.wiyuka.multiserver.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.texture.AtlasManager;
import net.minecraft.resource.ResourceReloader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AtlasManager.class)
abstract class AtlasResourceMixin {
    @WrapMethod(method = "prepareSharedState")
    private void multiserver$preparePrivateAtlases(ResourceReloader.Store store, Operation<Void> original) {
        var cache = MultiServerClient.manager().resourcePacks().cache();
        if (cache.isPreparing()) cache.prepareAtlases(() -> original.call(store));
        else original.call(store);
    }

    @Inject(method = "logDuplicates", at = @At("HEAD"))
    private void multiserver$installAtlases(CallbackInfo ci) {
        var cache = MultiServerClient.manager().resourcePacks().cache();
        if (cache.isPreparing()) cache.uploadAtlases();
    }
}
