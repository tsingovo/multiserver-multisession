package com.wiyuka.multiserver.resource;

import com.wiyuka.multiserver.mixin.SodiumSpriteFinderInvoker;
import net.fabricmc.loader.api.FabricLoader;

public final class ResourceCompatibility {
    private static final boolean SODIUM_LOADED = FabricLoader.getInstance().isModLoaded("sodium");

    public static void restored() {
        if (SODIUM_LOADED) {
            SodiumSpriteFinderInvoker.multiserver$resetBlockSprites();
            SodiumSpriteFinderInvoker.multiserver$resetItemSprites();
        }
    }

    private ResourceCompatibility() {}
}
