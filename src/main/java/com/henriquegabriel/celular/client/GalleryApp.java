package com.henriquegabriel.celular.client;

import java.util.List;


import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/** Galeria: as fotos tiradas pelo jogador. Dá para ver, postar no Fragram com legenda ou apagar. */
public class GalleryApp implements PhoneApp {
    private enum View { GRID, DETAIL }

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
        if (view == View.DETAIL) {
            view = View.GRID;
            return true;
        }
        return false;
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
        SocialUi.photo(g, font, selected, x, y, w, ph, true);
        int by = y + ph + 6;
        boolean hover = SocialUi.inside(mouseX, mouseY, x, by, w, 16);
        SocialUi.button(g, font, x, by, w, 16, confirmDelete ? "Confirmar exclusão?" : "Apagar", 0xFFF87171,
                0xFFDC2626, hover);
        hits.add(x, by, w, 16, () -> {
            if (confirmDelete) {
                ClientSocial.send("photo_delete", "id", selected);
                view = View.GRID;
                confirmDelete = false;
            } else {
                confirmDelete = true;
            }
        });
        Ui.text(g, font, "Para postar, use o + no Fragram.", x + 2, by + 22, 0.7f, SocialUi.MUTED);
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
