package com.niuqu.e33chat.server;

import com.niuqu.e33chat.network.MediaResponsePayload;
import com.niuqu.e33chat.network.MediaUploadAckPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Server-side media hosting business logic (rate limit, chunked download,
 * chunked upload session). The payload classes keep only codecs and
 * ChatBubbleMod routes into here.
 *
 * Extracted from ChatBubbleMod's MediaUploadPayload / MediaRequestPayload
 * receivers during the 2.3.14 restructure; behaviour unchanged.
 */
public final class MediaService {
    private MediaService() {}

    /** Client requests a download: rate-limit check, existence check, chunked reply. */
    public static void handleRequest(ServerPlayerEntity sender, DiskMediaStore store, String mediaId) {
        if (!store.allowTransfer(sender.getName().getString())) {
            sendNotFound(sender, mediaId);
            return;
        }
        long size = store.sizeOf(mediaId);
        if (size <= 0 || size > DiskMediaStore.MAX_SINGLE_BYTES) {
            sendNotFound(sender, mediaId);
            return;
        }
        int total = DiskMediaStore.totalChunksFor(size);
        downloads.addLast(new Download(sender, store, mediaId, 0, total));
    }

    private record Download(ServerPlayerEntity player, DiskMediaStore store, String id, int index, int total) {}
    private static final java.util.Deque<Download> downloads = new java.util.ArrayDeque<>();

    public static void disconnect(ServerPlayerEntity player) {
        downloads.removeIf(job -> job.player() == player);
    }

    public static void stop() { downloads.clear(); }

    /** Server thread only. Share two 512 KiB chunks per tick across active transfers. */
    public static void tick() {
        for (int budget = 2; budget > 0 && !downloads.isEmpty(); budget--) {
            var job = downloads.removeFirst();
            var sender = job.player();
            var mediaId = job.id();
            int i = job.index(), total = job.total();
            byte[] chunk = job.store().readChunk(mediaId, i, total);
            if (chunk == null) {
                sendNotFound(sender, mediaId);
                continue;
            }
            ServerPlayNetworking.send(sender, new MediaResponsePayload(mediaId, i, total, chunk));
            if (i + 1 < total) downloads.addLast(new Download(sender, job.store(), mediaId, i + 1, total));
        }
    }

    private static void sendNotFound(ServerPlayerEntity sender, String mediaId) {
        // not-found sentinel: MediaResponsePayload(mediaId, 0, 1, empty)
        ServerPlayNetworking.send(sender, new MediaResponsePayload(mediaId, 0, 1, new byte[0]));
    }

    /** One chunk of an upload; acks with the media id when the upload completes. */
    public static void handleUpload(ServerPlayerEntity sender, DiskMediaStore store, boolean mediaEnabled,
                                    boolean autoClean, long uploadId, int index, int totalChunks,
                                    int totalBytes, String contentType, byte[] chunk) {
        if (!mediaEnabled) {
            ServerPlayNetworking.send(sender, new MediaUploadAckPayload(uploadId, null, "disabled"));
            return;
        }
        String result;
        if (index == 0) {
            if (!store.allowTransfer(sender.getName().getString())) {
                ServerPlayNetworking.send(sender, new MediaUploadAckPayload(uploadId, null, "rate limited"));
                return;
            }
            result = store.beginUpload(uploadId, sender.getName().getString(),
                totalChunks, totalBytes, contentType);
            if (result == null) {
                // Chunk 0 also carries data — feed it through acceptChunk so a
                // single-chunk upload completes (and acks) instead of hanging.
                result = store.acceptChunk(uploadId, index, chunk);
            }
        } else {
            result = store.acceptChunk(uploadId, index, chunk);
        }
        if (result == null) return; // upload still in progress
        store.discardUpload(uploadId);
        if (DiskMediaStore.isValidMediaId(result) && autoClean)
            store.cleanupExpiredThrottled();
        ServerPlayNetworking.send(sender,
            DiskMediaStore.isValidMediaId(result)
                ? new MediaUploadAckPayload(uploadId, result, null)
                : new MediaUploadAckPayload(uploadId, null, result));
    }
}
