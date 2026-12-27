package com.niuqu.e33chat.network;
import com.niuqu.e33chat.ChatBubbleMod;

import com.niuqu.e33chat.packets.ChatMetaPayload;
import com.niuqu.e33chat.packets.ClientServerConfigGui;
import com.niuqu.e33chat.packets.ClientHelloPayload;
import com.niuqu.e33chat.packets.ConfigSyncPayload;
import com.niuqu.e33chat.packets.GroupActionPayload;
import com.niuqu.e33chat.packets.GroupChatPayload;
import com.niuqu.e33chat.packets.GroupListPayload;
import com.niuqu.e33chat.packets.ConfigSyncV2Payload;
import com.niuqu.e33chat.packets.EasyBotConfigPayload;
import com.niuqu.e33chat.packets.HistoryPayload;
import com.niuqu.e33chat.packets.MediaCapPayload;
import com.niuqu.e33chat.packets.MediaRequestPayload;
import com.niuqu.e33chat.packets.MediaResponsePayload;
import com.niuqu.e33chat.packets.MediaUploadAckPayload;
import com.niuqu.e33chat.packets.MediaUploadPayload;
import com.niuqu.e33chat.packets.QuoteSyncPayload;
import com.niuqu.e33chat.packets.ServerConfigSavePayload;
import com.niuqu.e33chat.packets.ServerConfigScreenPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public class NetworkHandler {

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // optional: joining servers without this mod must not be rejected.
        // The version string follows Forge's PROTOCOL: bump it whenever a
        // packet's wire shape changes, or a mixed pair connects and then
        // silently drops undecodable packets. See NetworkHandler there.
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(QuoteSyncPayload.TYPE, QuoteSyncPayload.STREAM_CODEC, QuoteSyncPayload::handleServer);
        registrar.playToClient(ChatMetaPayload.TYPE, ChatMetaPayload.STREAM_CODEC, ChatMetaPayload::handleClient);
        registrar.playToClient(HistoryPayload.TYPE, HistoryPayload.STREAM_CODEC, HistoryPayload::handleClient);
        registrar.playToClient(ConfigSyncPayload.TYPE, ConfigSyncPayload.STREAM_CODEC, ConfigSyncPayload::handleClient);
        registrar.playToClient(ConfigSyncV2Payload.TYPE, ConfigSyncV2Payload.STREAM_CODEC, ConfigSyncV2Payload::handleClient);
        registrar.playToClient(EasyBotConfigPayload.TYPE, EasyBotConfigPayload.STREAM_CODEC, EasyBotConfigPayload::handleClient);
        // Lambda (not a method reference): a method reference resolves its target
        // class eagerly at registration, which would load the client-only GUI class
        // on a dedicated server and trip FML's RuntimeDistCleaner. The lambda body
        // runs only when a client actually receives the packet, so the client-side
        // reference never touches server class loading.
        registrar.playToClient(ServerConfigScreenPayload.TYPE, ServerConfigScreenPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) {
                    ClientServerConfigGui.open(payload, ctx);
                }
            });
        registrar.playToServer(ServerConfigSavePayload.TYPE, ServerConfigSavePayload.STREAM_CODEC, ServerConfigSavePayload::handleServer);
        registrar.playToServer(MediaUploadPayload.TYPE, MediaUploadPayload.STREAM_CODEC, MediaUploadPayload::handleServer);
        registrar.playToServer(MediaRequestPayload.TYPE, MediaRequestPayload.STREAM_CODEC, MediaRequestPayload::handleServer);
        // Client-only handlers must not load on a dedicated server: use dist-guarded
        // lambdas (MediaClient references the client). See the ServerConfigScreenPayload
        // comment above for why a method reference would trip RuntimeDistCleaner.
        registrar.playToClient(MediaUploadAckPayload.TYPE, MediaUploadAckPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) {
                    com.niuqu.e33chat.image.MediaClient.handleAck(payload, ctx);
                }
            });
        registrar.playToClient(MediaResponsePayload.TYPE, MediaResponsePayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) {
                    com.niuqu.e33chat.image.MediaClient.handleResponse(payload, ctx);
                }
            });
        registrar.playToClient(MediaCapPayload.TYPE, MediaCapPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) {
                    MediaCapPayload.handleClient(payload, ctx);
                }
            });
        // 2.4.10 group chat: handshake / say / directory / manage. Old clients
        // drop unknown payloads harmlessly; a new client against an old server
        // just never receives group_list, so the tab strip stays hidden.
        registrar.playToServer(ClientHelloPayload.TYPE, ClientHelloPayload.STREAM_CODEC, ClientHelloPayload::handleServer);
        registrar.playToClient(GroupChatPayload.TYPE, GroupChatPayload.STREAM_CODEC, GroupChatPayload::handleClient);
        registrar.playToClient(GroupListPayload.TYPE, GroupListPayload.STREAM_CODEC, GroupListPayload::handleClient);
        registrar.playToServer(GroupActionPayload.TYPE, GroupActionPayload.STREAM_CODEC, GroupActionPayload::handleServer);
    }
}
