package com.henriquegabriel.celular.client;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.henriquegabriel.celular.CelularMod;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Estado da chamada (voz ou vídeo) do lado do cliente. Na vídeo chamada, a câmera do jogo vai para a
 * terceira pessoa e um quadro pequeno da tela é mandado ~6 vezes por segundo para a outra pessoa.
 */
public final class CallClient {
    public static final int FRAME_W = 192;
    public static final int FRAME_H = 108;
    private static final long FRAME_GAP_NS = 160_000_000L;

    /** "none", "out" (chamando), "in" (tocando) ou "active". */
    public static String state = "none";
    public static String uuid = "";
    public static String name = "";
    public static boolean video;
    public static boolean voice;
    public static long since;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "celular-videochamada");
        t.setDaemon(true);
        return t;
    });
    private static final ResourceLocation TEXTURE_ID =
            ResourceLocation.fromNamespaceAndPath(CelularMod.MODID, "videochamada");

    private static DynamicTexture texture;
    private static boolean hasFrame;
    private static CameraType savedCamera = CameraType.FIRST_PERSON;
    private static boolean cameraForced;
    private static long nextFrameAt;
    private static int ringTicks;

    private CallClient() {
    }

    public static boolean inCall() {
        return !"none".equals(state);
    }

    /** O quadro mais recente da outra pessoa, ou null se ainda não chegou nenhum. */
    public static ResourceLocation frame() {
        return hasFrame && texture != null ? TEXTURE_ID : null;
    }

    public static void onState(CompoundTag tag) {
        String next = tag.getString("state");
        Minecraft mc = Minecraft.getInstance();
        switch (next) {
            case "out", "in", "active" -> {
                boolean wasActive = "active".equals(state);
                state = next;
                uuid = tag.getString("uuid");
                name = tag.getString("name");
                video = tag.getBoolean("video");
                voice = tag.getBoolean("voice");
                if (!wasActive) {
                    since = System.currentTimeMillis();
                }
                if ("active".equals(next) && video) {
                    startVideo(mc);
                }
                String msg = tag.getString("msg");
                if (!msg.isEmpty()) {
                    ClientSocial.actionBar(msg);
                }
                if ("in".equals(next)) {
                    if (mc.screen == null) {
                        ClientHooks.openPhone();
                    } else if (mc.screen instanceof PhoneScreen ps) {
                        ps.showCall();
                    }
                    ClientSocial.actionBar("📞 " + name + " está te ligando...");
                } else if (mc.screen instanceof PhoneScreen ps) {
                    ps.showCall();
                }
            }
            default -> {
                String msg = tag.getString("msg");
                reset();
                if (!msg.isEmpty()) {
                    ClientSocial.actionBar(msg);
                }
            }
        }
    }

    private static void reset() {
        state = "none";
        uuid = "";
        name = "";
        video = false;
        voice = false;
        stopVideo();
    }

    private static void startVideo(Minecraft mc) {
        if (!cameraForced) {
            savedCamera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            cameraForced = true;
        }
        nextFrameAt = 0;
    }

    private static void stopVideo() {
        Minecraft mc = Minecraft.getInstance();
        if (cameraForced) {
            mc.options.setCameraType(savedCamera);
            cameraForced = false;
        }
        hasFrame = false;
        if (texture != null) {
            mc.getTextureManager().release(TEXTURE_ID);
            texture = null;
        }
    }

    /** Chega um quadro da outra pessoa (JPEG pequeno). */
    public static void onFrame(byte[] jpeg) {
        if (!"active".equals(state) || !video) {
            return;
        }
        WORKER.execute(() -> {
            try {
                NativeImage image = JpegIo.decode(jpeg);
                Minecraft.getInstance().execute(() -> show(image));
            } catch (IOException | RuntimeException e) {
                CelularMod.LOGGER.debug("Quadro de vídeo inválido", e);
            }
        });
    }

    private static void show(NativeImage image) {
        if (!"active".equals(state)) {
            image.close();
            return;
        }
        if (texture == null || texture.getPixels() == null || texture.getPixels().getWidth() != image.getWidth()
                || texture.getPixels().getHeight() != image.getHeight()) {
            if (texture != null) {
                Minecraft.getInstance().getTextureManager().release(TEXTURE_ID);
            }
            texture = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(TEXTURE_ID, texture);
        } else {
            texture.getPixels().copyFrom(image);
            image.close();
            texture.upload();
        }
        hasFrame = true;
    }

    // ---- Eventos ----------------------------------------------------------------------------------

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            if (inCall()) {
                reset();
            }
            return;
        }
        if (("in".equals(state) || "out".equals(state)) && ++ringTicks >= 30) {
            ringTicks = 0;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(),
                    "in".equals(state) ? 1.6f : 1.0f, 0.6f));
        }
        if ("active".equals(state) && video && cameraForced
                && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    /** Tira uma foto do mundo (sem o celular na frente) e manda para a outra pessoa. */
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !"active".equals(state) || !video) {
            return;
        }
        long now = System.nanoTime();
        if (now < nextFrameAt) {
            return;
        }
        nextFrameAt = now + FRAME_GAP_NS;
        Minecraft mc = Minecraft.getInstance();
        try {
            NativeImage capture = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            NativeImage small = new NativeImage(FRAME_W, FRAME_H, false);
            capture.resizeSubRectTo(0, 0, capture.getWidth(), capture.getHeight(), small);
            capture.close();
            WORKER.execute(() -> {
                try {
                    byte[] jpeg = JpegIo.encode(small, 0.45f);
                    mc.execute(() -> {
                        if ("active".equals(state) && video) {
                            CompoundTag args = new CompoundTag();
                            args.putByteArray("d", jpeg);
                            ClientSocial.send("vframe", args);
                        }
                    });
                } catch (IOException | RuntimeException e) {
                    CelularMod.LOGGER.debug("Falha ao codificar o quadro", e);
                } finally {
                    small.close();
                }
            });
        } catch (RuntimeException e) {
            CelularMod.LOGGER.debug("Falha ao capturar o quadro", e);
        }
    }
}
