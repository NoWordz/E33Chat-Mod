package com.niuqu.e33chat;
import com.niuqu.e33chat.config.ChatBubbleConfigScreen;
import com.niuqu.e33chat.render.RoundRectRenderer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = ChatBubbleMod.MODID, dist = Dist.CLIENT)
public class ChatBubbleClientSetup {
    public ChatBubbleClientSetup(ModContainer container, IEventBus modEventBus) {
        container.registerExtensionPoint(IConfigScreenFactory.class,
            (modContainer, screen) -> new ChatBubbleConfigScreen(screen));
        NeoForge.EVENT_BUS.register(new ChatBubbleClientListener());

        modEventBus.addListener(this::onClientSetup);
        modEventBus.addListener(RoundRectRenderer::registerShaders);
        modEventBus.addListener(this::registerReloadListener);
        com.niuqu.e33chat.store.ChatMessageStore.setMessageEffectObserver(
            new com.niuqu.e33chat.chat.notification.ChatMessageEffects());
    }

    private void registerReloadListener(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new PreparableReloadListener() {
            @Override
            public CompletableFuture<Void> reload(PreparableReloadListener.PreparationBarrier barrier, ResourceManager resourceManager,
                                                  ProfilerFiller prepProfiler, ProfilerFiller reloadProfiler,
                                                  Executor backgroundExecutor, Executor gameExecutor) {
                return CompletableFuture.supplyAsync(() -> {
                    var emoji = new com.niuqu.e33chat.render.EmojiResources();
                    resourceManager.listResources("emoji", id -> id.getNamespace().equals("modernui"))
                            .forEach((id, resource) -> emoji.add(id.getPath(), resource::open));
                    return emoji;
                }, backgroundExecutor).thenCompose(barrier::wait).thenAcceptAsync(emoji -> {
                    emoji.apply();
                    com.niuqu.e33chat.render.UiLabel.clear();
                    com.niuqu.e33chat.render.ChatBubbleScreen.onClientResourceReload();
                }, gameExecutor);
            }
        });
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        ChatBubbleMod.LOGGER.info("E33Chat client setup done");
    }
}
