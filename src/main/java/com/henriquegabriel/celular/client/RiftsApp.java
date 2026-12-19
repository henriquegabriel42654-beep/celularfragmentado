package com.henriquegabriel.celular.client;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import com.henriquegabriel.celular.net.RequestRiftsPayload;
import com.henriquegabriel.celular.net.RiftClientData;
import com.henriquegabriel.celular.net.RiftListPayload;
import com.henriquegabriel.celular.net.RiftListPayload.RiftInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/** App Fendas: lista as fendas carregadas na dimensão, com distância, direção e coordenadas. */
public class RiftsApp implements PhoneApp {
    private static final int CARD_H = 42;
    private static final int GAP = 4;
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    private final Consumer<String> toast;
    private double scroll;
    private int ticks;

    public RiftsApp(Consumer<String> toast) {
        this.toast = toast;
    }

    @Override
    public String title() {
        return "Fendas";
    }

    @Override
    public void open() {
        scroll = 0;
        ticks = 0;
        RiftClientData.clear();
        request();
    }

    @Override
    public void tick() {
        if (++ticks % 100 == 0) {
            request();
        }
    }

    private static void request() {
        PacketDistributor.sendToServer(RequestRiftsPayload.INSTANCE);
    }

    @Override
    public void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        RiftListPayload data = RiftClientData.get();
        LocalPlayer player = Minecraft.getInstance().player;
        if (data == null || player == null) {
            message(g, font, x, y, w, h, "Buscando fendas...");
            return;
        }
        if (!data.available()) {
            message(g, font, x, y, w, h, "O mod Fendas do Colapso não está instalado neste mundo.");
            return;
        }
        List<RiftInfo> rifts = data.rifts();
        if (rifts.isEmpty()) {
            message(g, font, x, y, w, h,
                    "Nenhuma fenda carregada por perto. Elas só aparecem aqui nas áreas que o mundo está carregando.");
            return;
        }

        int total = rifts.size() * (CARD_H + GAP) - GAP;
        double maxScroll = Math.max(0, total - h);
        scroll = Mth.clamp(scroll, 0, maxScroll);

        g.enableScissor(x, y, x + w, y + h);
        for (int i = 0; i < rifts.size(); i++) {
            int cy = y + i * (CARD_H + GAP) - (int) scroll;
            if (cy + CARD_H < y || cy > y + h) {
                continue;
            }
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= Math.max(cy, y)
                    && mouseY < Math.min(cy + CARD_H, y + h);
            drawCard(g, font, rifts.get(i), player, x, cy, w, hover);
        }
        g.disableScissor();

        if (maxScroll > 0) {
            int trackH = h;
            int thumbH = Math.max(12, (int) (trackH * (h / (double) total)));
            int thumbY = y + (int) ((trackH - thumbH) * (scroll / maxScroll));
            Ui.rrect(g, x + w - 2, thumbY, 2, thumbH, 1, 0x66FFFFFF);
        }
    }

    private static void drawCard(GuiGraphics g, Font font, RiftInfo rift, LocalPlayer player, int x, int y, int w,
            boolean hover) {
        Ui.rrect(g, x, y, w, CARD_H, 7, hover ? 0xFF283049 : 0xFF1B2133);
        int accent = 0xFF000000 | rift.color();
        Ui.rrect(g, x + 4, y + 7, 3, CARD_H - 14, 1, accent);

        double dx = rift.x() + 0.5 - player.getX();
        double dz = rift.z() + 0.5 - player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        // Em Minecraft, yaw 0 olha para +Z e cresce no sentido horário visto de cima.
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double relative = Mth.wrapDegrees(targetYaw - player.getYRot());
        int sector = Math.floorMod((int) Math.round(relative / 45.0), 8);

        float room = w - 18;
        Ui.text(g, font, Ui.fit(font, rift.name(), room, 1.0f), x + 12, y + 5, 1.0f, accent);
        Ui.text(g, font, Ui.fit(font, rift.territory() ? "Território · tem chefe" : "Aleatória · só monstros", room, 0.8f),
                x + 12, y + 16, 0.8f, 0xFFB4BAC8);
        String distText = dist >= 1000 ? String.format(Locale.ROOT, "%.1f km", dist / 1000.0)
                : (int) dist + " m";
        Ui.text(g, font, ARROWS[sector] + "  " + distText, x + 12, y + 26, 0.8f, 0xFFE6E9F2);
        Ui.text(g, font, Ui.fit(font, rift.x() + "  " + rift.y() + "  " + rift.z(), room, 0.8f), x + 12, y + 34,
                0.8f, 0xFF8A93A8);
    }

    private static void message(GuiGraphics g, Font font, int x, int y, int w, int h, String text) {
        float scale = 0.85f;
        List<FormattedCharSequence> lines = font.split(Component.literal(text), (int) (w / scale) - 4);
        int lineH = 10;
        int top = y + Math.max(8, (h - lines.size() * lineH) / 3);
        for (FormattedCharSequence line : lines) {
            float lw = font.width(line) * scale;
            Ui.text(g, font, line, x + (w - lw) / 2f, top, scale, 0xFF9AA3B8);
            top += lineH;
        }
    }

    @Override
    public boolean click(int x, int y, int w, int h, double mouseX, double mouseY) {
        RiftListPayload data = RiftClientData.get();
        if (data == null || !data.available() || mouseX < x || mouseX >= x + w || mouseY < y || mouseY >= y + h) {
            return false;
        }
        double rel = mouseY - y + scroll;
        int index = (int) (rel / (CARD_H + GAP));
        double inside = rel - index * (CARD_H + GAP);
        if (index < 0 || index >= data.rifts().size() || inside > CARD_H) {
            return false;
        }
        RiftInfo rift = data.rifts().get(index);
        Minecraft.getInstance().keyboardHandler.setClipboard(rift.x() + " " + rift.y() + " " + rift.z());
        toast.accept("Coordenadas copiadas");
        return true;
    }

    @Override
    public boolean scroll(double amount) {
        scroll -= amount * 18;
        return true;
    }
}
