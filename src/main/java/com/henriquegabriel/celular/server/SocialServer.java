package com.henriquegabriel.celular.server;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.henriquegabriel.celular.CelularConfig;
import com.henriquegabriel.celular.CelularMod;
import com.henriquegabriel.celular.net.SocialAction;
import com.henriquegabriel.celular.net.SocialData;
import com.henriquegabriel.celular.server.SocialStore.ChatMsg;
import com.henriquegabriel.celular.server.SocialStore.Comment;
import com.henriquegabriel.celular.server.SocialStore.Dm;
import com.henriquegabriel.celular.server.SocialStore.PhotoMeta;
import com.henriquegabriel.celular.server.SocialStore.Post;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Trata as ações que o celular manda e responde com {@link SocialData}. */
public final class SocialServer {
    public static final int CHUNK_SIZE = 24000;
    private static final int MAX_CHUNKS = 1000;
    private static final int MAX_CAPTION = 140;
    private static final int MAX_TEXT = 200;

    /** Uploads em andamento: jogador -> (foto -> pedaços recebidos). */
    private static final Map<UUID, Map<String, Upload>> UPLOADS = new HashMap<>();
    /** Horários das últimas mensagens de cada jogador (limite por minuto). */
    private static final Map<UUID, Deque<Long>> MESSAGES = new HashMap<>();
    /** Horários dos últimos pedidos de foto de cada jogador. */
    private static final Map<UUID, Deque<Long>> PHOTO_GETS = new HashMap<>();

    private static final class Upload {
        final byte[][] parts;
        int received;

        Upload(int n) {
            parts = new byte[n][];
        }
    }

    private SocialServer() {
    }

    public static void handle(SocialAction action, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        SocialStore store = SocialStore.get();
        if (store == null) {
            return;
        }
        String me = player.getStringUUID();
        store.learnName(me, player.getGameProfile().getName());
        CompoundTag args = action.args();
        try {
            switch (action.action()) {
                case "photo_chunk" -> uploadChunk(store, player, args);
                case "photo_get" -> sendPhoto(store, player, args.getString("id"));
                case "photos" -> sendPhotos(store, player);
                case "photo_delete" -> deletePhoto(store, player, args.getString("id"));
                case "feed" -> {
                    sendFeed(store, player);
                    sendStories(store, player);
                }
                case "story_get" -> sendStoryItems(store, player, args.getString("uuid"));
                case "story_create" -> createStory(store, player, args.getString("photo"));
                case "story_delete" -> {
                    SocialStore.Story st = store.story(args.getString("id"));
                    if (st != null && (st.owner.equals(me) || isOp(player))) {
                        store.deleteStory(st.id);
                        sendStories(store, player);
                    }
                }
                case "story_view" -> {
                    SocialStore.Story st = store.story(args.getString("id"));
                    if (st != null) {
                        store.markViewed(st, me);
                    }
                }
                case "call_start" -> CallServer.start(player, args.getString("uuid"), args.getBoolean("video"));
                case "call_accept" -> CallServer.accept(player);
                case "call_end" -> CallServer.end(player, "Chamada encerrada.");
                case "vframe" -> CallServer.relayFrame(player, args.getByteArray("d"));
                case "post_get" -> {
                    Post post = store.post(args.getString("id"));
                    if (post != null) {
                        sendPost(store, player, post);
                    }
                }
                case "post_create" -> createPost(store, player, args);
                case "post_delete" -> deletePost(store, player, args.getString("id"));
                case "like" -> {
                    Post post = store.post(args.getString("id"));
                    if (post != null) {
                        store.toggleLike(post, me);
                        sendPost(store, player, post);
                    }
                }
                case "comment" -> comment(store, player, args);
                case "comment_delete" -> {
                    Post post = store.post(args.getString("id"));
                    if (post != null && store.deleteComment(post, args.getLong("cid"), me, isOp(player))) {
                        sendPost(store, player, post);
                    }
                }
                case "profile" -> sendProfile(store, player, args.getString("uuid"));
                case "chat_history" -> sendChat(store, player);
                case "chat_send" -> chatSend(store, player, args.getString("text"));
                case "dm_list" -> sendConversations(store, player);
                case "dm_open" -> openDm(store, player, args.getString("uuid"));
                case "dm_send" -> sendDm(store, player, args.getString("uuid"), args.getString("text"));
                case "dm_read" -> {
                    if (SocialStore.validId(args.getString("uuid"))) {
                        store.markRead(me, args.getString("uuid"));
                    }
                }
                default -> CelularMod.LOGGER.debug("Ação desconhecida do celular: {}", action.action());
            }
        } catch (RuntimeException e) {
            CelularMod.LOGGER.warn("Erro ao tratar a ação '{}' do celular", action.action(), e);
        }
    }

    public static void playerLeft(ServerPlayer player) {
        UPLOADS.remove(player.getUUID());
        MESSAGES.remove(player.getUUID());
        PHOTO_GETS.remove(player.getUUID());
        CallServer.end(player, "A pessoa saiu do jogo.");
    }

    public static void playerJoined(ServerPlayer player) {
        SocialStore store = SocialStore.get();
        if (store == null) {
            return;
        }
        String me = player.getStringUUID();
        store.learnName(me, player.getGameProfile().getName());
        CompoundTag tag = new CompoundTag();
        tag.putInt("n", store.unreadTotal(me));
        send(player, "unread", tag);
    }

    // ---- Utilidades -------------------------------------------------------------------------------

    private static boolean isOp(ServerPlayer player) {
        return player.hasPermissions(2);
    }

    static void send(ServerPlayer player, String kind, CompoundTag data) {
        PacketDistributor.sendToPlayer(player, new SocialData(kind, data));
    }

    static void toast(ServerPlayer player, String message) {
        CompoundTag tag = new CompoundTag();
        tag.putString("msg", message);
        send(player, "toast", tag);
    }

    /** Limite de mensagens por minuto. Devolve true (e avisa) se o jogador passou do limite. */
    private static boolean limited(ServerPlayer player) {
        long now = System.currentTimeMillis();
        Deque<Long> times = MESSAGES.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() > 60_000L) {
            times.pollFirst();
        }
        if (times.size() >= CelularConfig.MENSAGENS_POR_MINUTO.get()) {
            toast(player, "Calma! Você está mandando muita coisa.");
            return true;
        }
        times.addLast(now);
        return false;
    }

    private static String clean(String text, int max) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length() && sb.length() < max; i++) {
            char c = text.charAt(i);
            if (c >= ' ' && c != 127 && c != '§') {
                sb.append(c);
            }
        }
        return sb.toString().strip();
    }

    // ---- Fotos ------------------------------------------------------------------------------------

    private static void uploadChunk(SocialStore store, ServerPlayer player, CompoundTag args) {
        String id = args.getString("id");
        int index = args.getInt("i");
        int total = args.getInt("n");
        byte[] bytes = args.getByteArray("d");
        if (!SocialStore.validId(id) || total < 1 || total > MAX_CHUNKS || index < 0 || index >= total
                || bytes.length > CHUNK_SIZE + 1024) {
            return;
        }
        String me = player.getStringUUID();
        Map<String, Upload> mine = UPLOADS.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
        Upload upload = mine.get(id);
        if (upload == null) {
            if (mine.size() >= 3) {
                result(player, id, false, "Muitos envios ao mesmo tempo.");
                return;
            }
            if (store.photoCount(me) >= CelularConfig.MAX_FOTOS.get()) {
                result(player, id, false, "Sua galeria está cheia (" + CelularConfig.MAX_FOTOS.get()
                        + " fotos). Apague alguma.");
                return;
            }
            if (store.photo(id) != null) {
                return;
            }
            upload = new Upload(total);
            mine.put(id, upload);
        }
        if (upload.parts.length != total) {
            mine.remove(id);
            return;
        }
        if (upload.parts[index] == null) {
            upload.parts[index] = bytes;
            upload.received++;
        }
        if (upload.received < total) {
            return;
        }
        mine.remove(id);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : upload.parts) {
            out.write(part, 0, part.length);
        }
        byte[] all = out.toByteArray();
        boolean video = looksLikeVideo(all);
        int limitKb = video ? CelularConfig.MAX_VIDEO_KB.get() : CelularConfig.MAX_FOTO_KB.get();
        if (all.length > limitKb * 1024) {
            result(player, id, false, (video ? "O vídeo" : "A foto") + " é grande demais.");
            return;
        }
        if (!video && !looksLikeImage(all)) {
            result(player, id, false, "Arquivo inválido.");
            return;
        }
        if (!store.addPhoto(id, me, all)) {
            result(player, id, false, "Não deu para salvar a foto no servidor.");
            return;
        }
        result(player, id, true, video ? "Vídeo salvo na galeria." : "Foto salva na galeria.");
        sendPhotos(store, player);
    }

    private static boolean looksLikeVideo(byte[] b) {
        return b.length > 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p';
    }

    private static boolean looksLikeImage(byte[] b) {
        if (b.length < 8) {
            return false;
        }
        boolean jpeg = (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
        boolean png = (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
        return jpeg || png;
    }

    private static void result(ServerPlayer player, String id, boolean ok, String message) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putBoolean("ok", ok);
        tag.putString("msg", message);
        send(player, "photo_result", tag);
    }

    private static void sendPhoto(SocialStore store, ServerPlayer player, String id) {
        long now = System.currentTimeMillis();
        Deque<Long> times = PHOTO_GETS.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() > 10_000L) {
            times.pollFirst();
        }
        if (times.size() >= 40) {
            return;
        }
        times.addLast(now);

        byte[] bytes = store.readPhoto(id);
        if (bytes == null) {
            CompoundTag tag = new CompoundTag();
            tag.putString("id", id);
            send(player, "photo_missing", tag);
            return;
        }
        int n = (bytes.length + CHUNK_SIZE - 1) / CHUNK_SIZE;
        for (int i = 0; i < n; i++) {
            int from = i * CHUNK_SIZE;
            int to = Math.min(bytes.length, from + CHUNK_SIZE);
            byte[] part = new byte[to - from];
            System.arraycopy(bytes, from, part, 0, part.length);
            CompoundTag tag = new CompoundTag();
            tag.putString("id", id);
            tag.putInt("i", i);
            tag.putInt("n", n);
            tag.putByteArray("d", part);
            send(player, "photo_chunk", tag);
        }
    }

    private static void sendPhotos(SocialStore store, ServerPlayer player) {
        ListTag list = new ListTag();
        for (PhotoMeta p : store.photosOf(player.getStringUUID())) {
            CompoundTag t = new CompoundTag();
            t.putString("id", p.id);
            t.putLong("time", p.time);
            list.add(t);
        }
        CompoundTag tag = new CompoundTag();
        tag.put("photos", list);
        tag.putInt("max", CelularConfig.MAX_FOTOS.get());
        send(player, "photos", tag);
    }

    private static void deletePhoto(SocialStore store, ServerPlayer player, String id) {
        PhotoMeta meta = store.photo(id);
        if (meta == null) {
            return;
        }
        if (!meta.owner.equals(player.getStringUUID()) && !isOp(player)) {
            return;
        }
        store.deletePhoto(id);
        sendPhotos(store, player);
    }

    // ---- Posts ------------------------------------------------------------------------------------

    private static CompoundTag postTag(SocialStore store, Post post, String viewer) {
        CompoundTag t = new CompoundTag();
        t.putString("id", post.id);
        t.putString("photo", post.photo);
        t.putString("author", post.author);
        t.putString("authorName", store.name(post.author));
        t.putString("caption", post.caption);
        t.putLong("time", post.time);
        t.putInt("likes", post.likes.size());
        t.putBoolean("liked", post.likes.contains(viewer));
        t.putInt("comments", post.comments.size());
        return t;
    }

    private static ListTag postList(SocialStore store, List<Post> posts, String viewer) {
        ListTag list = new ListTag();
        for (Post p : posts) {
            list.add(postTag(store, p, viewer));
        }
        return list;
    }

    private static void sendFeed(SocialStore store, ServerPlayer player) {
        CompoundTag tag = new CompoundTag();
        tag.put("posts", postList(store, store.feed(CelularConfig.POSTS_NO_FEED.get()), player.getStringUUID()));
        send(player, "feed", tag);
    }

    // ---- Stories ----------------------------------------------------------------------------------

    private static void createStory(SocialStore store, ServerPlayer player, String photoId) {
        PhotoMeta photo = store.photo(photoId);
        if (photo == null || !photo.owner.equals(player.getStringUUID())) {
            toast(player, "Essa foto não é sua.");
            return;
        }
        if (limited(player)) {
            return;
        }
        store.addStory(photoId, player.getStringUUID());
        toast(player, "Story publicado! Some em 24 horas.");
        sendStories(store, player);
    }

    /** Lista as bolinhas do topo do Feed: uma por jogador que tem story ativo. */
    static void sendStories(SocialStore store, ServerPlayer player) {
        String me = player.getStringUUID();
        Map<String, long[]> groups = new java.util.LinkedHashMap<>(); // dono -> {quantidade, mais novo, vistos}
        for (SocialStore.Story st : store.stories()) {
            long[] g = groups.computeIfAbsent(st.owner, k -> new long[3]);
            g[0]++;
            g[1] = Math.max(g[1], st.time);
            if (st.owner.equals(me) || st.viewers.contains(me)) {
                g[2]++;
            }
        }
        List<Map.Entry<String, long[]>> sorted = new ArrayList<>(groups.entrySet());
        sorted.sort((a, b) -> {
            boolean sa = a.getValue()[2] >= a.getValue()[0];
            boolean sb = b.getValue()[2] >= b.getValue()[0];
            if (sa != sb) {
                return sa ? 1 : -1;
            }
            return Long.compare(b.getValue()[1], a.getValue()[1]);
        });
        ListTag list = new ListTag();
        for (Map.Entry<String, long[]> e : sorted) {
            CompoundTag t = new CompoundTag();
            t.putString("uuid", e.getKey());
            t.putString("name", store.name(e.getKey()));
            t.putInt("count", (int) e.getValue()[0]);
            t.putLong("time", e.getValue()[1]);
            t.putBoolean("seen", e.getValue()[2] >= e.getValue()[0]);
            list.add(t);
        }
        CompoundTag tag = new CompoundTag();
        tag.put("groups", list);
        send(player, "stories", tag);
    }

    private static void sendStoryItems(SocialStore store, ServerPlayer player, String owner) {
        String me = player.getStringUUID();
        ListTag list = new ListTag();
        for (SocialStore.Story st : store.stories()) {
            if (!st.owner.equals(owner)) {
                continue;
            }
            CompoundTag t = new CompoundTag();
            t.putString("id", st.id);
            t.putString("photo", st.photo);
            t.putLong("time", st.time);
            t.putInt("views", st.viewers.size());
            if (owner.equals(me)) {
                ListTag names = new ListTag();
                for (String v : st.viewers) {
                    CompoundTag n = new CompoundTag();
                    n.putString("name", store.name(v));
                    names.add(n);
                }
                t.put("viewers", names);
            }
            list.add(t);
        }
        CompoundTag tag = new CompoundTag();
        tag.putString("uuid", owner);
        tag.putString("name", store.name(owner));
        tag.put("items", list);
        send(player, "story_items", tag);
    }

    private static void sendPost(SocialStore store, ServerPlayer player, Post post) {
        String me = player.getStringUUID();
        CompoundTag tag = new CompoundTag();
        tag.put("post", postTag(store, post, me));
        ListTag comments = new ListTag();
        for (Comment c : post.comments) {
            CompoundTag t = new CompoundTag();
            t.putLong("id", c.id);
            t.putString("author", c.author);
            t.putString("authorName", store.name(c.author));
            t.putString("text", c.text);
            t.putLong("time", c.time);
            comments.add(t);
        }
        tag.put("comments", comments);
        tag.putBoolean("canModerate", isOp(player));
        send(player, "post", tag);
    }

    private static void createPost(SocialStore store, ServerPlayer player, CompoundTag args) {
        String photoId = args.getString("photo");
        PhotoMeta photo = store.photo(photoId);
        if (photo == null || !photo.owner.equals(player.getStringUUID())) {
            toast(player, "Essa foto não é sua.");
            return;
        }
        if (limited(player)) {
            return;
        }
        String caption = clean(args.getString("caption"), MAX_CAPTION);
        Post post = store.createPost(photoId, player.getStringUUID(), caption);
        sendPost(store, player, post);
        sendFeed(store, player);
    }

    private static void deletePost(SocialStore store, ServerPlayer player, String id) {
        Post post = store.post(id);
        if (post == null) {
            return;
        }
        if (!post.author.equals(player.getStringUUID()) && !isOp(player)) {
            return;
        }
        store.deletePost(id);
        sendFeed(store, player);
    }

    private static void comment(SocialStore store, ServerPlayer player, CompoundTag args) {
        Post post = store.post(args.getString("id"));
        String text = clean(args.getString("text"), MAX_TEXT);
        if (post == null || text.isEmpty() || limited(player)) {
            return;
        }
        store.addComment(post, player.getStringUUID(), text);
        sendPost(store, player, post);
    }

    private static void sendProfile(SocialStore store, ServerPlayer player, String uuid) {
        if (!SocialStore.validId(uuid)) {
            return;
        }
        List<Post> posts = store.postsOf(uuid);
        int likes = 0;
        for (Post p : posts) {
            likes += p.likes.size();
        }
        CompoundTag tag = new CompoundTag();
        tag.putString("uuid", uuid);
        tag.putString("name", store.name(uuid));
        tag.putInt("likes", likes);
        tag.put("posts", postList(store, posts, player.getStringUUID()));
        send(player, "profile", tag);
    }

    // ---- Chat geral -------------------------------------------------------------------------------

    private static CompoundTag chatTag(SocialStore store, ChatMsg m) {
        CompoundTag t = new CompoundTag();
        t.putString("from", m.from);
        t.putString("fromName", store.name(m.from));
        t.putString("text", m.text);
        t.putLong("time", m.time);
        return t;
    }

    private static void sendChat(SocialStore store, ServerPlayer player) {
        ListTag list = new ListTag();
        for (ChatMsg m : store.chat()) {
            list.add(chatTag(store, m));
        }
        CompoundTag tag = new CompoundTag();
        tag.put("msgs", list);
        send(player, "chat", tag);
    }

    private static void chatSend(SocialStore store, ServerPlayer player, String raw) {
        String text = clean(raw, MAX_TEXT);
        if (text.isEmpty() || limited(player)) {
            return;
        }
        ChatMsg msg = store.addChat(player.getStringUUID(), text);
        CompoundTag tag = chatTag(store, msg);
        for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
            send(other, "chat_msg", tag.copy());
        }
    }

    // ---- Mensagens diretas ------------------------------------------------------------------------

    private static CompoundTag dmTag(SocialStore store, Dm m) {
        CompoundTag t = new CompoundTag();
        t.putString("from", m.from);
        t.putString("fromName", store.name(m.from));
        t.putString("to", m.to);
        t.putString("text", m.text);
        t.putLong("time", m.time);
        return t;
    }

    private static void sendConversations(SocialStore store, ServerPlayer player) {
        String me = player.getStringUUID();
        record Conv(String uuid, Dm last, int unread) {
        }
        List<Conv> convs = new ArrayList<>();
        for (String other : store.conversationPartners(me)) {
            List<Dm> history = store.dmHistory(me, other);
            if (!history.isEmpty()) {
                convs.add(new Conv(other, history.get(history.size() - 1), store.unread(me, other)));
            }
        }
        convs.sort(Comparator.comparingLong((Conv c) -> c.last().time).reversed());

        ListTag list = new ListTag();
        for (Conv c : convs) {
            CompoundTag t = new CompoundTag();
            t.putString("uuid", c.uuid());
            t.putString("name", store.name(c.uuid()));
            t.putString("last", c.last().text);
            t.putBoolean("mine", c.last().from.equals(me));
            t.putLong("time", c.last().time);
            t.putInt("unread", c.unread());
            list.add(t);
        }
        ListTag online = new ListTag();
        for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
            if (other != player) {
                CompoundTag t = new CompoundTag();
                t.putString("uuid", other.getStringUUID());
                t.putString("name", other.getGameProfile().getName());
                online.add(t);
            }
        }
        CompoundTag tag = new CompoundTag();
        tag.put("convs", list);
        tag.put("online", online);
        send(player, "dms", tag);
    }

    private static void openDm(SocialStore store, ServerPlayer player, String other) {
        if (!SocialStore.validId(other)) {
            return;
        }
        String me = player.getStringUUID();
        ListTag list = new ListTag();
        for (Dm m : store.dmHistory(me, other)) {
            list.add(dmTag(store, m));
        }
        store.markRead(me, other);
        CompoundTag tag = new CompoundTag();
        tag.putString("uuid", other);
        tag.putString("name", store.name(other));
        tag.put("msgs", list);
        send(player, "dm", tag);
        CompoundTag unread = new CompoundTag();
        unread.putInt("n", store.unreadTotal(me));
        send(player, "unread", unread);
    }

    private static void sendDm(SocialStore store, ServerPlayer player, String to, String raw) {
        String me = player.getStringUUID();
        String text = clean(raw, MAX_TEXT);
        if (!SocialStore.validId(to) || to.equals(me) || text.isEmpty() || limited(player)) {
            return;
        }
        Dm dm = store.addDm(me, to, text);
        store.markRead(me, to);
        CompoundTag tag = dmTag(store, dm);
        send(player, "dm_msg", tag);
        ServerPlayer target = player.server.getPlayerList().getPlayer(UUID.fromString(to));
        if (target != null) {
            send(target, "dm_msg", tag.copy());
        }
    }
}
