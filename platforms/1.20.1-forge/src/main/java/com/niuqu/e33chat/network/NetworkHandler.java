package com.niuqu.e33chat.network;
import com.niuqu.e33chat.ChatBubbleMod;

import com.niuqu.e33chat.packets.ChatMetaPacket;
import com.niuqu.e33chat.packets.ConfigSyncPacket;
import com.niuqu.e33chat.packets.ConfigSyncV2Packet;
import com.niuqu.e33chat.packets.HistoryPacket;
import com.niuqu.e33chat.packets.QuoteSyncPacket;
import com.niuqu.e33chat.packets.ServerConfigSavePacket;
import com.niuqu.e33chat.packets.ServerConfigScreenPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public class NetworkHandler {
    /** Handshake version. Bump it whenever a packet's WIRE SHAPE changes:
     *  the handshake is the only guard against a mixed pair, and a stale
     *  number lets one connect and then silently drop undecodable packets.
     *  2.4.10 appended groupsEnabled to ServerConfigDto, so "1" already
     *  described a shape that no longer exists; it is kept only because
     *  2.4.13 ships no further field change and bumping here would reject
     *  a compatible 2.4.10-2.4.12 peer. Next shape change bumps to "2". */
    private static final String PROTOCOL = "1";
    public static SimpleChannel CHANNEL;
    public static SimpleChannel QUOTES;

    public static void register() {
        CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ChatBubbleMod.MODID, "main"),
            () -> PROTOCOL,
            NetworkRegistry.acceptMissingOr(PROTOCOL),
            NetworkRegistry.acceptMissingOr(PROTOCOL)
        );

        // Older servers broadcast private quote metadata. Never send on the legacy channel.
        QUOTES = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ChatBubbleMod.MODID, "quote_route"),
            () -> PROTOCOL, NetworkRegistry.acceptMissingOr(PROTOCOL), NetworkRegistry.acceptMissingOr(PROTOCOL));
        QUOTES.messageBuilder(QuoteSyncPacket.class, 0)
            .encoder(QuoteSyncPacket::encode)
            .decoder(QuoteSyncPacket::decode)
            .consumerMainThread(QuoteSyncPacket::handle)
            .add();

        CHANNEL.messageBuilder(ChatMetaPacket.class, 1)
            .encoder(ChatMetaPacket::encode)
            .decoder(ChatMetaPacket::decode)
            .consumerMainThread(ChatMetaPacket::handle)
            .add();

        CHANNEL.messageBuilder(HistoryPacket.class, 2)
            .encoder(HistoryPacket::encode)
            .decoder(HistoryPacket::decode)
            .consumerMainThread(HistoryPacket::handle)
            .add();

        CHANNEL.messageBuilder(ConfigSyncPacket.class, 3)
            .encoder(ConfigSyncPacket::encode)
            .decoder(ConfigSyncPacket::decode)
            .consumerMainThread(ConfigSyncPacket::handle)
            .add();

        CHANNEL.messageBuilder(ConfigSyncV2Packet.class, 4)
            .encoder(ConfigSyncV2Packet::encode)
            .decoder(ConfigSyncV2Packet::decode)
            .consumerMainThread(ConfigSyncV2Packet::handle)
            .add();

        CHANNEL.messageBuilder(ServerConfigScreenPacket.class, 5)
            .encoder(ServerConfigScreenPacket::encode)
            .decoder(ServerConfigScreenPacket::decode)
            .consumerMainThread(ServerConfigScreenPacket::handle)
            .add();

        CHANNEL.messageBuilder(ServerConfigSavePacket.class, 6)
            .encoder(ServerConfigSavePacket::encode)
            .decoder(ServerConfigSavePacket::decode)
            .consumerMainThread(ServerConfigSavePacket::handle)
            .add();

        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.MediaUploadPacket.class, 7)
            .encoder(com.niuqu.e33chat.packets.MediaUploadPacket::encode)
            .decoder(com.niuqu.e33chat.packets.MediaUploadPacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.MediaUploadPacket::handle)
            .add();

        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.MediaRequestPacket.class, 8)
            .encoder(com.niuqu.e33chat.packets.MediaRequestPacket::encode)
            .decoder(com.niuqu.e33chat.packets.MediaRequestPacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.MediaRequestPacket::handle)
            .add();

        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.MediaCapPacket.class, 9)
            .encoder(com.niuqu.e33chat.packets.MediaCapPacket::encode)
            .decoder(com.niuqu.e33chat.packets.MediaCapPacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.MediaCapPacket::handle)
            .add();

        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.MediaUploadAckPacket.class, 10)
            .encoder(com.niuqu.e33chat.packets.MediaUploadAckPacket::encode)
            .decoder(com.niuqu.e33chat.packets.MediaUploadAckPacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.MediaUploadAckPacket::handle)
            .add();

        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.MediaResponsePacket.class, 11)
            .encoder(com.niuqu.e33chat.packets.MediaResponsePacket::encode)
            .decoder(com.niuqu.e33chat.packets.MediaResponsePacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.MediaResponsePacket::handle)
            .add();

        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.EasyBotConfigPacket.class, 12)
            .encoder(com.niuqu.e33chat.packets.EasyBotConfigPacket::encode)
            .decoder(com.niuqu.e33chat.packets.EasyBotConfigPacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.EasyBotConfigPacket::handle)
            .add();

        // 2.4.10 group chat: handshake / say / directory / manage (ids 13-16).
        // Old clients safely drop unknown ids; a new client against an old
        // server just never receives id 15, so the tab strip stays hidden.
        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.ClientHelloPacket.class, 13)
            .encoder(com.niuqu.e33chat.packets.ClientHelloPacket::encode)
            .decoder(com.niuqu.e33chat.packets.ClientHelloPacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.ClientHelloPacket::handle)
            .add();

        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.GroupChatPacket.class, 14)
            .encoder(com.niuqu.e33chat.packets.GroupChatPacket::encode)
            .decoder(com.niuqu.e33chat.packets.GroupChatPacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.GroupChatPacket::handle)
            .add();

        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.GroupListPacket.class, 15)
            .encoder(com.niuqu.e33chat.packets.GroupListPacket::encode)
            .decoder(com.niuqu.e33chat.packets.GroupListPacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.GroupListPacket::handle)
            .add();

        CHANNEL.messageBuilder(com.niuqu.e33chat.packets.GroupActionPacket.class, 16)
            .encoder(com.niuqu.e33chat.packets.GroupActionPacket::encode)
            .decoder(com.niuqu.e33chat.packets.GroupActionPacket::decode)
            .consumerMainThread(com.niuqu.e33chat.packets.GroupActionPacket::handle)
            .add();
    }
}
