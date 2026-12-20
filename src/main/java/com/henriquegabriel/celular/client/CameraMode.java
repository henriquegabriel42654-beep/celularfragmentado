package com.henriquegabriel.celular.client;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.henriquegabriel.celular.CelularMod;
import com.mojang.blaze3d.platform.NativeImage;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import com.henriquegabriel.celular.net.SocialAction;

/**
 * Modo câmera: a tela do celular fecha, o jogador enquadra e clica para fotografar. A foto é a imagem do jogo sem
 * a interface (escondemos a interface por dois quadros e capturamos), reduzida e enviada ao servidor.
 */
public final class CameraMode {
    private static boolean active;
    /** 0 = parado; 1 = interface escondida, esperando um quadro; 2 = captura no próximo quadro. */
    private static int phase;
    private static boolean previousHideGui;
    private static int flash;
    private static long lastShot;
    private static boolean selfie;
    private static CameraType savedCamera = CameraType.FIRST_PERSON;

    // Gravação de vídeo.
    private static final int VIDEO_FPS = 10;
    private static final int MAX_FRAMES = VIDEO_FPS * 10;
    private static final int MAX_VIDEO_BYTES = 5800 * 1024;
    private static boolean recording;
    private static boolean encoding;
    private static long nextFrameAt;
    private static int recW;
    private static int recH;
    private static final List<byte[]> FRAMES = new ArrayList<>();

    private CameraMode() {
    }

    public static boolean isActive() {
        return active;
    }

    public static void enter() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        active = true;
        phase = 0;
        selfie = false;
        savedCamera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    public static void exit() {
        if (recording) {
            stopRecording();
        }
        if (active) {
            Minecraft.getInstance().options.setCameraType(savedCamera);
        }
        active = false;
        if (phase != 0) {
            Minecraft.getInstance().options.hideGui = previousHideGui;
            phase = 0;
        }
    }

    // ---- Eventos ----------------------------------------------------------------------------------

    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (active && (event.isAttack() || event.isUseItem())) {
            event.setCanceled(true);
            event.setSwingHand(false);
            shoot();
        }
    }

    /** Esc dentro da câmera sai do modo câmera em vez de abrir a tela de pausa. */
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (active && event.getNewScreen() instanceof net.minecraft.client.gui.screens.PauseScreen) {
            event.setCanceled(true);
            exit();
        }
    }

    /** R troca entre a câmera de trás e a da frente (selfie). */
    public static void onKey(InputEvent.Key event) {
        if (active && phase == 0 && event.getAction() == GLFW.GLFW_PRESS && event.getKey() == GLFW.GLFW_KEY_V) {
            if (recording) {
                stopRecording();
            } else {
                startRecording();
            }
            return;
        }
        if (active && phase == 0 && !recording && event.getAction() == GLFW.GLFW_PRESS
                && event.getKey() == GLFW.GLFW_KEY_R) {
            selfie = !selfie;
            Minecraft.getInstance().options.setCameraType(selfie ? CameraType.THIRD_PERSON_FRONT
                    : CameraType.FIRST_PERSON);
        }
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (active && (mc.player == null || mc.screen != null)) {
            exit();
        }
        if (flash > 0) {
            flash--;
        }
    }

    private static void startRecording() {
        if (encoding) {
            ClientSocial.actionBar("Ainda processando o vídeo anterior...");
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        previousHideGui = mc.options.hideGui;
        mc.options.hideGui = true;
        FRAMES.clear();
        recW = 480;
        int h = Math.round(480f * mc.getWindow().getHeight() / Math.max(1, mc.getWindow().getWidth()));
        recH = Math.max(2, h & ~1);
        nextFrameAt = System.nanoTime();
        recording = true;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 2.0f));
    }

    private static void stopRecording() {
        if (!recording) {
            return;
        }
        recording = false;
        Minecraft mc = Minecraft.getInstance();
        mc.options.hideGui = previousHideGui;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.8f));
        if (FRAMES.size() < VIDEO_FPS) {
            FRAMES.clear();
            ClientSocial.actionBar("Vídeo curto demais, descartado.");
            return;
        }
        List<byte[]> frames = new ArrayList<>(FRAMES);
        FRAMES.clear();
        int w = recW;
        int h = recH;
        encoding = true;
        ClientSocial.actionBar("Processando o vídeo...");
        Thread thread = new Thread(() -> encodeAndSend(frames, w, h), "celular-encode");
        thread.setDaemon(true);
        thread.start();
    }

    private static void encodeAndSend(List<byte[]> frames, int w, int h) {
        try {
            byte[] mp4 = VideoIo.encode(frames, w, h, VIDEO_FPS);
            if (mp4.length > MAX_VIDEO_BYTES) {
                // Grande demais: refaz com metade dos quadros.
                List<byte[]> half = new ArrayList<>();
                for (int i = 0; i < frames.size(); i += 2) {
                    half.add(frames.get(i));
                }
                mp4 = VideoIo.encode(half, w, h, VIDEO_FPS / 2);
            }
            if (mp4.length > MAX_VIDEO_BYTES) {
                Minecraft.getInstance().execute(() -> ClientSocial.actionBar("Vídeo grande demais. Grave menos tempo."));
                return;
            }
            final byte[] result = mp4;
            Minecraft.getInstance().execute(() -> upload(result));
        } catch (Throwable e) {
            CelularMod.LOGGER.warn("Não consegui criar o vídeo", e);
            Minecraft.getInstance().execute(() -> ClientSocial.actionBar("Não consegui criar o vídeo."));
        } finally {
            encoding = false;
        }
    }

    private static void captureVideoFrame(Minecraft mc) {
        long now = System.nanoTime();
        if (now < nextFrameAt) {
            return;
        }
        nextFrameAt = Math.max(nextFrameAt + 1_000_000_000L / VIDEO_FPS, now - 200_000_000L);
        try {
            NativeImage capture = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            NativeImage small = new NativeImage(recW, recH, false);
            try {
                capture.resizeSubRectTo(0, 0, capture.getWidth(), capture.getHeight(), small);
                byte[] rgb = new byte[recW * recH * 3];
                int p = 0;
                for (int y = 0; y < recH; y++) {
                    for (int x = 0; x < recW; x++) {
                        int abgr = small.getPixelRGBA(x, y);
                        rgb[p++] = (byte) (abgr & 0xFF);
                        rgb[p++] = (byte) ((abgr >>> 8) & 0xFF);
                        rgb[p++] = (byte) ((abgr >>> 16) & 0xFF);
                    }
                }
                FRAMES.add(rgb);
            } finally {
                capture.close();
                small.close();
            }
        } catch (Exception | LinkageError e) {
            CelularMod.LOGGER.warn("Falha ao capturar quadro do vídeo", e);
            stopRecording();
            return;
        }
        if (FRAMES.size() >= MAX_FRAMES) {
            stopRecording();
        }
    }

    private static void shoot() {
        if (phase != 0 || recording || System.currentTimeMillis() - lastShot < 700) {
            return;
        }
        lastShot = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        previousHideGui = mc.options.hideGui;
        mc.options.hideGui = true;
        phase = 1;
    }

    /** Depois de dois quadros sem interface, captura o que está na tela. */
    public static void onRenderFramePost(RenderFrameEvent.Post event) {
        if (recording) {
            captureVideoFrame(Minecraft.getInstance());
            return;
        }
        if (phase == 0) {
            return;
        }
        if (phase == 1) {
            phase = 2;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            NativeImage capture = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            try {
                byte[] bytes = PhotoCodec.encode(capture);
                upload(bytes);
                flash = 8;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.6f));
            } finally {
                capture.close();
            }
        } catch (Exception | LinkageError e) {
            CelularMod.LOGGER.warn("Não consegui tirar a foto", e);
            ClientSocial.actionBar("Não consegui tirar a foto.");
        } finally {
            mc.options.hideGui = previousHideGui;
            phase = 0;
        }
    }

    // ---- Envio ------------------------------------------------------------------------------------

    private static void upload(byte[] bytes) {
        String id = UUID.randomUUID().toString();
        PhotoCache.put(id, bytes);
        int chunk = com.henriquegabriel.celular.server.SocialServer.CHUNK_SIZE;
        int n = (bytes.length + chunk - 1) / chunk;
        for (int i = 0; i < n; i++) {
            int from = i * chunk;
            int to = Math.min(bytes.length, from + chunk);
            byte[] part = new byte[to - from];
            System.arraycopy(bytes, from, part, 0, part.length);
            CompoundTag tag = new CompoundTag();
            tag.putString("id", id);
            tag.putInt("i", i);
            tag.putInt("n", n);
            tag.putByteArray("d", part);
            PacketDistributor.sendToServer(new SocialAction("photo_chunk", tag));
        }
        ClientSocial.actionBar("Enviando (" + bytes.length / 1024 + " KB)...");
    }

    public static void onUploadResult(String id, boolean ok, String message) {
        ClientSocial.actionBar(message);
        if (!ok) {
            PhotoCache.forget(id);
        }
    }

    // ---- Visor ------------------------------------------------------------------------------------

    public static void renderOverlay(GuiGraphics g, DeltaTracker delta) {
        // Durante a captura o visor some, senão ele sai na foto.
        if (!active || phase != 0 || recording) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int w = g.guiWidth();
        int h = g.guiHeight();

        int line = 0x40FFFFFF;
        g.fill(w / 3, 0, w / 3 + 1, h, line);
        g.fill(w * 2 / 3, 0, w * 2 / 3 + 1, h, line);
        g.fill(0, h / 3, w, h / 3 + 1, line);
        g.fill(0, h * 2 / 3, w, h * 2 / 3 + 1, line);

        // Cantos do visor.
        int m = 14;
        int len = 16;
        int c = 0xDDFFFFFF;
        corner(g, m, m, len, 1, 1, c);
        corner(g, w - m, m, len, -1, 1, c);
        corner(g, m, h - m, len, 1, -1, c);
        corner(g, w - m, h - m, len, -1, -1, c);
        g.fill(w / 2 - 5, h / 2, w / 2 + 6, h / 2 + 1, c);
        g.fill(w / 2, h / 2 - 5, w / 2 + 1, h / 2 + 6, c);

        Ui.rrect(g, m + 4, m + 4, selfie ? 60 : 44, 12, 6, 0x99000000);
        g.fill(m + 10, m + 8, m + 14, m + 12, 0xFFEF4444);
        Ui.text(g, font, selfie ? "FRONTAL" : "FOTO", m + 18, m + 7, 0.8f, 0xFFFFFFFF);

        String hint = "Clique: foto  ·  V: gravar vídeo  ·  R: trocar câmera  ·  Esc: sair";
        float tw = Ui.width(font, hint, 0.9f);
        Ui.rrect(g, (int) (w / 2f - tw / 2f) - 8, h - 34, (int) tw + 16, 14, 7, 0x99000000);
        Ui.text(g, font, hint, w / 2f - tw / 2f, h - 30, 0.9f, 0xFFFFFFFF);

        if (flash > 0) {
            g.fill(0, 0, w, h, Ui.withAlpha(0xFFFFFF, Math.min(255, flash * 32)));
        }
    }

    private static void corner(GuiGraphics g, int x, int y, int len, int dx, int dy, int color) {
        g.fill(Math.min(x, x + dx * len), y, Math.max(x, x + dx * len) + 1, y + 1, color);
        g.fill(x, Math.min(y, y + dy * len), x + 1, Math.max(y, y + dy * len) + 1, color);
    }
}
