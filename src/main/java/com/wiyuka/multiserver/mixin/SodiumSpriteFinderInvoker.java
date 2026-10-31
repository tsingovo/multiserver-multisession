package com.wiyuka.multiserver.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.texture.SpriteFinderCache", remap = false)
public interface SodiumSpriteFinderInvoker {
    @Invoker("resetSpriteFinder")
    static void multiserver$resetBlockSprites() { throw new AssertionError(); }

    @Invoker("resetItemSpriteFinder")
    static void multiserver$resetItemSprites() { throw new AssertionError(); }
}
