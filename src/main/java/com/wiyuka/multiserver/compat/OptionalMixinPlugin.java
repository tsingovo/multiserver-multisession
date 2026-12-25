package com.wiyuka.multiserver.compat;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class OptionalMixinPlugin implements IMixinConfigPlugin {
    public static final String AUTH_SCREEN = "me.axieum.mcmod.authme.api.gui.screen.MicrosoftAuthScreen";

    public static boolean supportsAuthMe() {
        return FabricLoader.getInstance().getModContainer("authme")
                .map(mod -> "9.1.0+1.21.11".equals(mod.getMetadata().getVersion().getFriendlyString())).orElse(false);
    }

    @Override public boolean shouldApplyMixin(String target, String mixin) {
        return !AUTH_SCREEN.equals(target) || supportsAuthMe();
    }

    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
