package com.henriquegabriel.celular.client;

import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;

/** Peças de interface usadas pela Galeria e pelo Fragram. */
final class SocialUi {
    static final int TEXT = 0xFFE6E9F2;
    static final int MUTED = 0xFF8A91A8;
    static final int CARD = 0xFF1B1F2E;
    static final int ACCENT_TOP = 0xFFF472B6;
    static final int ACCENT_BOTTOM = 0xFFDB2777;

    private SocialUi() {
    }

    static void avatar(GuiGraphics g, String uuid, int x, int y, int size) {
        PlayerSkin skin;
        try {
            UUID id = UUID.fromString(uuid);
            PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null
                    : Minecraft.getInstance().getConnection().getPlayerInfo(id);
            skin = info != null ? info.getSkin() : DefaultPlayerSkin.get(id);
        } catch (IllegalArgumentException e) {
            skin = DefaultPlayerSkin.get(new UUID(0L, 0L));
        }
        Ui.rrect(g, x - 1, y - 1, size + 2, size + 2, 3, 0xFF3A4056);
        PlayerFaceRenderer.draw(g, skin, x, y, size);
    }

    /** Desenha a foto preenchendo o retângulo (corta o excesso). Sem a foto ainda, mostra um espaço cinza. */
    static void photo(GuiGraphics g, Font font, String id, int x, int y, int w, int h) {
        photo(g, font, id, x, y, w, h, false);
    }

    /** Igual a photo, mas se for vídeo e {@code play} for true, toca o vídeo em loop. */
    static void photo(GuiGraphics g, Font font, String id, int x, int y, int w, int h, boolean play) {
        PhotoCache.Photo p = PhotoCache.get(id);
        if (p == null) {
            g.fill(x, y, x + w, y + h, 0xFF242938);
            String msg = PhotoCache.isMissing(id) ? "Foto indisponível" : "Carregando...";
            Ui.centered(g, font, msg, x + w / 2f, y + h / 2f - 3, 0.7f, MUTED);
            return;
        }
        net.minecraft.resources.ResourceLocation texture = p.texture();
        if (p.video() && play) {
            net.minecraft.resources.ResourceLocation live = VideoPlayers.texture(id);
            if (live != null) {
                texture = live;
            }
        }
        float scale = Math.max(w / (float) p.width(), h / (float) p.height());
        int srcW = Math.min(p.width(), Math.round(w / scale));
        int srcH = Math.min(p.height(), Math.round(h / scale));
        int u = (p.width() - srcW) / 2;
        int v = (p.height() - srcH) / 2;
        g.blit(texture, x, y, w, h, u, v, srcW, srcH, p.width(), p.height());
        if (p.video() && !play) {
            int cx = x + w / 2;
            int cy = y + h / 2;
            Ui.rrect(g, cx - 9, cy - 9, 18, 18, 9, 0x99000000);
            for (int k = 0; k < 8; k++) {
                int half = (8 - k) / 2 + 1;
                g.fill(cx - 3 + k, cy - half, cx - 2 + k, cy + half, 0xFFFFFFFF);
            }
        }
    }

    static void button(GuiGraphics g, Font font, int x, int y, int w, int h, String label, int top, int bottom,
            boolean hover) {
        Ui.rrectGradient(g, x, y, w, h, Math.min(5, h / 2), hover ? Ui.lerp(top, 0xFFFFFFFF, 0.2f) : top,
                hover ? Ui.lerp(bottom, 0xFFFFFFFF, 0.2f) : bottom);
        float tw = Ui.width(font, label, 0.8f);
        Ui.text(g, font, label, x + (w - tw) / 2f, y + (h - 7) / 2f + 0.5f, 0.8f, 0xFFFFFFFF);
    }

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Mostra a caixa de texto compartilhada numa pílula em (x, y, w, h). */
    static void input(PhoneHost host, GuiGraphics g, Font font, int x, int y, int w, int h, String hint,
            int mouseX, int mouseY, float partial) {
        Ui.rrect(g, x, y, w, h, h / 2, 0xFF262B3D);
        EditBox box = host.input();
        box.setX(x + 7);
        box.setY(y + (h - 8) / 2);
        box.setWidth(w - 14);
        box.visible = true;
        box.setHint(net.minecraft.network.chat.Component.literal(hint));
        box.render(g, mouseX, mouseY, partial);
    }

    static String timeAgo(long time) {
        long s = Math.max(0, (System.currentTimeMillis() - time) / 1000);
        if (s < 60) {
            return "agora";
        }
        if (s < 3600) {
            return s / 60 + " min";
        }
        if (s < 86400) {
            return s / 3600 + " h";
        }
        return s / 86400 + " d";
    }
}
