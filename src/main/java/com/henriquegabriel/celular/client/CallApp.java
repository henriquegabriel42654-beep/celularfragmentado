package com.henriquegabriel.celular.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** App de chamadas: lista quem está online para ligar (voz ou vídeo) e a tela da chamada em andamento. */
public class CallApp implements PhoneApp {
    private final Hits hits = new Hits();
    private double scroll;
    private double maxScroll;
    private int ticks;

    @Override
    public String title() {
        return "Chamadas";
    }

    @Override
    public void open() {
        ClientSocial.send("dm_list");
    }

    @Override
    public void tick() {
        if (++ticks % 100 == 0 && !CallClient.inCall()) {
            ClientSocial.send("dm_list");
        }
    }

    @Override
    public void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        hits.clear();
        switch (CallClient.state) {
            case "out" -> renderRinging(g, font, x, y, w, h, mouseX, mouseY, false);
            case "in" -> renderRinging(g, font, x, y, w, h, mouseX, mouseY, true);
            case "active" -> renderActive(g, font, x, y, w, h, mouseX, mouseY);
            default -> renderList(g, font, x, y, w, h, mouseX, mouseY);
        }
    }

    private void renderList(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        Ui.text(g, font, "Quem está online", x + 2, y + 2, 0.85f, 0xFFFFFFFF);
        int top = y + 14;
        int viewH = h - 14;
        int rowH = 26;
        if (ClientSocial.online.isEmpty()) {
            Ui.centered(g, font, "Ninguém online agora.", x + w / 2f, top + viewH / 2f - 4, 0.8f, SocialUi.MUTED);
            return;
        }
        int total = ClientSocial.online.size() * (rowH + 2);
        maxScroll = Math.max(0, total - viewH);
        scroll = Mth.clamp(scroll, 0, maxScroll);
        g.enableScissor(x, top, x + w, top + viewH);
        hits.clip(x, top, w, viewH);
        int cy = top - (int) scroll;
        for (ClientSocial.Person p : ClientSocial.online) {
            Ui.rrect(g, x, cy, w, rowH, 6, SocialUi.CARD);
            SocialUi.avatar(g, p.uuid(), x + 4, cy + 7, 12);
            int bw = 22;
            int vx = x + w - bw - 3;
            int ax = vx - bw - 3;
            Ui.text(g, font, Ui.fit(font, p.name(), ax - (x + 21) - 2, 0.8f), x + 21, cy + 9, 0.8f, 0xFFFFFFFF);
            boolean hv1 = SocialUi.inside(mouseX, mouseY, ax, cy + 5, bw, 16);
            SocialUi.button(g, font, ax, cy + 5, bw, 16, "Voz", 0xFF4ADE80, 0xFF16A34A, hv1);
            hits.add(ax, cy + 5, bw, 16, () -> ClientSocial.send("call_start", callArgs(p.uuid(), false)));
            boolean hv2 = SocialUi.inside(mouseX, mouseY, vx, cy + 5, bw, 16);
            SocialUi.button(g, font, vx, cy + 5, bw, 16, "Vídeo", 0xFF60A5FA, 0xFF2563EB, hv2);
            hits.add(vx, cy + 5, bw, 16, () -> ClientSocial.send("call_start", callArgs(p.uuid(), true)));
            cy += rowH + 2;
        }
        g.disableScissor();
        hits.unclip();
    }

    private static net.minecraft.nbt.CompoundTag callArgs(String uuid, boolean video) {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putString("uuid", uuid);
        t.putBoolean("video", video);
        return t;
    }

    private void renderRinging(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY,
            boolean incoming) {
        int cx = x + w / 2;
        int cy = y + h / 3;
        int pulse = (int) ((System.currentTimeMillis() / 250) % 4);
        Ui.rrect(g, cx - 22 - pulse * 2, cy - 22 - pulse * 2, 44 + pulse * 4, 44 + pulse * 4, 22 + pulse * 2, 0x2234D399);
        SocialUi.avatar(g, CallClient.uuid, cx - 16, cy - 16, 32);
        Ui.centered(g, font, Ui.fit(font, CallClient.name, w - 8, 1.0f), cx, cy + 28, 1.0f, 0xFFFFFFFF);
        String kind = CallClient.video ? "vídeo chamada" : "chamada de voz";
        Ui.centered(g, font, incoming ? "Te ligando (" + kind + ")" : "Chamando (" + kind + ")...", cx, cy + 41, 0.75f,
                SocialUi.MUTED);
        int by = y + h - 40;
        if (incoming) {
            int bw = (w - 8) / 2;
            boolean h1 = SocialUi.inside(mouseX, mouseY, x, by, bw, 18);
            SocialUi.button(g, font, x, by, bw, 18, "Atender", 0xFF4ADE80, 0xFF16A34A, h1);
            hits.add(x, by, bw, 18, () -> ClientSocial.send("call_accept"));
            boolean h2 = SocialUi.inside(mouseX, mouseY, x + w - bw, by, bw, 18);
            SocialUi.button(g, font, x + w - bw, by, bw, 18, "Recusar", 0xFFF87171, 0xFFDC2626, h2);
            hits.add(x + w - bw, by, bw, 18, () -> ClientSocial.send("call_end"));
        } else {
            boolean hv = SocialUi.inside(mouseX, mouseY, x + 10, by, w - 20, 18);
            SocialUi.button(g, font, x + 10, by, w - 20, 18, "Cancelar", 0xFFF87171, 0xFFDC2626, hv);
            hits.add(x + 10, by, w - 20, 18, () -> ClientSocial.send("call_end"));
        }
    }

    private void renderActive(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        long secs = Math.max(0, (System.currentTimeMillis() - CallClient.since) / 1000);
        String time = String.format("%d:%02d", secs / 60, secs % 60);
        int btnH = 18;
        int areaH = h - btnH - 6;
        if (CallClient.video) {
            ResourceLocation frame = CallClient.frame();
            Ui.rrect(g, x, y, w, areaH, 6, 0xFF0B0D14);
            if (frame != null) {
                // Mantém a proporção 16:9 e centraliza.
                int vw = w;
                int vh = vw * CallClient.FRAME_H / CallClient.FRAME_W;
                if (vh > areaH) {
                    vh = areaH;
                    vw = vh * CallClient.FRAME_W / CallClient.FRAME_H;
                }
                int vx = x + (w - vw) / 2;
                int vy = y + (areaH - vh) / 2;
                g.blit(frame, vx, vy, vw, vh, 0, 0, CallClient.FRAME_W, CallClient.FRAME_H, CallClient.FRAME_W,
                        CallClient.FRAME_H);
            } else {
                Ui.centered(g, font, "Aguardando a imagem de " + CallClient.name + "...", x + w / 2f,
                        y + areaH / 2f - 4, 0.75f, SocialUi.MUTED);
            }
            Ui.text(g, font, Ui.fit(font, CallClient.name, w - 40, 0.8f) + "  " + time, x + 4, y + 4, 0.8f,
                    0xFFFFFFFF);
        } else {
            int cx = x + w / 2;
            int cy = y + areaH / 3;
            SocialUi.avatar(g, CallClient.uuid, cx - 16, cy - 16, 32);
            Ui.centered(g, font, Ui.fit(font, CallClient.name, w - 8, 1.0f), cx, cy + 28, 1.0f, 0xFFFFFFFF);
            Ui.centered(g, font, "Em chamada · " + time, cx, cy + 41, 0.8f, 0xFF4ADE80);
            if (CallClient.voice) {
                Ui.centered(g, font, "Fale pelo microfone do Voice Chat.", cx, cy + 54, 0.7f, SocialUi.MUTED);
            } else {
                Ui.centered(g, font, "Voice Chat indisponível: sem áudio.", cx, cy + 54, 0.7f, 0xFFFBBF24);
            }
        }
        int by = y + h - btnH;
        boolean hv = SocialUi.inside(mouseX, mouseY, x + 10, by, w - 20, btnH);
        SocialUi.button(g, font, x + 10, by, w - 20, btnH, "Desligar", 0xFFF87171, 0xFFDC2626, hv);
        hits.add(x + 10, by, w - 20, btnH, () -> ClientSocial.send("call_end"));
    }

    @Override
    public boolean click(int x, int y, int w, int h, double mouseX, double mouseY) {
        return hits.click(mouseX, mouseY);
    }

    @Override
    public boolean scroll(double amount) {
        scroll = Mth.clamp(scroll - amount * 16, 0, Math.max(maxScroll, 0));
        return true;
    }
}
