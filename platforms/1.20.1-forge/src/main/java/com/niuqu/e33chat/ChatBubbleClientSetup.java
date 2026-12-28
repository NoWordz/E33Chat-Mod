package com.niuqu.e33chat;
import com.niuqu.e33chat.config.ChatBubbleConfigScreen;
import com.niuqu.e33chat.render.RoundRectRenderer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = ChatBubbleMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ChatBubbleClientSetup {
    public static void init() {
        ModLoadingContext.get().registerExtensionPoint(
            ConfigScreenHandler.ConfigScreenFactory.class,
            () -> new ConfigScreenHandler.ConfigScreenFactory(
                (mc, screen) -> new ChatBubbleConfigScreen(screen)));
        FMLJavaModLoadingContext.get().getModEventBus().addListener(RoundRectRenderer::registerShaders);
        MinecraftForge.EVENT_BUS.register(new ChatBubbleClientListener());
        com.niuqu.e33chat.store.ChatMessageStore.setMessageEffectObserver(
            new com.niuqu.e33chat.chat.notification.ChatMessageEffects());
    }

    // Register before the first reload: FMLClientSetupEvent is already too late.
    @SubscribeEvent
    public static void registerReloadListener(RegisterClientReloadListenersEvent event) {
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
}
