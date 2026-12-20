package com.henriquegabriel.celular.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import com.mojang.blaze3d.platform.NativeImage;

/** Reduz e comprime as fotos para o envio, e lê de volta as que chegam do servidor. */
public final class PhotoCodec {
    /** Tamanho alvo de uma foto enviada. O servidor tem o próprio limite (padrão 400 KB). */
    private static final int MAX_BYTES = 350_000;

    private PhotoCodec() {
    }

    /** Reduz a captura (larguras 640, 480, 360) e codifica em JPEG; se o JPEG não existir, em PNG. */
    public static byte[] encode(NativeImage source) throws IOException {
        for (int width : new int[] {640, 480, 360}) {
            NativeImage small = scale(source, width);
            try {
                try {
                    for (float quality : new float[] {0.8f, 0.6f, 0.4f}) {
                        byte[] jpeg = JpegIo.encode(small, quality);
                        if (jpeg.length <= MAX_BYTES) {
                            return jpeg;
                        }
                    }
                } catch (LinkageError | RuntimeException e) {
                    // Sem ImageIO: usa PNG.
                    byte[] png = small.asByteArray();
                    if (png.length <= MAX_BYTES) {
                        return png;
                    }
                }
            } finally {
                small.close();
            }
        }
        throw new IOException("A foto ficou grande demais para enviar.");
    }

    public static boolean isVideo(byte[] b) {
        return b.length > 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p';
    }

    public static NativeImage decode(byte[] bytes) throws IOException {
        if (isVideo(bytes)) {
            return VideoIo.firstFrame(bytes);
        }
        if (bytes.length > 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8) {
            return JpegIo.decode(bytes);
        }
        return NativeImage.read(new ByteArrayInputStream(bytes));
    }

    private static NativeImage scale(NativeImage source, int maxWidth) {
        int w = Math.min(maxWidth, source.getWidth());
        int h = Math.max(1, Math.round(source.getHeight() * (w / (float) source.getWidth())));
        NativeImage out = new NativeImage(w, h, false);
        source.resizeSubRectTo(0, 0, source.getWidth(), source.getHeight(), out);
        return out;
    }
}
