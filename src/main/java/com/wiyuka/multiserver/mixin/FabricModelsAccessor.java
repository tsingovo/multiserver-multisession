package com.wiyuka.multiserver.mixin;

import java.util.Map;
import net.minecraft.client.render.model.BakedModelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// 由 fabric 模型加载 mixin 提供
@Mixin(BakedModelManager.class)
public interface FabricModelsAccessor {
    @Accessor(value = "extraModels", remap = false)
    Map<?, ?> multiserver$getExtraModels();

    @Accessor(value = "extraModels", remap = false)
    void multiserver$setExtraModels(Map<?, ?> models);
}
