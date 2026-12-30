package com.niuqu.e33chat.render;

import net.minecraft.client.texture.NativeImage;
import com.mojang.logging.LogUtils;
import com.niuqu.e33chat.ChatBubbleClientSetup;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Path;

/**
 * Custom chat-panel background image (2.4.10, client-only).
 *
 * The user picks a picture (config `panel_bg_image`); it is decoded off-thread,
 * uploaded once as a DynamicTexture and drawn stretched over the panel area
 * ("cover": aspect preserved, center-cropped). Missing/broken files fall back
 * to the default PANEL_BG texture (logged once per path). An empty path or a
 * failed load always renders the stock panel, so a bad config can never break
 * the chat screen.
 */
public final class PanelBackground {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Identifier ID = Identifier.of("e33chat", "panel_bg_custom");

    private static final Object LOCK = new Object();
    private static String loadedKey = null;
    private static boolean registered;
    private static boolean failed;
    private static boolean warnedPath;
    private static int texW, texH;

    private PanelBackground() {}

    /** True when a custom image is loaded and ready to draw. */
    public static boolean available() {
        return registered && !failed && texW > 0 && texH > 0;
    }

    /** True while a decode/upload is in flight (the crop editor waits on this). */
    public static boolean loading() {
        synchronized (LOCK) {
            return loadedKey != null && !loadedKey.isEmpty() && !registered && !failed;
        }
    }

    /** True when the most recent load attempt failed (bad path / unreadable). */
    public static boolean failed() {
        synchronized (LOCK) {
            return failed;
        }
    }

    /**
     * Main-thread: (re)load when the configured path changed; no-op otherwise.
     *
     * <p>Every screen that shows the picture has to call this, not just the chat
     * panel: the decode starts here, and the crop editor used to open with
     * nothing because only the chat screen ever triggered the load.
     */
    public static void ensureLoaded() {
        ensureLoaded(ChatBubbleClientSetup.config().panelBgImage());
    }

    public static void ensureLoaded(String raw) {
        String key = raw == null ? "" : raw.trim();
        synchronized (LOCK) {
            if (key.equals(loadedKey)) return;
            // Path changed: drop the old texture synchronously so the very next
            // frame draws the fallback instead of a stale picture.
            unloadLocked();
            loadedKey = key;
            failed = false;
            warnedPath = false;
            if (key.isEmpty()) return;
        }
        File file = resolve(key);
        if (file == null || !file.isFile()) {
            synchronized (LOCK) {
                failed = true;
                if (!warnedPath) {
                    warnedPath = true;
                    LOGGER.info("[e33chat] panel background not found: {}", key);
                }
            }
            return;
        }
        final String forKey = key;
        com.niuqu.e33chat.image.ImageLoader.executor().execute(() -> {
            NativeImage img = null;
            try (FileInputStream in = new FileInputStream(file)) {
                if (file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".png")) {
                    img = NativeImage.read(in);
                } else {
                    // NativeImage on newer clients accepts PNG only. GIF wallpapers use frame zero.
                    var picture = javax.imageio.ImageIO.read(in);
                    if (picture == null) throw new java.io.IOException("Unsupported wallpaper format");
                    img = com.niuqu.e33chat.image.RasterImageDecoder.fromBufferedImage(picture);
                }
                if (img.getWidth() <= 0 || img.getHeight() <= 0) throw new IllegalStateException("empty image");
                final NativeImage decoded = img;
                img = null;
                MinecraftClient.getInstance().execute(() -> apply(forKey, decoded));
            } catch (Throwable t) {
                if (img != null) img.close();
                synchronized (LOCK) {
                    if (!forKey.equals(loadedKey)) return;
                    failed = true;
                    if (!warnedPath) {
                        warnedPath = true;
                        LOGGER.info("[e33chat] panel background load failed: {} -> {}", forKey, t.toString());
                    }
                }
            }
        });
    }

    /** Render thread: upload + register; skipped if the path changed meanwhile. */
    private static void apply(String forKey, NativeImage decoded) {
        synchronized (LOCK) {
            if (!forKey.equals(loadedKey)) {
                decoded.close();
                return;
            }
            try {
                NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "E33Chat", decoded);
                MinecraftClient.getInstance().getTextureManager().registerTexture(ID, tex);
                texW = decoded.getWidth();
                texH = decoded.getHeight();
                registered = true;
                failed = false;
            } catch (Throwable t) {
                decoded.close();
                failed = true;
                LOGGER.info("[e33chat] panel background upload failed: {}", t.toString());
            }
        }
    }

    private static void unloadLocked() {
        if (registered) {
            try {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(ID);
            } catch (Throwable ignored) {}
        }
        registered = false;
        texW = 0;
        texH = 0;
    }

    /** Relative paths resolve against the game directory, absolute pass through. */
    private static File resolve(String path) {
        try {
            Path p = Path.of(path);
            if (!p.isAbsolute()) {
                p = FabricLoader.getInstance().getGameDir().resolve(path);
            }
            return p.toFile();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Free frames store normalized dimensions. Legacy cover frames use zoom and zero dimensions. */
    public record Crop(float centerX, float centerY, float zoom, float width, float height) {
        public Crop(float x, float y, float zoom) { this(x, y, zoom, 0, 0); }
        /** Centered, widest view: exactly the old cover-crop behaviour. */
        public static final Crop DEFAULT = new Crop(0.5f, 0.5f, 1f);
    }

    /**
     * Parses the {@code panel_bg_crop} value ("centerX,centerY,width,height" or legacy "centerX,centerY,zoom"). Blank or
     * malformed input falls back to {@link Crop#DEFAULT}, so a hand-edited config
     * can never wedge the panel.
     */
    public static Crop parseCrop(String raw) {
        if (raw == null || raw.isBlank()) return Crop.DEFAULT;
        String[] parts = raw.trim().split(",", -1);
        if (parts.length != 3 && parts.length != 4) return Crop.DEFAULT;
        try {
            float cx = Float.parseFloat(parts[0].trim());
            float cy = Float.parseFloat(parts[1].trim());
            float zoom = Float.parseFloat(parts[2].trim());
            if (!Float.isFinite(cx) || !Float.isFinite(cy) || !Float.isFinite(zoom)) return Crop.DEFAULT;
            if (parts.length == 4) {
                float h = Float.parseFloat(parts[3].trim());
                if (!Float.isFinite(h) || h <= 0 || zoom <= 0 || zoom > 1 || h > 1) return Crop.DEFAULT;
                return new Crop(clamp01(cx), clamp01(cy), 1, zoom, h);
            }
            return new Crop(clamp01(cx), clamp01(cy), Math.max(1f, zoom));
        } catch (NumberFormatException e) {
            return Crop.DEFAULT;
        }
    }

    /** Serializes a crop for the config; the inverse of {@link #parseCrop}. */
    public static String formatCrop(Crop crop) {
        if (crop.width() > 0) return crop.centerX()+","+crop.centerY()+","+crop.width()+","+crop.height();
        return String.format(java.util.Locale.ROOT, "%.4f,%.4f,%.4f",
            crop.centerX(), crop.centerY(), crop.zoom());
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    /**
     * Source rectangle (u, v, width, height) of the picture to draw into a
     * {@code targetW x targetH} area, for the given crop. Pure function so the
     * framing maths can be tested without a GL context.
     *
     * <p>Zoom 1 is the widest rectangle with the target's aspect ratio that still
     * covers the area (the classic cover crop); larger zoom tightens it. The
     * result is always inside the picture.
     */
    public static int[] sourceRect(int texW, int texH, int targetW, int targetH, Crop crop) {
        if (texW <= 0 || texH <= 0 || targetW <= 0 || targetH <= 0) return new int[]{0, 0, 1, 1};
        float targetAspect = (float) targetW / targetH;
        float srcW = texW, srcH = texH;
        // Widest cover rectangle for this aspect ratio.
        if ((float) texW / texH > targetAspect) {
            srcW = texH * targetAspect;
        } else {
            srcH = texW / targetAspect;
        }
        // Tighten by zoom, never past the picture's own bounds.
        float zoom = Math.max(1f, crop.zoom());
        srcW /= zoom;
        srcH /= zoom;
        float minZoom = Math.max(srcW / texW, srcH / texH);
        if (minZoom > 1f) {
            srcW /= minZoom;
            srcH /= minZoom;
        }
        if (crop.width() > 0 && crop.height() > 0) {
            srcW = texW * clamp01(crop.width());
            srcH = texH * clamp01(crop.height());
        }
        int w = Math.max(1, Math.round(srcW));
        int h = Math.max(1, Math.round(srcH));
        // Center on the chosen point, then keep the rect inside the picture.
        int u = Math.round(crop.centerX() * texW - w / 2f);
        int v = Math.round(crop.centerY() * texH - h / 2f);
        u = Math.max(0, Math.min(u, texW - w));
        v = Math.max(0, Math.min(v, texH - h));
        return new int[]{u, v, w, h};
    }

    /** Decoded picture size, or 0 when nothing is loaded (used by the crop editor). */
    public static int imageWidth() { return texW; }
    public static int imageHeight() { return texH; }

    /** Texture of the loaded picture, or null when nothing is loaded. */
    public static Identifier textureId() { return available() ? ID : null; }

    /**
     * Draw the custom image over the given rect using the configured framing.
     * Never upsets blend state (the shared colored-texture path restores it).
     */
    public static void draw(net.minecraft.client.gui.DrawContext g,
                            int x, int y, int w, int h, float alpha) {
        if (!available() || w <= 0 || h <= 0 || alpha <= 0.003f) return;
        int[] src = sourceRect(texW, texH, w, h, parseCrop(ChatBubbleClientSetup.config().panelBgCrop()));
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawRegion(
            g, ID, x, y, w, h, src[0], src[1], src[2], src[3], texW, texH, alpha, 0, ChatBubbleClientSetup.config().panelBgBrightness() / 100f);
    }
}
