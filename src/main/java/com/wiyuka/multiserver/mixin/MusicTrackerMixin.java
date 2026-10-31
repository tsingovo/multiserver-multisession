package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.sound.MusicTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MusicTracker.class)
abstract class MusicTrackerMixin {
    @Inject(method = "stop()V", at = @At("HEAD"), cancellable = true)
    private void multiserver$keepForegroundMusic(CallbackInfo ci) {
        if (MultiServerClient.inBackground()) ci.cancel();
    }
}
