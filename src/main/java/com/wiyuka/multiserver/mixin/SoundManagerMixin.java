package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
abstract class SoundManagerMixin {
    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;",
            at = @At("HEAD"), cancellable = true)
    private void multiserver$muteBackground(CallbackInfoReturnable<SoundSystem.PlayResult> cir) {
        if (MultiServerClient.inBackground()) cir.setReturnValue(SoundSystem.PlayResult.NOT_STARTED);
    }

    @Inject(method = {"play(Lnet/minecraft/client/sound/SoundInstance;I)V", "playNextTick", "stopAll", "stopSounds"},
            at = @At("HEAD"), cancellable = true)
    private void multiserver$ignoreBackgroundSoundChanges(CallbackInfo ci) {
        if (MultiServerClient.inBackground()) ci.cancel();
    }
}
