package com.henriquegabriel.celular.client;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** Fragram: a rede social do modpack. Feed de fotos, chat geral, mensagens diretas e perfis. */
public class SocialApp implements PhoneApp {
    private enum View { FEED, POST, PROFILE, CHAT, DMS, DM, PICK, COMPOSE, STORY }

    private static final String[] TABS = {"Feed", "Chat", "Msgs", "Eu"};
    private static final float S = 0.8f;
    private static final int TAB_H = 16;
    private static final int INPUT_H = 16;

    private final Hits hits = new Hits();
    private PhoneHost host;
    private View view = View.FEED;
    private View postFrom = View.FEED;
    private String postId = "";
    private String profileId = "";
    private double scroll;
    private double maxScroll;
    private int ticks;
    private int seenChat = -1;
    private int seenDm = -1;
    private boolean confirmDelete;
    private String composePhoto = "";
    private boolean pickForStory;
    private int storyIdx;
    private int storyTicks;
    private int storySeenIdx = -1;
    private int storyWait;
    private double bubbleScroll;
    private int lastMouseY;
    private int bubbleTop;

    @Override
    public String title() {
        return "Fragram";
    }

    @Override
    public void attach(PhoneHost host) {
        this.host = host;
    }

    @Override
    public void open() {
        setView(View.FEED);
    }

    @Override
    public void close() {
        host.input().visible = false;
        ClientSocial.dmWith = null;
    }

    // ---- Navegação --------------------------------------------------------------------------------

    private void setView(View v) {
        view = v;
        scroll = 0;
        confirmDelete = false;
        host.input().setValue("");
        host.input().visible = false;
        if (v != View.DM) {
            ClientSocial.dmWith = null;
        }
        switch (v) {
            case FEED -> ClientSocial.send("feed");
            case CHAT -> {
                ClientSocial.send("chat_history");
                scroll = Double.MAX_VALUE;
            }
            case DMS -> ClientSocial.send("dm_list");
            default -> {
            }
        }
        if (v == View.CHAT) {
            host.input().setFocused(true);
        }
    }

    private void openPost(String id) {
        postFrom = view;
        postId = id;
        ClientSocial.currentPost = null;
        ClientSocial.currentComments = List.of();
        ClientSocial.send("post_get", "id", id);
        setView(View.POST);
        view = View.POST;
    }

    private void openProfile(String uuid) {
        profileId = uuid;
        ClientSocial.profile = null;
        ClientSocial.send("profile", "uuid", uuid);
        setView(View.PROFILE);
    }

    private void openDm(String uuid, String name) {
        setView(View.DM);
        ClientSocial.dmWith = uuid;
        ClientSocial.dmName = name;
        ClientSocial.dmMsgs = null;
        ClientSocial.send("dm_open", "uuid", uuid);
        scroll = Double.MAX_VALUE;
        host.input().setFocused(true);
    }

    @Override
    public boolean back() {
        switch (view) {
            case POST -> {
                if (postFrom == View.PROFILE) {
                    view = View.PROFILE;
                    scroll = 0;
                    host.input().visible = false;
                } else {
                    setView(postFrom);
                }
                return true;
            }
            case PROFILE -> {
                if (profileId.equals(ClientSocial.myId())) {
                    return false;
                }
                setView(View.FEED);
                return true;
            }
            case DM -> {
                setView(View.DMS);
                return true;
            }
            case STORY -> {
                setView(View.FEED);
                return true;
            }
            case PICK -> {
                setView(View.FEED);
                return true;
            }
            case COMPOSE -> {
                view = View.PICK;
                scroll = 0;
                host.input().visible = false;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    public void submit() {
        String text = host.input().getValue().trim();
        if (text.isEmpty()) {
            return;
        }
        switch (view) {
            case CHAT -> ClientSocial.send("chat_send", "text", text);
            case DM -> {
                if (ClientSocial.dmWith == null) {
                    return;
                }
                CompoundTag args = new CompoundTag();
                args.putString("uuid", ClientSocial.dmWith);
                args.putString("text", text);
                ClientSocial.send("dm_send", args);
            }
            case COMPOSE -> {
                publish();
                return;
            }
            case POST -> {
                CompoundTag args = new CompoundTag();
                args.putString("id", postId);
                args.putString("text", text);
                ClientSocial.send("comment", args);
            }
            default -> {
                return;
            }
        }
        host.input().setValue("");
    }

    private void openStory(String uuid) {
        ClientSocial.storyItems = null;
        ClientSocial.send("story_get", "uuid", uuid);
        setView(View.STORY);
        storyIdx = 0;
        storyTicks = 0;
        storySeenIdx = -1;
        storyWait = 0;
    }

    private void nextStory() {
        List<ClientSocial.StoryItem> items = ClientSocial.storyItems;
        storyTicks = 0;
        if (items == null || storyIdx + 1 >= items.size()) {
            setView(View.FEED);
        } else {
            storyIdx++;
        }
    }

    private void prevStory() {
        storyTicks = 0;
        if (storyIdx > 0) {
            storyIdx--;
        }
    }

    private void openPick() {
        pickForStory = false;
        ClientSocial.send("photos");
        view = View.PICK;
        scroll = 0;
        host.input().visible = false;
    }

    private void openStoryPick() {
        openPick();
        pickForStory = true;
    }

    private void publish() {
        CompoundTag args = new CompoundTag();
        args.putString("photo", composePhoto);
        args.putString("caption", host.input().getValue().trim());
        ClientSocial.send("post_create", args);
        host.toast("Foto postada!");
        ClientSocial.feed = null;
        setView(View.FEED);
    }

    @Override
    public void tick() {
        ticks++;
        if (view == View.STORY) {
            List<ClientSocial.StoryItem> items = ClientSocial.storyItems;
            if (items == null) {
                if (++storyWait > 100) {
                    setView(View.FEED);
                }
            } else if (items.isEmpty()) {
                setView(View.FEED);
            } else {
                if (storyIdx >= items.size()) {
                    storyIdx = items.size() - 1;
                }
                PhotoCache.Photo ph = PhotoCache.get(items.get(storyIdx).photo());
                boolean video = ph != null && ph.video();
                if ((ph != null || PhotoCache.isMissing(items.get(storyIdx).photo())) && ++storyTicks >= (video ? 160 : 100)) {
                    nextStory();
                }
            }
        }
        if (view == View.FEED && ticks % 200 == 0) {
            ClientSocial.send("feed");
        } else if (view == View.DMS && ticks % 100 == 0) {
            ClientSocial.send("dm_list");
        }
    }

    // ---- Desenho ----------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        hits.clear();
        host.input().visible = false;
        int bodyH = h - TAB_H - 4;
        switch (view) {
            case FEED -> renderFeed(g, font, x, y, w, bodyH, mouseX, mouseY);
            case POST -> renderPost(g, font, x, y, w, bodyH, mouseX, mouseY);
            case PROFILE -> renderProfile(g, font, x, y, w, bodyH, mouseX, mouseY);
            case CHAT -> renderChat(g, font, x, y, w, bodyH, mouseX, mouseY);
            case DMS -> renderDms(g, font, x, y, w, bodyH, mouseX, mouseY);
            case DM -> renderDm(g, font, x, y, w, bodyH, mouseX, mouseY);
            case PICK -> renderPick(g, font, x, y, w, bodyH, mouseX, mouseY);
            case COMPOSE -> renderCompose(g, font, x, y, w, bodyH, mouseX, mouseY);
            case STORY -> {
                renderStory(g, font, x, y, w, h, mouseX, mouseY);
                return;
            }
        }
        renderTabs(g, font, x, y + h - TAB_H, w, mouseX, mouseY);
    }

    private int activeTab() {
        return switch (view) {
            case FEED, POST, PICK, COMPOSE, STORY -> 0;
            case CHAT -> 1;
            case DMS, DM -> 2;
            case PROFILE -> profileId.equals(ClientSocial.myId()) ? 3 : 0;
        };
    }

    private void renderTabs(GuiGraphics g, Font font, int x, int y, int w, int mouseX, int mouseY) {
        Ui.rrect(g, x, y, w, TAB_H, 7, 0xFF151927);
        int tw = w / TABS.length;
        int active = activeTab();
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + i * tw;
            boolean on = i == active;
            boolean hover = SocialUi.inside(mouseX, mouseY, tx, y, tw, TAB_H);
            int color = on ? 0xFFFFFFFF : hover ? SocialUi.TEXT : SocialUi.MUTED;
            Ui.centered(g, font, TABS[i], tx + tw / 2f, y + 5, 0.8f, color);
            if (on) {
                g.fill(tx + tw / 2 - 8, y + TAB_H - 3, tx + tw / 2 + 8, y + TAB_H - 2, SocialUi.ACCENT_TOP);
            }
            if (i == 2 && ClientSocial.unread > 0) {
                Ui.rrect(g, tx + tw / 2 + 10, y + 3, 6, 6, 3, 0xFFEF4444);
            }
            final int index = i;
            hits.add(tx, y, tw, TAB_H, () -> {
                switch (index) {
                    case 0 -> setView(View.FEED);
                    case 1 -> setView(View.CHAT);
                    case 2 -> setView(View.DMS);
                    default -> openProfile(ClientSocial.myId());
                }
            });
        }
    }

    private void note(GuiGraphics g, Font font, int x, int y, int w, int h, String text) {
        int ty = y + h / 2 - 8;
        for (FormattedCharSequence line : font.split(Component.literal(text), (int) ((w - 12) / S))) {
            Ui.text(g, font, line, x + 6, ty, S, SocialUi.MUTED);
            ty += 9;
        }
    }

    private void clampScroll(int total, int viewH) {
        maxScroll = Math.max(0, total - viewH);
        scroll = Mth.clamp(scroll, 0, maxScroll);
    }

    // ---- Feed -------------------------------------------------------------------------------------

    private List<FormattedCharSequence> captionLines(Font font, int w, String caption) {
        if (caption.isEmpty()) {
            return List.of();
        }
        List<FormattedCharSequence> lines = font.split(Component.literal(caption), (int) ((w - 8) / S));
        return lines.size() > 2 ? lines.subList(0, 2) : lines;
    }

    private int photoH(int w) {
        return w * 9 / 16;
    }

    private int cardHeight(Font font, int w, ClientSocial.Post post) {
        return 18 + photoH(w) + 4 + captionLines(font, w, post.caption()).size() * 8 + 18;
    }

    private void renderFeed(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        // Barra de cima: título e o botão "+ câmera" para postar uma foto.
        Ui.text(g, font, "Feed", x + 2, y + 3, 0.9f, 0xFFFFFFFF);
        int bw = 30;
        int bx = x + w - bw;
        boolean hover = SocialUi.inside(mouseX, mouseY, bx, y, bw, 14);
        Ui.rrectGradient(g, bx, y, bw, 14, 7, hover ? 0xFFF9A8D4 : SocialUi.ACCENT_TOP, SocialUi.ACCENT_BOTTOM);
        Ui.text(g, font, "+", bx + 5, y + 3, 1.0f, 0xFFFFFFFF);
        Glyphs.CAMERA.draw(g, bx + 15, y + 2, 1, 0xFFFFFFFF);
        hits.add(bx, y, bw, 14, this::openPick);
        y += 17;
        h -= 17;
        lastMouseY = mouseY;
        bubbleTop = y;
        renderBubbles(g, font, x, y, w, mouseX, mouseY);
        y += 36;
        h -= 36;
        List<ClientSocial.Post> feed = ClientSocial.feed;
        if (feed == null) {
            note(g, font, x, y, w, h, "Carregando o feed...");
            return;
        }
        if (feed.isEmpty()) {
            note(g, font, x, y, w, h, "Ninguém postou ainda. Tire uma foto na Câmera e poste pela Galeria!");
            return;
        }
        int total = 0;
        for (ClientSocial.Post p : feed) {
            total += cardHeight(font, w, p) + 5;
        }
        clampScroll(total, h);
        g.enableScissor(x, y, x + w, y + h);
        hits.clip(x, y, w, h);
        int cy = y - (int) scroll;
        for (ClientSocial.Post p : feed) {
            int ch = cardHeight(font, w, p);
            if (cy + ch >= y && cy <= y + h) {
                drawCard(g, font, x, cy, w, ch, p, mouseX, mouseY);
            }
            cy += ch + 5;
        }
        g.disableScissor();
        hits.unclip();
    }

    // ---- Stories ----------------------------------------------------------------------------------

    private void bubble(GuiGraphics g, Font font, int bx, int y, String uuid, String label, boolean seen,
            boolean plus, boolean hover) {
        int size = 24;
        int ringTop = seen ? 0xFF4B5268 : SocialUi.ACCENT_TOP;
        int ringBottom = seen ? 0xFF3A4056 : 0xFFFBBF24;
        Ui.rrectGradient(g, bx, y, size, size, 12, ringTop, ringBottom);
        Ui.rrect(g, bx + 2, y + 2, size - 4, size - 4, 10, 0xFF0F1220);
        SocialUi.avatar(g, uuid, bx + 5, y + 5, 14);
        if (hover) {
            Ui.rrect(g, bx, y, size, size, 12, 0x22FFFFFF);
        }
        if (plus) {
            Ui.rrect(g, bx + size - 9, y + size - 9, 10, 10, 5, 0xFF3B82F6);
            g.fill(bx + size - 6, y + size - 5, bx + size - 1, y + size - 4, 0xFFFFFFFF);
            g.fill(bx + size - 4, y + size - 7, bx + size - 3, y + size - 2, 0xFFFFFFFF);
        }
        Ui.centered(g, font, Ui.fit(font, label, size + 6, 0.6f), bx + size / 2f, y + size + 2, 0.6f,
                SocialUi.MUTED);
    }

    private void renderBubbles(GuiGraphics g, Font font, int x, int y, int w, int mouseX, int mouseY) {
        int step = 30;
        String me = ClientSocial.myId();
        ClientSocial.StoryGroup mine = null;
        java.util.List<ClientSocial.StoryGroup> others = new java.util.ArrayList<>();
        for (ClientSocial.StoryGroup grp : ClientSocial.storyGroups) {
            if (grp.uuid().equals(me)) {
                mine = grp;
            } else {
                others.add(grp);
            }
        }
        int total = (others.size() + 1) * step;
        bubbleScroll = Mth.clamp(bubbleScroll, 0, Math.max(0, total - w));
        g.enableScissor(x, y, x + w, y + 36);
        hits.clip(x, y, w, 36);
        int bx = x - (int) bubbleScroll;
        boolean hoverMe = SocialUi.inside(mouseX, mouseY, bx, y, 24, 24);
        bubble(g, font, bx, y, me, "Seu story", mine == null || mine.seen(), mine == null, hoverMe);
        if (mine == null) {
            hits.add(bx, y, 28, 36, this::openStoryPick);
        } else {
            hits.add(bx, y, 28, 36, () -> openStory(me));
            hits.add(bx + 15, y + 15, 12, 12, this::openStoryPick);
        }
        if (mine != null) {
            Ui.rrect(g, bx + 15, y + 15, 10, 10, 5, 0xFF3B82F6);
            g.fill(bx + 17, y + 19, bx + 23, y + 20, 0xFFFFFFFF);
            g.fill(bx + 19, y + 17, bx + 20, y + 23, 0xFFFFFFFF);
        }
        bx += step;
        for (ClientSocial.StoryGroup grp : others) {
            boolean hv = SocialUi.inside(mouseX, mouseY, bx, y, 24, 24);
            bubble(g, font, bx, y, grp.uuid(), grp.name(), grp.seen(), false, hv);
            hits.add(bx, y, 28, 36, () -> openStory(grp.uuid()));
            bx += step;
        }
        g.disableScissor();
        hits.unclip();
    }

    private void renderStory(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        List<ClientSocial.StoryItem> items = ClientSocial.storyItems;
        Ui.rrect(g, x, y, w, h, 8, 0xFF05060A);
        if (items == null || items.isEmpty()) {
            Ui.centered(g, font, items == null ? "Carregando..." : "Sem stories.", x + w / 2f, y + h / 2f - 4, 0.8f,
                    SocialUi.MUTED);
            return;
        }
        storyIdx = Mth.clamp(storyIdx, 0, items.size() - 1);
        ClientSocial.StoryItem item = items.get(storyIdx);
        if (storySeenIdx != storyIdx) {
            storySeenIdx = storyIdx;
            ClientSocial.send("story_view", "id", item.id());
        }
        SocialUi.photo(g, font, item.photo(), x, y, w, h, true);
        // Barras de progresso.
        PhotoCache.Photo ph = PhotoCache.get(item.photo());
        int dur = ph != null && ph.video() ? 160 : 100;
        int segW = (w - 8 - (items.size() - 1) * 2) / items.size();
        for (int i = 0; i < items.size(); i++) {
            int sx = x + 4 + i * (segW + 2);
            g.fill(sx, y + 4, sx + segW, y + 6, 0x66FFFFFF);
            int fill = i < storyIdx ? segW : i == storyIdx ? segW * Math.min(storyTicks, dur) / dur : 0;
            g.fill(sx, y + 4, sx + fill, y + 6, 0xFFFFFFFF);
        }
        // Quem postou.
        g.fillGradient(x, y + 7, x + w, y + 24, 0xAA000000, 0x00000000);
        SocialUi.avatar(g, ClientSocial.storyOwner, x + 5, y + 9, 10);
        Ui.text(g, font, ClientSocial.storyOwnerName + " · " + SocialUi.timeAgo(item.time()), x + 19, y + 11, 0.75f,
                0xFFFFFFFF);
        boolean mine = ClientSocial.storyOwner.equals(ClientSocial.myId());
        // Tocar à esquerda volta, no resto avança (registrado primeiro: os botões abaixo têm prioridade).
        hits.add(x, y + 24, w / 3, h - 24, this::prevStory);
        hits.add(x + w / 3, y + 24, w - w / 3, h - 24, this::nextStory);
        // Fechar.
        int cx = x + w - 14;
        boolean hx = SocialUi.inside(mouseX, mouseY, cx, y + 8, 12, 12);
        Ui.rrect(g, cx, y + 8, 12, 12, 6, hx ? 0xCC000000 : 0x88000000);
        Ui.centered(g, font, "x", cx + 6, y + 11, 0.8f, 0xFFFFFFFF);
        hits.add(x + w - 16, y + 7, 16, 16, () -> setView(View.FEED));
        if (mine) {
            int by = y + h - 30;
            g.fillGradient(x, by - 8, x + w, y + h, 0x00000000, 0xCC000000);
            String seen = item.views() == 0 ? "Ninguém viu ainda" : item.views() + " viram: "
                    + String.join(", ", item.viewers());
            Ui.text(g, font, Ui.fit(font, seen, w - 44, 0.7f), x + 5, by + 4, 0.7f, 0xFFFFFFFF);
            int dw = 36;
            boolean hd = SocialUi.inside(mouseX, mouseY, x + w - dw - 4, by + 12, dw, 14);
            SocialUi.button(g, font, x + w - dw - 4, by + 12, dw, 14, "Apagar", 0xFFF87171, 0xFFDC2626, hd);
            hits.add(x + w - dw - 4, by + 12, dw, 14, () -> {
                ClientSocial.send("story_delete", "id", item.id());
                setView(View.FEED);
            });
        }
    }

    private void drawCard(GuiGraphics g, Font font, int x, int y, int w, int ch, ClientSocial.Post p, int mouseX,
            int mouseY) {
        Ui.rrect(g, x, y, w, ch, 6, SocialUi.CARD);
        SocialUi.avatar(g, p.author(), x + 4, y + 3, 11);
        Ui.text(g, font, Ui.fit(font, p.authorName(), w - 52, 0.85f), x + 19, y + 5, 0.85f, 0xFFFFFFFF);
        String ago = SocialUi.timeAgo(p.time());
        Ui.text(g, font, ago, x + w - 4 - Ui.width(font, ago, 0.7f), y + 6, 0.7f, SocialUi.MUTED);
        hits.add(x + 3, y + 2, w - 40, 14, () -> openProfile(p.author()));

        int py = y + 18;
        int ph = photoH(w);
        SocialUi.photo(g, font, p.photo(), x, py, w, ph);
        hits.add(x, py, w, ph, () -> openPost(p.id()));

        int ty = py + ph + 4;
        for (FormattedCharSequence line : captionLines(font, w, p.caption())) {
            Ui.text(g, font, line, x + 4, ty, S, SocialUi.TEXT);
            ty += 8;
        }
        int fy = y + ch - 14;
        boolean hoverLike = SocialUi.inside(mouseX, mouseY, x + 2, fy - 1, 30, 12);
        String heart = (p.liked() ? "♥ " : "♡ ") + p.likes();
        Ui.text(g, font, heart, x + 5, fy + 1, 0.85f, p.liked() ? 0xFFF43F5E : hoverLike ? 0xFFFFFFFF : SocialUi.MUTED);
        hits.add(x + 2, fy - 1, 30, 12, () -> ClientSocial.send("like", "id", p.id()));
        Ui.text(g, font, p.comments() + " comentários", x + 36, fy + 1, 0.75f, SocialUi.MUTED);
        hits.add(x + 34, fy - 1, w - 36, 12, () -> openPost(p.id()));
    }

    // ---- Postar (escolher foto e legenda) ---------------------------------------------------------

    private void renderPick(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        Ui.text(g, font, pickForStory ? "Escolha para o story" : "Escolha uma foto para postar", x + 2, y + 2,
                0.85f, 0xFFFFFFFF);
        int top = y + 14;
        int viewH = h - 14;
        List<ClientSocial.PhotoRef> photos = ClientSocial.photos;
        if (photos == null) {
            note(g, font, x, top, w, viewH, "Carregando suas fotos...");
            return;
        }
        if (photos.isEmpty()) {
            note(g, font, x, top, w, viewH, "Você ainda não tem fotos. Abra o app Câmera e tire uma!");
            return;
        }
        int cell = (w - 4) / 2;
        int cellH = cell * 3 / 4;
        int rows = (photos.size() + 1) / 2;
        clampScroll(rows * (cellH + 4), viewH);
        g.enableScissor(x, top, x + w, top + viewH);
        hits.clip(x, top, w, viewH);
        for (int i = 0; i < photos.size(); i++) {
            int px = x + (i % 2) * (cell + 4);
            int py = top + (i / 2) * (cellH + 4) - (int) scroll;
            if (py + cellH < top || py > top + viewH) {
                continue;
            }
            ClientSocial.PhotoRef ref = photos.get(i);
            SocialUi.photo(g, font, ref.id(), px, py, cell, cellH);
            if (SocialUi.inside(mouseX, mouseY, px, py, cell, cellH)) {
                g.fill(px, py, px + cell, py + cellH, 0x33FFFFFF);
            }
            hits.add(px, py, cell, cellH, () -> {
                if (pickForStory) {
                    ClientSocial.send("story_create", "photo", ref.id());
                    ClientSocial.send("feed");
                    setView(View.FEED);
                    return;
                }
                composePhoto = ref.id();
                view = View.COMPOSE;
                host.input().setValue("");
                host.input().setFocused(true);
            });
        }
        g.disableScissor();
        hits.unclip();
    }

    private void renderCompose(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        int ph = Math.min(w * 3 / 4, h - 46);
        SocialUi.photo(g, font, composePhoto, x, y, w, ph, true);
        int iy = y + ph + 6;
        SocialUi.input(host, g, font, x, iy, w, INPUT_H, "Legenda (opcional)", mouseX, mouseY, 0f);
        int by = iy + INPUT_H + 4;
        boolean hover = SocialUi.inside(mouseX, mouseY, x, by, w, 16);
        SocialUi.button(g, font, x, by, w, 16, "Publicar", SocialUi.ACCENT_TOP, SocialUi.ACCENT_BOTTOM, hover);
        hits.add(x, by, w, 16, this::publish);
    }

    // ---- Post -------------------------------------------------------------------------------------

    private void renderPost(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        ClientSocial.Post p = ClientSocial.currentPost;
        if (p == null || !p.id().equals(postId)) {
            note(g, font, x, y, w, h, "Carregando...");
            return;
        }
        int listH = h - INPUT_H - 4;
        List<FormattedCharSequence> caption = p.caption().isEmpty() ? List.of()
                : font.split(Component.literal(p.caption()), (int) ((w - 8) / S));
        boolean mine = p.author().equals(ClientSocial.myId());
        boolean canDelete = mine || ClientSocial.canModerate;
        int ph = photoH(w) + 8;

        int total = 18 + ph + 4 + caption.size() * 8 + 18 + (canDelete ? 18 : 0) + 6;
        for (ClientSocial.Comment c : ClientSocial.currentComments) {
            total += commentLines(font, w, c).size() * 8 + 12;
        }
        clampScroll(total, listH);

        g.enableScissor(x, y, x + w, y + listH);
        hits.clip(x, y, w, listH);
        int cy = y - (int) scroll;
        SocialUi.avatar(g, p.author(), x + 2, cy + 3, 11);
        Ui.text(g, font, Ui.fit(font, p.authorName(), w - 50, 0.85f), x + 17, cy + 5, 0.85f, 0xFFFFFFFF);
        String ago = SocialUi.timeAgo(p.time());
        Ui.text(g, font, ago, x + w - 2 - Ui.width(font, ago, 0.7f), cy + 6, 0.7f, SocialUi.MUTED);
        hits.add(x, cy + 2, w - 40, 14, () -> openProfile(p.author()));
        cy += 18;
        SocialUi.photo(g, font, p.photo(), x, cy, w, ph, true);
        cy += ph + 4;
        for (FormattedCharSequence line : caption) {
            Ui.text(g, font, line, x + 2, cy, S, SocialUi.TEXT);
            cy += 8;
        }
        boolean hoverLike = SocialUi.inside(mouseX, mouseY, x, cy + 3, 32, 12);
        Ui.text(g, font, (p.liked() ? "♥ " : "♡ ") + p.likes(), x + 2, cy + 5, 0.9f,
                p.liked() ? 0xFFF43F5E : hoverLike ? 0xFFFFFFFF : SocialUi.MUTED);
        hits.add(x, cy + 3, 32, 12, () -> ClientSocial.send("like", "id", p.id()));
        Ui.text(g, font, p.comments() + " comentários", x + 38, cy + 6, 0.75f, SocialUi.MUTED);
        cy += 18;
        if (canDelete) {
            boolean hv = SocialUi.inside(mouseX, mouseY, x, cy, w, 14);
            SocialUi.button(g, font, x, cy, w, 14, confirmDelete ? "Confirmar exclusão?" : "Apagar post", 0xFFF87171,
                    0xFFDC2626, hv);
            hits.add(x, cy, w, 14, () -> {
                if (confirmDelete) {
                    ClientSocial.send("post_delete", "id", p.id());
                    ClientSocial.send("feed");
                    ClientSocial.feed = null;
                    setView(View.FEED);
                } else {
                    confirmDelete = true;
                }
            });
            cy += 18;
        }
        cy += 6;
        for (ClientSocial.Comment c : ClientSocial.currentComments) {
            List<FormattedCharSequence> lines = commentLines(font, w, c);
            Ui.text(g, font, Ui.fit(font, c.authorName(), w - 60, 0.75f), x + 2, cy, 0.75f, 0xFFF9A8D4);
            String t = SocialUi.timeAgo(c.time());
            float tw = Ui.width(font, t, 0.65f);
            Ui.text(g, font, t, x + w - 2 - tw, cy + 1, 0.65f, SocialUi.MUTED);
            boolean removable = c.author().equals(ClientSocial.myId()) || ClientSocial.canModerate;
            if (removable) {
                String del = "x";
                float dx = x + w - 8 - tw - Ui.width(font, del, 0.75f);
                Ui.text(g, font, del, dx, cy, 0.75f, 0xFFF87171);
                hits.add((int) dx - 2, cy - 2, 10, 11, () -> {
                    CompoundTag args = new CompoundTag();
                    args.putString("id", p.id());
                    args.putLong("cid", c.id());
                    ClientSocial.send("comment_delete", args);
                });
            }
            cy += 9;
            for (FormattedCharSequence line : lines) {
                Ui.text(g, font, line, x + 2, cy, S, SocialUi.TEXT);
                cy += 8;
            }
            cy += 3;
        }
        g.disableScissor();
        hits.unclip();
        SocialUi.input(host, g, font, x, y + h - INPUT_H, w, INPUT_H, "Comentar...", mouseX, mouseY, 0f);
    }

    private List<FormattedCharSequence> commentLines(Font font, int w, ClientSocial.Comment c) {
        return font.split(Component.literal(c.text()), (int) ((w - 6) / S));
    }

    // ---- Perfil -----------------------------------------------------------------------------------

    private void renderProfile(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        ClientSocial.Profile pr = ClientSocial.profile;
        if (pr == null || !pr.uuid().equals(profileId)) {
            note(g, font, x, y, w, h, "Carregando perfil...");
            return;
        }
        boolean me = pr.uuid().equals(ClientSocial.myId());
        int headH = 38 + (me ? 0 : 20);
        int cell = (w - 4) / 2;
        int cellH = cell * 3 / 4;
        int rows = (pr.posts().size() + 1) / 2;
        int total = headH + rows * (cellH + 4);
        clampScroll(total, h);

        g.enableScissor(x, y, x + w, y + h);
        hits.clip(x, y, w, h);
        int cy = y - (int) scroll;
        SocialUi.avatar(g, pr.uuid(), x + 3, cy + 3, 24);
        Ui.text(g, font, Ui.fit(font, pr.name(), w - 36, 1.0f), x + 33, cy + 6, 1.0f, 0xFFFFFFFF);
        Ui.text(g, font, pr.posts().size() + " posts  ·  " + pr.likes() + " curtidas", x + 33, cy + 18, 0.75f,
                SocialUi.MUTED);
        cy += 34;
        if (!me) {
            boolean hv = SocialUi.inside(mouseX, mouseY, x, cy, w, 16);
            SocialUi.button(g, font, x, cy, w, 16, "Enviar mensagem", SocialUi.ACCENT_TOP, SocialUi.ACCENT_BOTTOM, hv);
            hits.add(x, cy, w, 16, () -> openDm(pr.uuid(), pr.name()));
            cy += 20;
        } else {
            cy += 4;
        }
        if (pr.posts().isEmpty()) {
            Ui.text(g, font, me ? "Você ainda não postou nada." : "Nenhum post ainda.", x + 4, cy + 4, S,
                    SocialUi.MUTED);
        }
        for (int i = 0; i < pr.posts().size(); i++) {
            ClientSocial.Post p = pr.posts().get(i);
            int px = x + (i % 2) * (cell + 4);
            int py = cy + (i / 2) * (cellH + 4);
            if (py + cellH < y || py > y + h) {
                continue;
            }
            SocialUi.photo(g, font, p.photo(), px, py, cell, cellH);
            if (SocialUi.inside(mouseX, mouseY, px, py, cell, cellH)) {
                g.fill(px, py, px + cell, py + cellH, 0x33FFFFFF);
            }
            Ui.text(g, font, "♥ " + p.likes(), px + 3, py + cellH - 9, 0.7f, 0xFFFFFFFF);
            hits.add(px, py, cell, cellH, () -> openPost(p.id()));
        }
        g.disableScissor();
        hits.unclip();
    }

    // ---- Chat e mensagens -------------------------------------------------------------------------

    /** Desenha as mensagens ancoradas ao fim da lista. */
    private void messages(GuiGraphics g, Font font, int x, int y, int w, int h, List<ClientSocial.Msg> list,
            boolean names) {
        int bubbleW = (int) (w * 0.8f);
        String me = ClientSocial.myId();
        int[] heights = new int[list.size()];
        List<List<FormattedCharSequence>> split = new java.util.ArrayList<>(list.size());
        int total = 0;
        for (int i = 0; i < list.size(); i++) {
            ClientSocial.Msg m = list.get(i);
            List<FormattedCharSequence> lines = font.split(Component.literal(m.text()), (int) ((bubbleW - 10) / S));
            split.add(lines);
            boolean mine = m.from().equals(me);
            heights[i] = lines.size() * 8 + 6 + (names && !mine ? 8 : 0);
            total += heights[i] + 4;
        }
        if (total < h) {
            maxScroll = 0;
            scroll = 0;
        } else {
            clampScroll(total, h);
        }
        g.enableScissor(x, y, x + w, y + h);
        hits.clip(x, y, w, h);
        int cy = y - (int) scroll + Math.max(0, h - total);
        for (int i = 0; i < list.size(); i++) {
            ClientSocial.Msg m = list.get(i);
            boolean mine = m.from().equals(me);
            int bh = heights[i];
            if (cy + bh >= y && cy <= y + h) {
                int longest = 0;
                for (FormattedCharSequence line : split.get(i)) {
                    longest = Math.max(longest, (int) (font.width(line) * S));
                }
                String label = SocialUi.timeAgo(m.time());
                int bw = Math.max(Math.min(bubbleW, longest + 10), names && !mine ? (int) Ui.width(font, m.fromName(), 0.7f) + 10 : 24);
                int bx = mine ? x + w - bw - 2 : x + 2;
                if (mine) {
                    Ui.rrectGradient(g, bx, cy, bw, bh, 6, SocialUi.ACCENT_TOP, SocialUi.ACCENT_BOTTOM);
                } else {
                    Ui.rrect(g, bx, cy, bw, bh, 6, 0xFF262B3D);
                }
                int ty = cy + 3;
                if (names && !mine) {
                    Ui.text(g, font, m.fromName(), bx + 5, ty, 0.7f, 0xFFF9A8D4);
                    hits.add(bx, cy, bw, 9, () -> openProfile(m.from()));
                    ty += 8;
                }
                for (FormattedCharSequence line : split.get(i)) {
                    Ui.text(g, font, line, bx + 5, ty, S, 0xFFFFFFFF);
                    ty += 8;
                }
                if (label.isEmpty()) {
                    ty += 0;
                }
            }
            cy += bh + 4;
        }
        g.disableScissor();
        hits.unclip();
    }

    private void renderChat(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        if (ClientSocial.chat == null) {
            note(g, font, x, y, w, h, "Entrando no chat...");
            return;
        }
        if (seenChat != ClientSocial.chatVersion) {
            seenChat = ClientSocial.chatVersion;
            scroll = Double.MAX_VALUE;
        }
        int listH = h - INPUT_H - 4;
        if (ClientSocial.chat.isEmpty()) {
            note(g, font, x, y, w, listH, "Chat geral do servidor. Diga olá!");
        } else {
            messages(g, font, x, y, w, listH, ClientSocial.chat, true);
        }
        SocialUi.input(host, g, font, x, y + h - INPUT_H, w, INPUT_H, "Mensagem...", mouseX, mouseY, 0f);
    }

    private void renderDms(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        if (ClientSocial.convs == null) {
            note(g, font, x, y, w, h, "Carregando conversas...");
            return;
        }
        int rowH = 22;
        int total = 12 + ClientSocial.convs.size() * (rowH + 2) + 14 + ClientSocial.online.size() * (rowH + 2);
        if (ClientSocial.convs.isEmpty()) {
            total += 12;
        }
        clampScroll(total, h);
        g.enableScissor(x, y, x + w, y + h);
        hits.clip(x, y, w, h);
        int cy = y - (int) scroll;
        Ui.text(g, font, "Conversas", x + 2, cy + 1, 0.8f, SocialUi.MUTED);
        cy += 12;
        if (ClientSocial.convs.isEmpty()) {
            Ui.text(g, font, "Nenhuma ainda.", x + 4, cy, S, SocialUi.MUTED);
            cy += 12;
        }
        for (ClientSocial.Conv c : ClientSocial.convs) {
            boolean hv = SocialUi.inside(mouseX, mouseY, x, cy, w, rowH);
            Ui.rrect(g, x, cy, w, rowH, 6, hv ? 0xFF262B3D : SocialUi.CARD);
            SocialUi.avatar(g, c.uuid(), x + 4, cy + 5, 12);
            Ui.text(g, font, Ui.fit(font, c.name(), w - 40, 0.85f), x + 21, cy + 4, 0.85f, 0xFFFFFFFF);
            String last = (c.mine() ? "Você: " : "") + c.last();
            Ui.text(g, font, Ui.fit(font, last, w - 40, 0.7f), x + 21, cy + 13, 0.7f,
                    c.unread() > 0 ? 0xFFFFFFFF : SocialUi.MUTED);
            if (c.unread() > 0) {
                Ui.rrect(g, x + w - 12, cy + 8, 7, 7, 3, 0xFFEF4444);
            }
            hits.add(x, cy, w, rowH, () -> openDm(c.uuid(), c.name()));
            cy += rowH + 2;
        }
        cy += 4;
        Ui.text(g, font, "Online agora", x + 2, cy + 1, 0.8f, SocialUi.MUTED);
        cy += 10;
        for (ClientSocial.Person p : ClientSocial.online) {
            boolean hv = SocialUi.inside(mouseX, mouseY, x, cy, w, rowH);
            Ui.rrect(g, x, cy, w, rowH, 6, hv ? 0xFF262B3D : SocialUi.CARD);
            SocialUi.avatar(g, p.uuid(), x + 4, cy + 5, 12);
            Ui.text(g, font, Ui.fit(font, p.name(), w - 40, 0.85f), x + 21, cy + 8, 0.85f, 0xFFFFFFFF);
            Ui.rrect(g, x + w - 11, cy + 9, 5, 5, 2, 0xFF34D399);
            hits.add(x, cy, w, rowH, () -> openDm(p.uuid(), p.name()));
            cy += rowH + 2;
        }
        g.disableScissor();
        hits.unclip();
    }

    private void renderDm(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        SocialUi.avatar(g, ClientSocial.dmWith == null ? "" : ClientSocial.dmWith, x + 2, y + 1, 10);
        Ui.text(g, font, Ui.fit(font, ClientSocial.dmName, w - 20, 0.9f), x + 16, y + 3, 0.9f, 0xFFFFFFFF);
        int top = y + 15;
        int listH = h - 15 - INPUT_H - 4;
        if (ClientSocial.dmMsgs == null) {
            note(g, font, x, top, w, listH, "Carregando...");
        } else {
            if (seenDm != ClientSocial.dmVersion) {
                seenDm = ClientSocial.dmVersion;
                scroll = Double.MAX_VALUE;
            }
            if (ClientSocial.dmMsgs.isEmpty()) {
                note(g, font, x, top, w, listH, "Comece a conversa!");
            } else {
                messages(g, font, x, top, w, listH, ClientSocial.dmMsgs, false);
            }
        }
        SocialUi.input(host, g, font, x, y + h - INPUT_H, w, INPUT_H, "Mensagem...", mouseX, mouseY, 0f);
    }

    // ---- Entrada ----------------------------------------------------------------------------------

    @Override
    public boolean click(int x, int y, int w, int h, double mouseX, double mouseY) {
        return hits.click(mouseX, mouseY);
    }

    @Override
    public boolean scroll(double amount) {
        if (view == View.FEED && lastMouseY >= bubbleTop && lastMouseY < bubbleTop + 36) {
            bubbleScroll = Math.max(0, bubbleScroll - amount * 20);
            return true;
        }
        scroll = Mth.clamp(scroll - amount * 16, 0, Math.max(maxScroll, 0));
        return true;
    }
}
