package com.henriquegabriel.celular.client;

import java.io.File;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.henriquegabriel.celular.CelularMod;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Toca vídeos MP4 em loop: uma thread decodifica, a thread do jogo sobe os quadros para uma textura. */
public final class VideoPlayers {
    private static final int FPS = 10;
    private static final Map<String, Player> PLAYERS = new HashMap<>();

    private VideoPlayers() {
    }

    private static final class Player implements Runnable {
        final String id;
        final byte[] bytes;
        final AtomicReference<int[]> latest = new AtomicReference<>();
        volatile int width;
        volatile int height;
        volatile boolean stop;
        volatile long lastUse = System.currentTimeMillis();
        DynamicTexture texture;
        ResourceLocation location;
        boolean ready;

        Player(String id, byte[] bytes) {
            this.id = id;
            this.bytes = bytes;
        }

        @Override
        public void run() {
            File file = null;
            try {
                file = VideoIo.writeTemp(bytes);
                int[] size = new int[2];
                while (!stop) {
                    try (VideoIo.Reader reader = new VideoIo.Reader(file)) {
                        int[] frame;
                        long next = System.nanoTime();
                        while (!stop && (frame = reader.next(size)) != null) {
                            width = size[0];
                            height = size[1];
                            latest.set(frame);
                            next += 1_000_000_000L / FPS;
                            long wait = (next - System.nanoTime()) / 1_000_000L;
                            if (wait > 0) {
                                Thread.sleep(wait);
                            } else {
                                next = System.nanoTime();
                            }
                        }
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Throwable e) {
                CelularMod.LOGGER.warn("Não consegui tocar o vídeo {}", id, e);
            } finally {
                if (file != null) {
                    file.delete();
                }
            }
        }
    }

    /** A textura do quadro atual do vídeo, ou null se ainda não há quadro (use a miniatura). */
    public static ResourceLocation texture(String id) {
        byte[] bytes = PhotoCache.videoBytes(id);
        if (bytes == null) {
            return null;
        }
        Player player = PLAYERS.get(id);
        if (player == null) {
            player = new Player(id, bytes);
            PLAYERS.put(id, player);
            Thread thread = new Thread(player, "celular-video");
            thread.setDaemon(true);
            thread.start();
        }
        player.lastUse = System.currentTimeMillis();
        return player.ready ? player.location : null;
    }

    /** Chamado todo tick: sobe os quadros novos e para os vídeos que ninguém está vendo. */
    public static void tick() {
        if (PLAYERS.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Player>> it = PLAYERS.entrySet().iterator();
        while (it.hasNext()) {
            Player p = it.next().getValue();
            if (now - p.lastUse > 1500) {
                p.stop = true;
                if (p.location != null) {
                    Minecraft.getInstance().getTextureManager().release(p.location);
                }
                it.remove();
                continue;
            }
            int[] frame = p.latest.getAndSet(null);
            if (frame == null) {
                continue;
            }
            int w = p.width;
            int h = p.height;
            if (frame.length != w * h) {
                continue;
            }
            if (p.texture == null || p.texture.getPixels() == null
                    || p.texture.getPixels().getWidth() != w || p.texture.getPixels().getHeight() != h) {
                if (p.location != null) {
                    Minecraft.getInstance().getTextureManager().release(p.location);
                }
                p.texture = new DynamicTexture(w, h, false);
                p.texture.setFilter(true, false);
                p.location = ResourceLocation.fromNamespaceAndPath(CelularMod.MODID, "video/" + p.id);
                Minecraft.getInstance().getTextureManager().register(p.location, p.texture);
            }
            NativeImage pixels = p.texture.getPixels();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    pixels.setPixelRGBA(x, y, frame[y * w + x]);
                }
            }
            p.texture.upload();
            p.ready = true;
        }
    }

    public static void stopAll() {
        for (Player p : PLAYERS.values()) {
            p.stop = true;
            if (p.location != null) {
                Minecraft.getInstance().getTextureManager().release(p.location);
            }
        }
        PLAYERS.clear();
    }
}
