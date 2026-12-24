package com.henriquegabriel.celular.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.henriquegabriel.celular.net.SocialAction;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** O que o cliente sabe da rede social, preenchido pelas respostas do servidor. Só roda no cliente. */
public final class ClientSocial {
    public record Post(String id, String photo, String author, String authorName, String caption, long time,
            int likes, boolean liked, int comments) {
    }

    public record Comment(long id, String author, String authorName, String text, long time) {
    }

    public record Msg(String from, String fromName, String to, String text, long time) {
    }

    public record Conv(String uuid, String name, String last, boolean mine, long time, int unread) {
    }

    public record Person(String uuid, String name) {
    }

    public record PhotoRef(String id, long time) {
    }

    public record StoryGroup(String uuid, String name, int count, long time, boolean seen) {
    }

    public record StoryItem(String id, String photo, long time, int views, List<String> viewers) {
    }

    public record Profile(String uuid, String name, int likes, List<Post> posts) {
    }

    // Null = o servidor ainda não respondeu.
    public static List<Post> feed;
    public static Post currentPost;
    public static List<Comment> currentComments = List.of();
    public static boolean canModerate;
    public static Profile profile;
    public static List<PhotoRef> photos;
    public static int maxPhotos = 40;
    public static List<Msg> chat;
    public static List<Conv> convs;
    public static List<Person> online = List.of();
    public static String dmWith;
    public static String dmName = "";
    public static List<Msg> dmMsgs;
    public static int unread;
    public static List<StoryGroup> storyGroups = List.of();
    public static List<StoryItem> storyItems;
    public static String storyOwner = "";
    public static String storyOwnerName = "";
    /** Sobe quando a lista de stories de um jogador chega, para o visualizador abrir. */
    public static int storyVersion;
    /** Sobe a cada mensagem nova, para as telas rolarem até o fim. */
    public static int chatVersion;
    public static int dmVersion;

    private ClientSocial() {
    }

    public static void send(String action) {
        PacketDistributor.sendToServer(new SocialAction(action));
    }

    public static void send(String action, CompoundTag args) {
        PacketDistributor.sendToServer(new SocialAction(action, args));
    }

    public static void send(String action, String key, String value) {
        CompoundTag args = new CompoundTag();
        args.putString(key, value);
        send(action, args);
    }

    public static String myId() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? "" : mc.player.getStringUUID();
    }

    public static void actionBar(String message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal(message), true);
        }
    }

    public static void handle(String kind, CompoundTag tag) {
        switch (kind) {
            case "toast" -> actionBar(tag.getString("msg"));
            case "photo_result" -> CameraMode.onUploadResult(tag.getString("id"), tag.getBoolean("ok"),
                    tag.getString("msg"));
            case "photo_chunk" -> PhotoCache.onChunk(tag);
            case "photo_missing" -> PhotoCache.onMissing(tag.getString("id"));
            case "photos" -> onPhotos(tag);
            case "feed" -> feed = readPosts(tag.getList("posts", Tag.TAG_COMPOUND));
            case "post" -> onPost(tag);
            case "profile" -> profile = new Profile(tag.getString("uuid"), tag.getString("name"),
                    tag.getInt("likes"), readPosts(tag.getList("posts", Tag.TAG_COMPOUND)));
            case "chat" -> {
                chat = readMsgs(tag.getList("msgs", Tag.TAG_COMPOUND));
                chatVersion++;
            }
            case "chat_msg" -> {
                if (chat == null) {
                    chat = new ArrayList<>();
                }
                List<Msg> list = new ArrayList<>(chat);
                list.add(readMsg(tag));
                while (list.size() > 100) {
                    list.remove(0);
                }
                chat = list;
                chatVersion++;
            }
            case "dms" -> {
                List<Conv> list = new ArrayList<>();
                for (Tag t : tag.getList("convs", Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) t;
                    list.add(new Conv(c.getString("uuid"), c.getString("name"), c.getString("last"),
                            c.getBoolean("mine"), c.getLong("time"), c.getInt("unread")));
                }
                convs = list;
                List<Person> people = new ArrayList<>();
                for (Tag t : tag.getList("online", Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) t;
                    people.add(new Person(c.getString("uuid"), c.getString("name")));
                }
                online = people;
            }
            case "dm" -> {
                dmWith = tag.getString("uuid");
                dmName = tag.getString("name");
                dmMsgs = readMsgs(tag.getList("msgs", Tag.TAG_COMPOUND));
                dmVersion++;
            }
            case "dm_msg" -> onDmMessage(readMsg(tag));
            case "unread" -> unread = tag.getInt("n");
            case "stories" -> {
                List<StoryGroup> list = new ArrayList<>();
                for (Tag t : tag.getList("groups", Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) t;
                    list.add(new StoryGroup(c.getString("uuid"), c.getString("name"), c.getInt("count"),
                            c.getLong("time"), c.getBoolean("seen")));
                }
                storyGroups = list;
            }
            case "story_items" -> {
                List<StoryItem> list = new ArrayList<>();
                for (Tag t : tag.getList("items", Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) t;
                    List<String> viewers = new ArrayList<>();
                    for (Tag v : c.getList("viewers", Tag.TAG_COMPOUND)) {
                        viewers.add(((CompoundTag) v).getString("name"));
                    }
                    list.add(new StoryItem(c.getString("id"), c.getString("photo"), c.getLong("time"),
                            c.getInt("views"), viewers));
                }
                storyOwner = tag.getString("uuid");
                storyOwnerName = tag.getString("name");
                storyItems = list;
                storyVersion++;
            }
            case "call" -> CallClient.onState(tag);
            case "vframe" -> CallClient.onFrame(tag.getByteArray("d"));
            default -> {
            }
        }
    }

    private static void onPhotos(CompoundTag tag) {
        List<PhotoRef> list = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Tag t : tag.getList("photos", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            list.add(new PhotoRef(c.getString("id"), c.getLong("time")));
            ids.add(c.getString("id"));
        }
        if (photos != null) {
            for (PhotoRef old : photos) {
                if (!ids.contains(old.id())) {
                    PhotoCache.forget(old.id());
                }
            }
        }
        photos = list;
        maxPhotos = tag.getInt("max");
    }

    private static void onPost(CompoundTag tag) {
        Post post = readPost(tag.getCompound("post"));
        currentPost = post;
        List<Comment> comments = new ArrayList<>();
        for (Tag t : tag.getList("comments", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            comments.add(new Comment(c.getLong("id"), c.getString("author"), c.getString("authorName"),
                    c.getString("text"), c.getLong("time")));
        }
        currentComments = comments;
        canModerate = tag.getBoolean("canModerate");
        // Mantém a lista do feed em dia com as curtidas e comentários.
        if (feed != null) {
            List<Post> updated = new ArrayList<>(feed.size());
            for (Post p : feed) {
                updated.add(p.id().equals(post.id()) ? post : p);
            }
            feed = updated;
        }
    }

    private static void onDmMessage(Msg msg) {
        String me = myId();
        String other = msg.from().equals(me) ? msg.to() : msg.from();
        if (other.equals(dmWith) && dmMsgs != null) {
            List<Msg> list = new ArrayList<>(dmMsgs);
            list.add(msg);
            dmMsgs = list;
            dmVersion++;
            if (!msg.from().equals(me)) {
                send("dm_read", "uuid", other);
            }
        } else if (!msg.from().equals(me)) {
            unread++;
            actionBar("Mensagem de " + msg.fromName() + " no Fragram");
        }
    }

    private static List<Post> readPosts(ListTag list) {
        List<Post> out = new ArrayList<>();
        for (Tag t : list) {
            out.add(readPost((CompoundTag) t));
        }
        return out;
    }

    private static Post readPost(CompoundTag c) {
        return new Post(c.getString("id"), c.getString("photo"), c.getString("author"), c.getString("authorName"),
                c.getString("caption"), c.getLong("time"), c.getInt("likes"), c.getBoolean("liked"),
                c.getInt("comments"));
    }

    private static List<Msg> readMsgs(ListTag list) {
        List<Msg> out = new ArrayList<>();
        for (Tag t : list) {
            out.add(readMsg((CompoundTag) t));
        }
        return out;
    }

    private static Msg readMsg(CompoundTag c) {
        return new Msg(c.getString("from"), c.getString("fromName"), c.getString("to"), c.getString("text"),
                c.getLong("time"));
    }
}
