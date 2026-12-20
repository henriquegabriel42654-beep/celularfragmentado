package com.henriquegabriel.celular.client;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.henriquegabriel.celular.CelularMod;
import com.henriquegabriel.celular.net.SocialAction;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/** Fotos já baixadas, como texturas. Pede ao servidor só as que aparecem na tela, poucas por vez. */
public final class PhotoCache {
    public record Photo(ResourceLocation texture, int width, int height, boolean video) {
    }

    private static final int MAX_TEXTURES = 48;
    private static final int MAX_IN_FLIGHT = 3;
    private static final int TIMEOUT_TICKS = 600;
    private static final Map<String, byte[]> VIDEOS = new LinkedHashMap<>(8, 0.75f, true);

    private static final Map<String, Photo> PHOTOS = new LinkedHashMap<>(16, 0.75f, true);
    private static final Set<String> MISSING = new HashSet<>();
    private static final Deque<String> QUEUE = new ArrayDeque<>();
    private static final Map<String, Integer> IN_FLIGHT = new HashMap<>();
    private static final Map<String, byte[][]> PARTS = new HashMap<>();

    private PhotoCache() {
    }

    /** A foto pronta para desenhar, ou null enquanto não chegou (e então pede ao servidor). */
    public static Photo get(String id) {
        Photo photo = PHOTOS.get(id);
        if (photo != null) {
            return photo;
        }
        if (!MISSING.contains(id) && !IN_FLIGHT.containsKey(id) && !QUEUE.contains(id)) {
            QUEUE.addLast(id);
        }
        return null;
    }

    public static boolean isMissing(String id) {
        return MISSING.contains(id);
    }

    /** Chamado todo tick pela tela do celular: manda os pedidos e descarta os que demoraram demais. */
    /** Os bytes de um vídeo já baixado, para o {@link VideoPlayers} tocar. */
    public static byte[] videoBytes(String id) {
        return VIDEOS.get(id);
    }

    public static void tick() {
        VideoPlayers.tick();
        Iterator<Map.Entry<String, Integer>> it = IN_FLIGHT.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Integer> e = it.next();
            if (e.getValue() + 1 > TIMEOUT_TICKS) {
                PARTS.remove(e.getKey());
                it.remove();
            } else {
                e.setValue(e.getValue() + 1);
            }
        }
        while (IN_FLIGHT.size() < MAX_IN_FLIGHT && !QUEUE.isEmpty()) {
            String id = QUEUE.pollFirst();
            IN_FLIGHT.put(id, 0);
            CompoundTag args = new CompoundTag();
            args.putString("id", id);
            PacketDistributor.sendToServer(new SocialAction("photo_get", args));
        }
    }

    public static void onChunk(CompoundTag tag) {
        String id = tag.getString("id");
        int index = tag.getInt("i");
        int total = tag.getInt("n");
        if (total < 1 || total > 1000 || index < 0 || index >= total || PHOTOS.containsKey(id)) {
            return;
        }
        byte[][] parts = PARTS.computeIfAbsent(id, k -> new byte[total][]);
        if (parts.length != total) {
            PARTS.remove(id);
            return;
        }
        parts[index] = tag.getByteArray("d");
        for (byte[] part : parts) {
            if (part == null) {
                return;
            }
        }
        PARTS.remove(id);
        IN_FLIGHT.remove(id);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        put(id, out.toByteArray());
    }

    public static void onMissing(String id) {
        IN_FLIGHT.remove(id);
        PARTS.remove(id);
        MISSING.add(id);
    }

    /** Guarda uma foto que o cliente já tem (a que acabou de tirar) sem baixar de novo. */
    public static void put(String id, byte[] bytes) {
        try {
            NativeImage image = PhotoCodec.decode(bytes);
            ResourceLocation location = ResourceLocation.fromNamespaceAndPath(CelularMod.MODID, "photo/" + id);
            DynamicTexture texture = new DynamicTexture(image);
            texture.setFilter(true, false);
            Minecraft.getInstance().getTextureManager().register(location, texture);
            boolean video = PhotoCodec.isVideo(bytes);
            if (video) {
                VIDEOS.put(id, bytes);
                while (VIDEOS.size() > 6) {
                    VIDEOS.remove(VIDEOS.keySet().iterator().next());
                }
            }
            PHOTOS.put(id, new Photo(location, image.getWidth(), image.getHeight(), video));
            MISSING.remove(id);
            while (PHOTOS.size() > MAX_TEXTURES) {
                Iterator<Map.Entry<String, Photo>> it = PHOTOS.entrySet().iterator();
                Map.Entry<String, Photo> eldest = it.next();
                it.remove();
                Minecraft.getInstance().getTextureManager().release(eldest.getValue().texture());
            }
        } catch (IOException | RuntimeException | LinkageError e) {
            CelularMod.LOGGER.warn("Foto {} ilegível", id, e);
            MISSING.add(id);
        }
    }

    /** Esquece uma foto apagada. */
    public static void forget(String id) {
        VIDEOS.remove(id);
        Photo photo = PHOTOS.remove(id);
        if (photo != null) {
            Minecraft.getInstance().getTextureManager().release(photo.texture());
        }
    }
}
