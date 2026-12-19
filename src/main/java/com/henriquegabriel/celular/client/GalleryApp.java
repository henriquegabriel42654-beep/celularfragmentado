package com.henriquegabriel.celular.client;

import java.util.List;


import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/** Galeria: as fotos tiradas pelo jogador. Dá para ver, postar no Fragram com legenda ou apagar. */
public class GalleryApp implements PhoneApp {
    private enum View { GRID, DETAIL, POST }

    private static final int GAP = 4;

    private final Hits hits = new Hits();
    private PhoneHost host;
    private View view = View.GRID;
    private String selected;
    private double scroll;
    private double maxScroll;
    private int ticks;
    private boolean confirmDelete;

    @Override
    public String title() {
        return "Galeria";
    }

    @Override
    public void attach(PhoneHost host) {
        this.host = host;
    }

    @Override
    public void open() {
        ClientSocial.send("photos");
    }

    @Override
    public void close() {
        host.input().visible = false;
    }

    @Override
    public boolean back() {
        confirmDelete = false;
        if (view == View.POST) {
            view = View.DETAIL;
            host.input().visible = false;
            return true;
        }
        if (view == View.DETAIL) {
            view = View.GRID;
            return true;
        }
        return false;
    }

    @Override
    public void submit() {
        if (view == View.POST) {
            publish();
        }
    }

    private void publish() {
        CompoundTag args = new CompoundTag();
        args.putString("photo", selected);
        args.putString("caption", host.input().getValue().trim());
        ClientSocial.send("post_create", args);
        host.input().setValue("");
        host.toast("Foto postada no Fragram");
        view = View.DETAIL;
        host.input().visible = false;
        ClientSocial.send("feed");
    }

    @Override
    public void tick() {
        if (++ticks % 40 == 0 && view == View.GRID) {
            ClientSocial.send("photos");
        }
    }

    @Override
    public void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        hits.clear();
        host.input().visible = false;
        List<ClientSocial.PhotoRef> photos = ClientSocial.photos;
        if (photos == null) {
            Ui.centered(g, font, "Carregando...", x + w / 2f, y + h / 2f, 0.85f, SocialUi.MUTED);
            return;
        }
        if (selected != null && view != View.GRID && photos.stream().noneMatch(p -> p.id().equals(selected))) {
            view = View.GRID;
        }
        switch (view) {
            case GRID -> renderGrid(g, font, x, y, w, h, mouseX, mouseY, photos);
            case DETAIL -> renderDetail(g, font, x, y, w, h, mouseX, mouseY);
            case POST -> renderPost(g, font, x, y, w, h, mouseX, mouseY);
        }
    }

    private void renderGrid(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY,
            List<ClientSocial.PhotoRef> photos) {
        Ui.text(g, font, photos.size() + "/" + ClientSocial.maxPhotos + " fotos", x + 2, y, 0.8f, SocialUi.MUTED);
        int top = y + 12;
        int viewH = h - 12;
        if (photos.isEmpty()) {
            Ui.centered(g, font, "Nenhuma foto ainda.", x + w / 2f, top + 24, 0.85f, SocialUi.TEXT);
            Ui.centered(g, font, "Abra o app Câmera para tirar.", x + w / 2f, top + 38, 0.75f, SocialUi.MUTED);
            return;
        }
        int cell = (w - GAP) / 2;
        int cellH = cell * 3 / 4;
        int rows = (photos.size() + 1) / 2;
        int total = rows * (cellH + GAP) - GAP;
        maxScroll = Math.max(0, total - viewH);
        scroll = Mth.clamp(scroll, 0, maxScroll);
        g.enableScissor(x, top, x + w, top + viewH);
        hits.clip(x, top, w, viewH);
        for (int i = 0; i < photos.size(); i++) {
            int cx = x + (i % 2) * (cell + GAP);
            int cy = top + (i / 2) * (cellH + GAP) - (int) scroll;
            if (cy + cellH < top || cy > top + viewH) {
                continue;
            }
            ClientSocial.PhotoRef ref = photos.get(i);
            SocialUi.photo(g, font, ref.id(), cx, cy, cell, cellH);
            if (SocialUi.inside(mouseX, mouseY, cx, cy, cell, cellH)) {
                g.fill(cx, cy, cx + cell, cy + cellH, 0x33FFFFFF);
            }
            hits.add(cx, cy, cell, cellH, () -> {
                selected = ref.id();
                view = View.DETAIL;
                confirmDelete = false;
            });
        }
        g.disableScissor();
        hits.unclip();
    }

    private void renderDetail(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        int ph = Math.min(w * 3 / 4, h - 30);
        SocialUi.photo(g, font, selected, x, y, w, ph);
        int by = y + ph + 6;
        int bw = (w - GAP) / 2;
        boolean h1 = SocialUi.inside(mouseX, mouseY, x, by, bw, 16);
        SocialUi.button(g, font, x, by, bw, 16, "Postar", SocialUi.ACCENT_TOP, SocialUi.ACCENT_BOTTOM, h1);
        hits.add(x, by, bw, 16, () -> {
            view = View.POST;
            host.input().setValue("");
            host.input().setFocused(true);
            confirmDelete = false;
        });
        boolean h2 = SocialUi.inside(mouseX, mouseY, x + bw + GAP, by, bw, 16);
        SocialUi.button(g, font, x + bw + GAP, by, bw, 16, confirmDelete ? "Confirmar?" : "Apagar", 0xFFF87171,
                0xFFDC2626, h2);
        hits.add(x + bw + GAP, by, bw, 16, () -> {
            if (confirmDelete) {
                ClientSocial.send("photo_delete", "id", selected);
                view = View.GRID;
                confirmDelete = false;
            } else {
                confirmDelete = true;
            }
        });
    }

    private void renderPost(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        int ph = Math.min(w * 3 / 4, h - 50);
        SocialUi.photo(g, font, selected, x, y, w, ph);
        int iy = y + ph + 6;
        SocialUi.input(host, g, font, x, iy, w, 16, "Legenda (opcional)", mouseX, mouseY, 0f);
        int by = iy + 20;
        boolean hover = SocialUi.inside(mouseX, mouseY, x, by, w, 16);
        SocialUi.button(g, font, x, by, w, 16, "Publicar no Fragram", SocialUi.ACCENT_TOP, SocialUi.ACCENT_BOTTOM,
                hover);
        hits.add(x, by, w, 16, this::publish);
    }

    @Override
    public boolean click(int x, int y, int w, int h, double mouseX, double mouseY) {
        return hits.click(mouseX, mouseY);
    }

    @Override
    public boolean scroll(double amount) {
        if (view != View.GRID) {
            return false;
        }
        scroll = Mth.clamp(scroll - amount * 16, 0, maxScroll);
        return true;
    }
}
