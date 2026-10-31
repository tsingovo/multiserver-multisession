package com.wiyuka.multiserver.mixin;

import com.wiyuka.multiserver.MultiServerClient;
import com.wiyuka.multiserver.resource.ResourceBankCache;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.realms.gui.screen.BuyRealmsScreen;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.ReloadableTexture;
import net.minecraft.client.texture.TextureContents;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceReloader;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextureManager.class)
abstract class TextureResourceMixin {
    @Shadow @Final
    public Map<Identifier, AbstractTexture> textures;

    @Inject(method = "reload", at = @At("HEAD"), cancellable = true)
    private void multiserver$forkTextures(ResourceReloader.Store store, Executor prepareExecutor,
            ResourceReloader.Synchronizer synchronizer, Executor applyExecutor, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        ResourceBankCache cache = MultiServerClient.manager().resourcePacks().cache();
        if (!cache.isPreparing()) return;
        ResourceManager resources = store.getResourceManager();
        List<Runnable> uploads = new ArrayList<>();
        List<CompletableFuture<TextureContents>> pending = new ArrayList<>();
        textures.forEach((id, texture) -> {
            if (!(texture instanceof ReloadableTexture original)) return;
            ReloadableTexture fork = new ReloadableTexture(original.getId()) {
                @Override
                public TextureContents loadContents(ResourceManager manager) throws IOException {
                    return original.loadContents(manager);
                }
            };
            var contents = CompletableFuture.supplyAsync(() -> {
                try { return fork.loadContents(resources); }
                catch (FileNotFoundException exception) {
                    MultiServerClient.LOGGER.warn("Missing texture {}", id);
                    return TextureContents.createMissing();
                } catch (IOException exception) {
                    throw new UncheckedIOException("Could not prepare texture " + id, exception);
                }
            }, prepareExecutor);
            pending.add(contents);
            uploads.add(() -> { fork.reload(contents.join()); cache.installTexture(id, fork); });
        });
        var reload = CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
                .thenCompose(synchronizer::whenPrepared).thenAcceptAsync(unused -> {
                    BuyRealmsScreen.refreshImages(resources);
                    uploads.forEach(Runnable::run);
                }, applyExecutor);
        cir.setReturnValue(reload.whenComplete((unused, failure) -> {
            // 重载失败时上传会被跳过，已准备好的贴图要在这里释放
            if (failure != null) {
                for (var contents : pending) {
                    if (!contents.isCompletedExceptionally()) contents.join().close();
                }
            }
        }));
    }
}
