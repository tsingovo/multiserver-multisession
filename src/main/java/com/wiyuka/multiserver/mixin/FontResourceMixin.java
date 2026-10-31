package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontManager.class)
abstract class FontResourceMixin {
    @Inject(method = "setActiveFilters", at = @At("HEAD"))
    private void multiserver$invalidateFontOptions(CallbackInfo ci) {
        MultiServerClient.manager().resourcePacks().cache().invalidateFontOptions();
    }
    @Inject(method = "reload(Lnet/minecraft/client/font/FontManager$ProviderIndex;Lnet/minecraft/util/profiler/Profiler;)V", at = @At("HEAD"))
    private void multiserver$retainFonts(CallbackInfo ci) {
        var cache = MultiServerClient.manager().resourcePacks().cache();
        if (cache.isPreparing()) cache.detachFonts();
    }
}
