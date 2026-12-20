package com.henriquegabriel.celular.client;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import org.jcodec.api.FrameGrab;
import org.jcodec.api.awt.AWTSequenceEncoder;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.common.io.SeekableByteChannel;
import org.jcodec.common.model.Picture;
import org.jcodec.scale.AWTUtil;

import com.mojang.blaze3d.platform.NativeImage;

/** Tudo que usa o JCodec (codificar e decodificar MP4/H.264) fica aqui. */
final class VideoIo {
    private VideoIo() {
    }

    /** Quadros em RGB (3 bytes por pixel) viram um MP4. */
    static byte[] encode(List<byte[]> frames, int w, int h, int fps) throws IOException {
        File tmp = File.createTempFile("celular", ".mp4");
        try {
            AWTSequenceEncoder encoder = AWTSequenceEncoder.createSequenceEncoder(tmp, fps);
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            int[] row = new int[w * h];
            for (byte[] rgb : frames) {
                for (int i = 0, p = 0; i < row.length; i++, p += 3) {
                    row[i] = ((rgb[p] & 0xFF) << 16) | ((rgb[p + 1] & 0xFF) << 8) | (rgb[p + 2] & 0xFF);
                }
                image.setRGB(0, 0, w, h, row, 0, w);
                encoder.encodeImage(image);
            }
            encoder.finish();
            return Files.readAllBytes(tmp.toPath());
        } finally {
            tmp.delete();
        }
    }

    /** Primeiro quadro do vídeo, para a miniatura. */
    static NativeImage firstFrame(byte[] mp4) throws IOException {
        File tmp = writeTemp(mp4);
        try {
            SeekableByteChannel ch = NIOUtils.readableChannel(tmp);
            try {
                FrameGrab grab = FrameGrab.createFrameGrab(ch);
                Picture picture = grab.getNativeFrame();
                if (picture == null) {
                    throw new IOException("Vídeo vazio");
                }
                return toNative(AWTUtil.toBufferedImage(picture));
            } catch (org.jcodec.api.JCodecException e) {
                throw new IOException(e);
            } finally {
                NIOUtils.closeQuietly(ch);
            }
        } finally {
            tmp.delete();
        }
    }

    static File writeTemp(byte[] mp4) throws IOException {
        File tmp = File.createTempFile("celular-play", ".mp4");
        tmp.deleteOnExit();
        Files.write(tmp.toPath(), mp4);
        return tmp;
    }

    /** Lê quadros de um MP4 em sequência. */
    static final class Reader implements AutoCloseable {
        private final SeekableByteChannel channel;
        private final FrameGrab grab;

        Reader(File file) throws IOException {
            this.channel = NIOUtils.readableChannel(file);
            try {
                this.grab = FrameGrab.createFrameGrab(channel);
            } catch (org.jcodec.api.JCodecException e) {
                NIOUtils.closeQuietly(channel);
                throw new IOException(e);
            }
        }

        /** Próximo quadro como ABGR (formato do NativeImage), ou null no fim. */
        int[] next(int[] size) throws IOException {
            Picture picture = grab.getNativeFrame();
            if (picture == null) {
                return null;
            }
            BufferedImage image = AWTUtil.toBufferedImage(picture);
            int w = image.getWidth();
            int h = image.getHeight();
            size[0] = w;
            size[1] = h;
            int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
            for (int i = 0; i < argb.length; i++) {
                int c = argb[i];
                argb[i] = 0xFF000000 | ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF);
            }
            return argb;
        }

        @Override
        public void close() {
            NIOUtils.closeQuietly(channel);
        }
    }

    private static NativeImage toNative(BufferedImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        NativeImage out = new NativeImage(w, h, false);
        int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = argb[y * w + x];
                out.setPixelRGBA(x, y, 0xFF000000 | ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF));
            }
        }
        return out;
    }
}
