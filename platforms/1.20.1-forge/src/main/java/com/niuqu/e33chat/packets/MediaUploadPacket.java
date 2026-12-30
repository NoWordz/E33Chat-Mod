package com.niuqu.e33chat.packets;

import com.niuqu.e33chat.config.ChatServerConfig;
import com.niuqu.e33chat.server.ChatServerListener;
import com.niuqu.e33chat.network.NetworkHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: one chunk of a media upload (2.3.13 server-side media
 * hosting). The upload is split into 31 KiB chunks so a
 * large image stays under the protocol packet size limit.
 */
public class MediaUploadPacket {
    // 1.20.1 limits serverbound payloads to 32767 bytes including the channel
    // discriminator, upload metadata, UTF-8 MIME type and array length.
    public static final int CHUNK_BYTES = 31 * 1024;
    private final long uploadId;
    private final int index;
    private final int totalChunks;
    private final int totalBytes;
    private final String contentType;
    private final byte[] chunk;

    public MediaUploadPacket(long uploadId, int index, int totalChunks,
                             int totalBytes, String contentType, byte[] chunk) {
        this.uploadId = uploadId;
        this.index = index;
        this.totalChunks = totalChunks;
        this.totalBytes = totalBytes;
        this.contentType = contentType != null ? contentType : "";
        this.chunk = chunk;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeLong(uploadId);
        buf.writeInt(index);
        buf.writeInt(totalChunks);
        buf.writeInt(totalBytes);
        buf.writeUtf(contentType);
        buf.writeByteArray(chunk);
    }

    // Read bounds aligned with the NeoForge payload: a hostile client must not
    // be able to push oversized strings or chunks past the decoder.
    private static final int MAX_STRING_LEN = 128;

    public static MediaUploadPacket decode(FriendlyByteBuf buf) {
        return new MediaUploadPacket(
            buf.readLong(), buf.readInt(), buf.readInt(), buf.readInt(),
            buf.readUtf(MAX_STRING_LEN), buf.readByteArray(CHUNK_BYTES));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            var sender = ctx.get().getSender();
            if (sender != null) com.niuqu.e33chat.server.MediaService.handleUpload(
                sender, uploadId, index, totalChunks, totalBytes, contentType, chunk);
        });
        ctx.get().setPacketHandled(true);
    }

    public long uploadId() { return uploadId; }
    public int index() { return index; }
    public int totalChunks() { return totalChunks; }
    public int totalBytes() { return totalBytes; }
    public String contentType() { return contentType; }
    public byte[] chunk() { return chunk; }
}
