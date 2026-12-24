package com.henriquegabriel.celular.client;

import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;

/** A tela do celular: moldura, barra de status, tela inicial com apps e o app aberto. */
public class PhoneScreen extends net.minecraft.client.gui.screens.Screen implements PhoneHost {
    private static final int BODY_TOP = 0xFF2E3340;
    private static final int BODY_BOTTOM = 0xFF151820;
    private static final int WALL_TOP = 0xFF2B1B52;
    private static final int WALL_BOTTOM = 0xFF090B14;

    /** Um ícone da tela inicial. {@code factory} nulo = ainda não existe ("em breve"). */
    private record Entry(String name, Glyphs glyph, int top, int bottom, Supplier<PhoneApp> factory) {
    }

    private final Entry[] entries = {
            new Entry("Fendas", Glyphs.RIFT, 0xFFC084FC, 0xFF7C3AED, () -> new RiftsApp(this::toast)),
            new Entry("Eras", Glyphs.ERAS, 0xFF6EE7B7, 0xFF059669, ErasApp::new),
            new Entry("Câmera", Glyphs.CAMERA, 0xFF7DD3FC, 0xFF2563EB, CameraApp::new),
            new Entry("Galeria", Glyphs.GALLERY, 0xFFFDBA74, 0xFFEA580C, GalleryApp::new),
            new Entry("Fragram", Glyphs.CHAT, 0xFFF9A8D4, 0xFFDB2777, SocialApp::new),
            new Entry("Chamadas", Glyphs.PHONE, 0xFF86EFAC, 0xFF16A34A, CallApp::new),
    };

    private PhoneApp app;
    private EditBox input;
    private String toast = "";
    private int toastTicks;

    // Geometria, recalculada em init().
    private int px, py, pw, ph;
    private int sx, sy, sw, sh;

    public PhoneScreen() {
        super(Component.literal("Celular"));
    }

    @Override
    protected void init() {
        ph = Math.max(150, Math.min(300, this.height - 10));
        pw = ph * 56 / 100;
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        sx = px + 4;
        sy = py + 4;
        sw = pw - 8;
        sh = ph - 8;
        if (input == null) {
            input = new EditBox(font, 0, 0, 100, 10, Component.empty());
            input.setBordered(false);
            input.setMaxLength(200);
            input.visible = false;
        }
        if (app == null && CallClient.inCall()) {
            openApp(new CallApp());
        }
    }

    /** Leva para a tela de chamada (quando alguém liga ou a chamada começa). */
    public void showCall() {
        if (!(app instanceof CallApp)) {
            goHome();
            openApp(new CallApp());
        }
    }

    @Override
    public EditBox input() {
        return input;
    }

    private void openApp(PhoneApp next) {
        app = next;
        input.setValue("");
        input.visible = false;
        input.setFocused(false);
        app.attach(this);
        app.open();
    }

    private void goHome() {
        if (app != null) {
            app.close();
            app = null;
        }
        input.visible = false;
        input.setFocused(false);
    }

    private void goBack() {
        if (app != null && !app.back()) {
            goHome();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void toast(String message) {
        this.toast = message;
        this.toastTicks = 50;
    }

    @Override
    public void tick() {
        if (toastTicks > 0) {
            toastTicks--;
        }
        PhotoCache.tick();
        if (app != null) {
            app.tick();
        }
    }

    // ---- Geometria da tela inicial --------------------------------------------------------------

    private int gap() {
        return Math.max(5, sw / 14);
    }

    private int iconSize() {
        return (sw - gap() * 4) / 3;
    }

    private int iconX(int index) {
        return sx + gap() + (index % 3) * (iconSize() + gap());
    }

    private int iconY(int index) {
        return sy + Math.max(56, sh / 4) + (index / 3) * (iconSize() + 18);
    }

    // ---- Desenho --------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        Ui.rrectGradient(g, px, py, pw, ph, 15, BODY_TOP, BODY_BOTTOM);
        Ui.rrectGradient(g, sx, sy, sw, sh, 11, WALL_TOP, WALL_BOTTOM);

        drawStatusBar(g);
        if (app == null) {
            drawHome(g, mouseX, mouseY);
        } else {
            drawApp(g, mouseX, mouseY);
        }

        // Barra de início.
        Ui.rrect(g, sx + sw / 2 - 16, sy + sh - 6, 32, 3, 1, 0x88FFFFFF);

        if (toastTicks > 0 && !toast.isEmpty()) {
            int alpha = Math.min(255, toastTicks * 20);
            float tw = Ui.width(font, toast, 0.85f);
            int bw = (int) tw + 14;
            int bx = sx + (sw - bw) / 2;
            int by = sy + sh - 26;
            Ui.rrect(g, bx, by, bw, 14, 7, Ui.withAlpha(0x0B0D14, Math.min(alpha, 0xE6)));
            Ui.text(g, font, toast, bx + 7, by + 4, 0.85f, Ui.withAlpha(0xFFFFFF, alpha));
        }
    }

    private String clock() {
        ClientLevel level = Minecraft.getInstance().level;
        long time = level == null ? 0 : level.getDayTime();
        long ticksOfDay = Math.floorMod(time, 24000L);
        int hour = (int) ((ticksOfDay / 1000 + 6) % 24);
        int minute = (int) ((ticksOfDay % 1000) * 60 / 1000);
        return String.format("%02d:%02d", hour, minute);
    }

    private long day() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 1 : level.getDayTime() / 24000L + 1;
    }

    private void drawStatusBar(GuiGraphics g) {
        Ui.text(g, font, clock(), sx + 9, sy + 5, 0.8f, 0xFFFFFFFF);
        // Câmera frontal.
        Ui.rrect(g, sx + sw / 2 - 3, sy + 4, 6, 6, 3, 0xFF05060A);
        Ui.rrect(g, sx + sw / 2 - 1, sy + 6, 2, 2, 1, 0xFF1F2A44);
        // Sinal.
        int bx = sx + sw - 34;
        for (int i = 0; i < 4; i++) {
            int bh = 2 + i * 2;
            g.fill(bx + i * 3, sy + 11 - bh, bx + i * 3 + 2, sy + 11, 0xFFFFFFFF);
        }
        // Bateria.
        int batX = sx + sw - 18;
        Ui.rrect(g, batX, sy + 5, 11, 6, 2, 0xFFFFFFFF);
        Ui.rrect(g, batX + 1, sy + 6, 9, 4, 1, 0xFF34D399);
        g.fill(batX + 11, sy + 7, batX + 12, sy + 9, 0xFFFFFFFF);
    }

    private void drawHome(GuiGraphics g, int mouseX, int mouseY) {
        float cx = sx + sw / 2f;
        Ui.centered(g, font, clock(), cx, sy + 22, 2.2f, 0xFFFFFFFF);
        Ui.centered(g, font, "Dia " + day(), cx, sy + 43, 0.85f, 0xFFB9B2D6);

        int size = iconSize();
        int pixel = Math.max(2, size / 14);
        for (int i = 0; i < entries.length; i++) {
            Entry e = entries[i];
            int x = iconX(i);
            int y = iconY(i);
            boolean enabled = e.factory() != null;
            boolean hover = mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size + 14;
            int top = enabled ? e.top() : Ui.withAlpha(e.top(), 0x55);
            int bottom = enabled ? e.bottom() : Ui.withAlpha(e.bottom(), 0x55);
            if (hover && enabled) {
                Ui.rrect(g, x - 2, y - 2, size + 4, size + 4, 9, 0x33FFFFFF);
            }
            Ui.rrectGradient(g, x, y, size, size, 8, top, bottom);
            int gx = x + (size - e.glyph().size(pixel)) / 2;
            int gy = y + (size - e.glyph().size(pixel)) / 2;
            e.glyph().draw(g, gx, gy, pixel, enabled ? 0xFFFFFFFF : 0x88FFFFFF);
            if (e.glyph() == Glyphs.CHAT && ClientSocial.unread > 0) {
                Ui.rrect(g, x + size - 8, y - 3, 11, 11, 5, 0xFFEF4444);
                Ui.centered(g, font, String.valueOf(Math.min(ClientSocial.unread, 9)), x + size - 2.5f, y - 0.5f, 0.75f,
                        0xFFFFFFFF);
            }
            Ui.centered(g, font, e.name(), x + size / 2f, y + size + 4, 0.75f, enabled ? 0xFFE6E9F2 : 0xFF7A8197);
        }
    }

    private int contentX() {
        return sx + 7;
    }

    private int contentY() {
        return sy + 36;
    }

    private int contentW() {
        return sw - 14;
    }

    private int contentH() {
        return sh - 36 - 12;
    }

    private void drawApp(GuiGraphics g, int mouseX, int mouseY) {
        // Cabeçalho: seta de voltar e título.
        boolean backHover = mouseX >= sx + 4 && mouseX < sx + 30 && mouseY >= sy + 14 && mouseY < sy + 30;
        if (backHover) {
            Ui.rrect(g, sx + 4, sy + 14, 26, 16, 6, 0x33FFFFFF);
        }
        Ui.text(g, font, "<", sx + 14, sy + 18, 1.0f, 0xFFFFFFFF);
        Ui.text(g, font, app.title(), sx + 28, sy + 18, 1.0f, 0xFFFFFFFF);
        g.fill(sx + 8, sy + 32, sx + sw - 8, sy + 33, 0x22FFFFFF);

        app.render(g, font, contentX(), contentY(), contentW(), contentH(), mouseX, mouseY);
    }

    // ---- Entrada --------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (app == null) {
                int size = iconSize();
                for (int i = 0; i < entries.length; i++) {
                    int x = iconX(i);
                    int y = iconY(i);
                    if (mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size + 14) {
                        Entry e = entries[i];
                        if (e.factory() == null) {
                            toast(e.name() + ": em breve");
                        } else {
                            openApp(e.factory().get());
                        }
                        return true;
                    }
                }
            } else {
                if (mouseX >= sx + 4 && mouseX < sx + 30 && mouseY >= sy + 14 && mouseY < sy + 30) {
                    goBack();
                    return true;
                }
                if (input.visible) {
                    boolean hit = input.mouseClicked(mouseX, mouseY, button);
                    if (hit) {
                        return true;
                    }
                }
                if (app != null && app.click(contentX(), contentY(), contentW(), contentH(), mouseX, mouseY)) {
                    return true;
                }
            }
            // Barra de início: volta para a tela inicial.
            if (app != null && mouseY >= sy + sh - 10 && mouseY < sy + sh && Math.abs(mouseX - (sx + sw / 2.0)) < 24) {
                goHome();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (app != null && app.scroll(scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (app != null && input.visible && input.isFocused() && input.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public void removed() {
        if (app != null) {
            app.close();
        }
        super.removed();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Esc volta da app para a tela inicial; na tela inicial fecha o celular.
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && app != null) {
            goBack();
            return true;
        }
        if (app != null && input.visible && input.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                app.submit();
                return true;
            }
            if (input.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
