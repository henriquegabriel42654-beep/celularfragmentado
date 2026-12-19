package com.henriquegabriel.celular.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;

/** Desenho do visual moderno: cantos arredondados, degradês, texto em escala. */
public final class Ui {
    private Ui() {
    }

    public static int lerp(int a, int b, float t) {
        int aa = a >>> 24, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int ra = Math.round(aa + (ba - aa) * t);
        int rr = Math.round(ar + (br - ar) * t);
        int rg = Math.round(ag + (bg - ag) * t);
        int rb = Math.round(ab + (bb - ab) * t);
        return (ra << 24) | (rr << 16) | (rg << 8) | rb;
    }

    /** Troca só a transparência de uma cor (alpha 0..255). */
    public static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    /** Quantos pixels a linha {@code row} perde em cada lado por causa do canto arredondado. */
    private static int inset(int row, int h, int r) {
        int d = Math.min(row, h - 1 - row);
        if (d >= r) {
            return 0;
        }
        double dy = r - d - 0.5;
        return (int) Math.round(r - Math.sqrt(r * r - dy * dy));
    }

    public static void rrect(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        rrectGradient(g, x, y, w, h, r, color, color);
    }

    /** Retângulo arredondado com degradê vertical. */
    public static void rrectGradient(GuiGraphics g, int x, int y, int w, int h, int r, int top, int bottom) {
        if (w <= 0 || h <= 0) {
            return;
        }
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (top == bottom) {
            if (r == 0) {
                g.fill(x, y, x + w, y + h, top);
                return;
            }
            // Cor lisa: um bloco no meio e só as linhas dos cantos separadas.
            g.fill(x, y + r, x + w, y + h - r, top);
            for (int i = 0; i < r; i++) {
                int in = inset(i, h, r);
                g.fill(x + in, y + i, x + w - in, y + i + 1, top);
                g.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, top);
            }
            return;
        }
        for (int i = 0; i < h; i++) {
            int in = inset(i, h, r);
            int color = h == 1 ? top : lerp(top, bottom, (float) i / (h - 1));
            g.fill(x + in, y + i, x + w - in, y + i + 1, color);
        }
    }

    public static void text(GuiGraphics g, Font font, String s, float x, float y, float scale, int color) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1f);
        g.drawString(font, s, 0, 0, color, false);
        pose.popPose();
    }

    public static void text(GuiGraphics g, Font font, FormattedCharSequence s, float x, float y, float scale,
            int color) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1f);
        g.drawString(font, s, 0, 0, color, false);
        pose.popPose();
    }

    public static void centered(GuiGraphics g, Font font, String s, float cx, float y, float scale, int color) {
        float w = font.width(s) * scale;
        text(g, font, s, cx - w / 2f, y, scale, color);
    }

    /** Corta o texto com reticências para caber em {@code maxWidth} pixels na escala dada. */
    public static String fit(Font font, String s, float maxWidth, float scale) {
        if (font.width(s) * scale <= maxWidth) {
            return s;
        }
        int budget = (int) (maxWidth / scale) - font.width("…");
        return font.plainSubstrByWidth(s, Math.max(0, budget)) + "…";
    }

    public static float width(Font font, String s, float scale) {
        return font.width(s) * scale;
    }
}
