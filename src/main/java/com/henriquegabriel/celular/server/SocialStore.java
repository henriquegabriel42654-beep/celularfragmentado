package com.henriquegabriel.celular.server;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.henriquegabriel.celular.CelularConfig;
import com.henriquegabriel.celular.CelularMod;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Tudo que a rede social guarda no mundo: metadados em JSON ({@code celularfragmentado/dados.json}) e as fotos como
 * arquivos em {@code celularfragmentado/fotos/<id>.img}. Só existe no servidor.
 */
public final class SocialStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MAX_CHAT = 100;
    private static final int MAX_DM_PER_PAIR = 200;
    private static final int MAX_COMMENTS = 100;

    private static SocialStore instance;

    // ---- Modelos (campos públicos para o Gson) ----------------------------------------------------

    public static class PhotoMeta {
        public String id;
        public String owner;
        public long time;
    }

    public static class Comment {
        public long id;
        public String author;
        public String text;
        public long time;
    }

    public static class Post {
        public String id;
        public String photo;
        public String author;
        public String caption;
        public long time;
        public List<String> likes = new ArrayList<>();
        public List<Comment> comments = new ArrayList<>();
    }

    public static class ChatMsg {
        public String from;
        public String text;
        public long time;
    }

    public static class Dm {
        public String from;
        public String to;
        public String text;
        public long time;
    }

    public static class Story {
        public String id;
        public String photo;
        public String owner;
        public long time;
        public List<String> viewers = new ArrayList<>();
    }

    public static final long STORY_LIFETIME_MS = 24L * 60 * 60 * 1000;

    public static class Data {
        public List<Story> stories = new ArrayList<>();
        public List<PhotoMeta> photos = new ArrayList<>();
        public List<Post> posts = new ArrayList<>();
        public List<ChatMsg> chat = new ArrayList<>();
        public Map<String, List<Dm>> dms = new HashMap<>();
        /** "leitor|outro" -> hora da última leitura. */
        public Map<String, Long> lastRead = new HashMap<>();
        /** uuid -> último nome conhecido. */
        public Map<String, String> names = new HashMap<>();
        public long nextCommentId = 1;
    }

    private final Path root;
    private final Path photoDir;
    private Data data = new Data();
    private boolean dirty;

    private SocialStore(Path root) {
        this.root = root;
        this.photoDir = root.resolve("fotos");
    }

    public static SocialStore get() {
        return instance;
    }

    public static void start(MinecraftServer server) {
        instance = new SocialStore(server.getWorldPath(LevelResource.ROOT).resolve("celularfragmentado"));
        instance.load();
    }

    public static void stop() {
        if (instance != null) {
            instance.saveIfDirty();
            instance = null;
        }
    }

    // ---- Arquivo ----------------------------------------------------------------------------------

    private void load() {
        try {
            Files.createDirectories(photoDir);
            Path file = root.resolve("dados.json");
            if (Files.exists(file)) {
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    Data loaded = GSON.fromJson(reader, Data.class);
                    if (loaded != null) {
                        data = loaded;
                        if (data.stories == null) {
                            data.stories = new ArrayList<>();
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            CelularMod.LOGGER.error("Não consegui ler os dados do celular; começando vazio.", e);
            data = new Data();
        }
        // Garante que nenhum campo veio nulo de um arquivo antigo.
        if (data.photos == null) data.photos = new ArrayList<>();
        if (data.posts == null) data.posts = new ArrayList<>();
        if (data.chat == null) data.chat = new ArrayList<>();
        if (data.dms == null) data.dms = new HashMap<>();
        if (data.lastRead == null) data.lastRead = new HashMap<>();
        if (data.names == null) data.names = new HashMap<>();
    }

    public void saveIfDirty() {
        if (!dirty) {
            return;
        }
        dirty = false;
        try {
            Files.createDirectories(root);
            Path tmp = root.resolve("dados.json.tmp");
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
            Files.move(tmp, root.resolve("dados.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            dirty = true;
            CelularMod.LOGGER.error("Não consegui salvar os dados do celular.", e);
        }
    }

    private void touch() {
        dirty = true;
    }

    // ---- Nomes ------------------------------------------------------------------------------------

    public void learnName(String uuid, String name) {
        if (!name.equals(data.names.put(uuid, name))) {
            touch();
        }
    }

    public String name(String uuid) {
        return data.names.getOrDefault(uuid, "Jogador");
    }

    // ---- Fotos ------------------------------------------------------------------------------------

    /** Só aceita ids no formato UUID, para ninguém sair da pasta de fotos. */
    public static boolean validId(String id) {
        if (id == null || id.length() != 36) {
            return false;
        }
        try {
            return UUID.fromString(id).toString().equals(id);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public int photoCount(String owner) {
        int n = 0;
        for (PhotoMeta p : data.photos) {
            if (p.owner.equals(owner)) {
                n++;
            }
        }
        return n;
    }

    public PhotoMeta photo(String id) {
        for (PhotoMeta p : data.photos) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }

    public List<PhotoMeta> photosOf(String owner) {
        List<PhotoMeta> out = new ArrayList<>();
        for (PhotoMeta p : data.photos) {
            if (p.owner.equals(owner)) {
                out.add(p);
            }
        }
        out.sort(Comparator.comparingLong((PhotoMeta p) -> p.time).reversed());
        return out;
    }

    public boolean addPhoto(String id, String owner, byte[] bytes) {
        try {
            Files.createDirectories(photoDir);
            Files.write(photoDir.resolve(id + ".img"), bytes);
        } catch (IOException e) {
            CelularMod.LOGGER.error("Não consegui gravar a foto {}", id, e);
            return false;
        }
        PhotoMeta meta = new PhotoMeta();
        meta.id = id;
        meta.owner = owner;
        meta.time = System.currentTimeMillis();
        data.photos.add(meta);
        touch();
        return true;
    }

    public byte[] readPhoto(String id) {
        if (!validId(id) || photo(id) == null) {
            return null;
        }
        try {
            return Files.readAllBytes(photoDir.resolve(id + ".img"));
        } catch (IOException e) {
            return null;
        }
    }

    /** Apaga a foto e os posts que a usam. */
    public void deletePhoto(String id) {
        data.photos.removeIf(p -> p.id.equals(id));
        data.posts.removeIf(p -> p.photo.equals(id));
        data.stories.removeIf(st -> st.photo.equals(id));
        try {
            Files.deleteIfExists(photoDir.resolve(id + ".img"));
        } catch (IOException e) {
            CelularMod.LOGGER.warn("Não consegui apagar o arquivo da foto {}", id, e);
        }
        touch();
    }

    // ---- Stories -----------------------------------------------------------------------------------

    /** Tira os stories com mais de 24 horas. */
    public void expireStories() {
        if (data.stories.removeIf(st -> System.currentTimeMillis() - st.time > STORY_LIFETIME_MS)) {
            touch();
        }
    }

    public List<Story> stories() {
        expireStories();
        List<Story> out = new ArrayList<>(data.stories);
        out.sort(Comparator.comparingLong((Story st) -> st.time));
        return out;
    }

    public Story story(String id) {
        for (Story st : data.stories) {
            if (st.id.equals(id)) {
                return st;
            }
        }
        return null;
    }

    public Story addStory(String photo, String owner) {
        expireStories();
        Story st = new Story();
        st.id = UUID.randomUUID().toString();
        st.photo = photo;
        st.owner = owner;
        st.time = System.currentTimeMillis();
        data.stories.add(st);
        touch();
        return st;
    }

    public void deleteStory(String id) {
        data.stories.removeIf(st -> st.id.equals(id));
        touch();
    }

    public void markViewed(Story st, String viewer) {
        if (!st.owner.equals(viewer) && !st.viewers.contains(viewer)) {
            st.viewers.add(viewer);
            touch();
        }
    }

    // ---- Posts ------------------------------------------------------------------------------------

    public Post post(String id) {
        for (Post p : data.posts) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }

    public List<Post> feed(int limit) {
        List<Post> sorted = new ArrayList<>(data.posts);
        sorted.sort(Comparator.comparingLong((Post p) -> p.time).reversed());
        return sorted.size() > limit ? new ArrayList<>(sorted.subList(0, limit)) : sorted;
    }

    public List<Post> postsOf(String author) {
        List<Post> out = new ArrayList<>();
        for (Post p : data.posts) {
            if (p.author.equals(author)) {
                out.add(p);
            }
        }
        out.sort(Comparator.comparingLong((Post p) -> p.time).reversed());
        return out;
    }

    public Post createPost(String photo, String author, String caption) {
        Post post = new Post();
        post.id = UUID.randomUUID().toString();
        post.photo = photo;
        post.author = author;
        post.caption = caption;
        post.time = System.currentTimeMillis();
        data.posts.add(post);
        int max = CelularConfig.MAX_POSTS_GUARDADOS.get();
        while (data.posts.size() > max) {
            Post oldest = data.posts.stream().min(Comparator.comparingLong(p -> p.time)).orElse(null);
            if (oldest == null) {
                break;
            }
            data.posts.remove(oldest);
        }
        touch();
        return post;
    }

    public void deletePost(String id) {
        data.posts.removeIf(p -> p.id.equals(id));
        touch();
    }

    /** Curte ou tira a curtida. Devolve true se agora está curtido. */
    public boolean toggleLike(Post post, String player) {
        touch();
        if (post.likes.remove(player)) {
            return false;
        }
        post.likes.add(player);
        return true;
    }

    public Comment addComment(Post post, String author, String text) {
        Comment c = new Comment();
        c.id = data.nextCommentId++;
        c.author = author;
        c.text = text;
        c.time = System.currentTimeMillis();
        post.comments.add(c);
        while (post.comments.size() > MAX_COMMENTS) {
            post.comments.remove(0);
        }
        touch();
        return c;
    }

    public boolean deleteComment(Post post, long commentId, String requester, boolean op) {
        for (Comment c : post.comments) {
            if (c.id == commentId && (op || c.author.equals(requester))) {
                post.comments.remove(c);
                touch();
                return true;
            }
        }
        return false;
    }

    // ---- Chat geral -------------------------------------------------------------------------------

    public List<ChatMsg> chat() {
        return data.chat;
    }

    public ChatMsg addChat(String from, String text) {
        ChatMsg m = new ChatMsg();
        m.from = from;
        m.text = text;
        m.time = System.currentTimeMillis();
        data.chat.add(m);
        while (data.chat.size() > MAX_CHAT) {
            data.chat.remove(0);
        }
        touch();
        return m;
    }

    public void clearChat() {
        data.chat.clear();
        touch();
    }

    // ---- Mensagens diretas ------------------------------------------------------------------------

    private static String pairKey(String a, String b) {
        return a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a;
    }

    public List<Dm> dmHistory(String a, String b) {
        return data.dms.getOrDefault(pairKey(a, b), List.of());
    }

    public Dm addDm(String from, String to, String text) {
        Dm m = new Dm();
        m.from = from;
        m.to = to;
        m.text = text;
        m.time = System.currentTimeMillis();
        List<Dm> list = data.dms.computeIfAbsent(pairKey(from, to), k -> new ArrayList<>());
        list.add(m);
        while (list.size() > MAX_DM_PER_PAIR) {
            list.remove(0);
        }
        touch();
        return m;
    }

    public void markRead(String reader, String other) {
        data.lastRead.put(reader + "|" + other, System.currentTimeMillis());
        touch();
    }

    private int unreadFrom(String reader, String other) {
        long last = data.lastRead.getOrDefault(reader + "|" + other, 0L);
        int n = 0;
        for (Dm m : dmHistory(reader, other)) {
            if (m.from.equals(other) && m.time > last) {
                n++;
            }
        }
        return n;
    }

    public int unreadTotal(String reader) {
        int n = 0;
        for (String other : conversationPartners(reader)) {
            n += unreadFrom(reader, other);
        }
        return n;
    }

    public int unread(String reader, String other) {
        return unreadFrom(reader, other);
    }

    public Set<String> conversationPartners(String player) {
        Set<String> out = new HashSet<>();
        for (Map.Entry<String, List<Dm>> e : data.dms.entrySet()) {
            String[] parts = e.getKey().split("\\|");
            if (parts.length != 2) {
                continue;
            }
            if (parts[0].equals(player)) {
                out.add(parts[1]);
            } else if (parts[1].equals(player)) {
                out.add(parts[0]);
            }
        }
        return out;
    }

    // ---- Moderação --------------------------------------------------------------------------------

    /** Apaga tudo de um jogador: fotos, posts, comentários e curtidas. */
    public int purgePlayer(String uuid) {
        int removed = 0;
        for (PhotoMeta p : new ArrayList<>(data.photos)) {
            if (p.owner.equals(uuid)) {
                deletePhoto(p.id);
                removed++;
            }
        }
        int before = data.posts.size();
        data.posts.removeIf(p -> p.author.equals(uuid));
        removed += before - data.posts.size();
        for (Post p : data.posts) {
            p.comments.removeIf(c -> c.author.equals(uuid));
            p.likes.remove(uuid);
        }
        data.chat.removeIf(m -> m.from.equals(uuid));
        touch();
        return removed;
    }
}
