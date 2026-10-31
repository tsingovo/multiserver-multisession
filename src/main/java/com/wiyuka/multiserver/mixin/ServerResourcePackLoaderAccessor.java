package com.wiyuka.multiserver.mixin;

import java.net.Proxy;
import java.util.List;
import java.util.concurrent.Executor;
import net.minecraft.client.resource.server.DownloadQueuer;
import net.minecraft.client.resource.server.ReloadScheduler;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import net.minecraft.client.session.Session;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.util.Downloader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ServerResourcePackLoader.class)
public interface ServerResourcePackLoaderAccessor {
    @Accessor("downloader") Downloader multiserver$getDownloader();
    @Invoker("createDownloadQueuer") DownloadQueuer multiserver$createDownloader(Downloader downloader, Executor executor, Session session, Proxy proxy);
    @Invoker("toProfiles") List<ResourcePackProfile> multiserver$validate(List<ReloadScheduler.PackInfo> packs);
    @Invoker("reload") void multiserver$reload(ReloadScheduler.ReloadContext context);
}
