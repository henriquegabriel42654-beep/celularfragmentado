package com.henriquegabriel.celular.server;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.henriquegabriel.celular.CelularConfig;
import com.henriquegabriel.celular.CelularMod;

import net.minecraft.server.MinecraftServer;

/**
 * Liga o Fragram a um canal do Discord com um bot: o chat geral e os posts vão para o canal, e o que escrevem no
 * canal aparece no chat do jogo. Tudo roda em threads próprias; nada daqui trava o servidor.
 */
public final class DiscordBridge {
    private static final String API = "https://discord.com/api/v10";
    private static final String GATEWAY = "wss://gateway.discord.gg/?v=10&encoding=json";
    /** GUILD_MESSAGES + MESSAGE_CONTENT. */
    private static final int INTENTS = (1 << 9) | (1 << 15);

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private static MinecraftServer server;
    private static ScheduledExecutorService scheduler;
    private static ScheduledFuture<?> heartbeat;
    private static WebSocket socket;
    private static volatile boolean running;
    private static volatile long sequence = -1;
    private static String token = "";
    private static String channel = "";
    private static boolean mirrorLogins;

    private DiscordBridge() {
    }

    static MinecraftServer server() {
        return server;
    }

    public static boolean enabled() {
        return running;
    }

    public static void start(MinecraftServer minecraft) {
        token = CelularConfig.DISCORD_TOKEN.get().trim();
        channel = CelularConfig.DISCORD_CANAL.get().trim();
        mirrorLogins = CelularConfig.DISCORD_AVISAR_ENTRADA.get();
        if (token.isEmpty() || channel.isEmpty()) {
            return;
        }
        server = minecraft;
        running = true;
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "celular-discord");
            t.setDaemon(true);
            return t;
        });
        scheduler.execute(DiscordBridge::connect);
        CelularMod.LOGGER.info("Ponte com o Discord ligada.");
    }

    public static void stop() {
        running = false;
        if (socket != null) {
            try {
                socket.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
            } catch (RuntimeException ignored) {
            }
            socket = null;
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
        server = null;
    }

    // ---- Do jogo para o Discord -------------------------------------------------------------------

    public static void sendText(String text) {
        if (!running) {
            return;
        }
        post(payload(text), null, null);
    }

    public static void sendLogin(String player, boolean joined) {
        if (running && mirrorLogins) {
            sendText("*" + player + (joined ? " entrou no servidor*" : " saiu do servidor*"));
        }
    }

    public static void sendPhoto(String text, byte[] image) {
        if (!running) {
            return;
        }
        boolean video = image.length > 8 && image[4] == 'f' && image[5] == 't';
        boolean png = image.length > 3 && (image[1] == 'P');
        post(payload(text), image, video ? "video.mp4" : png ? "foto.png" : "foto.jpg");
    }

    private static String payload(String text) {
        JsonObject o = new JsonObject();
        o.addProperty("content", text.length() > 1900 ? text.substring(0, 1900) : text);
        JsonObject mentions = new JsonObject();
        mentions.add("parse", new com.google.gson.JsonArray());
        o.add("allowed_mentions", mentions);
        return o.toString();
    }

    private static void post(String json, byte[] file, String fileName) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(API + "/channels/" + channel + "/messages"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bot " + token)
                    .header("User-Agent", "DiscordBot (celularfragmentado, 1.0)");
            HttpRequest request;
            if (file == null) {
                request = b.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8)).build();
            } else {
                String boundary = "----celular" + UUID.randomUUID().toString().replace("-", "");
                ByteArrayOutputStream out = new ByteArrayOutputStream(file.length + 512);
                String head1 = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"payload_json\"\r\n"
                        + "Content-Type: application/json\r\n\r\n" + json + "\r\n";
                String head2 = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"files[0]\"; filename=\""
                        + fileName + "\"\r\nContent-Type: application/octet-stream\r\n\r\n";
                out.writeBytes(head1.getBytes(StandardCharsets.UTF_8));
                out.writeBytes(head2.getBytes(StandardCharsets.UTF_8));
                out.writeBytes(file);
                out.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
                request = b.header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
            }
            HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
                if (r.statusCode() >= 300) {
                    CelularMod.LOGGER.warn("Discord recusou a mensagem ({}): {}", r.statusCode(), r.body());
                }
            }).exceptionally(e -> {
                CelularMod.LOGGER.warn("Falha ao falar com o Discord: {}", e.toString());
                return null;
            });
        } catch (RuntimeException e) {
            CelularMod.LOGGER.warn("Falha ao montar a mensagem do Discord", e);
        }
    }

    // ---- Do Discord para o jogo (gateway) ---------------------------------------------------------

    private static void connect() {
        if (!running) {
            return;
        }
        sequence = -1;
        HTTP.newWebSocketBuilder().buildAsync(URI.create(GATEWAY), new Listener()).whenComplete((ws, error) -> {
            if (error != null) {
                CelularMod.LOGGER.warn("Não consegui conectar ao Discord: {}", error.toString());
                reconnect();
            } else {
                socket = ws;
            }
        });
    }

    private static void reconnect() {
        if (heartbeat != null) {
            heartbeat.cancel(false);
        }
        if (running && scheduler != null && !scheduler.isShutdown()) {
            scheduler.schedule(DiscordBridge::connect, 15, TimeUnit.SECONDS);
        }
    }

    private static final class Listener implements WebSocket.Listener {
        private final StringBuilder buffer = new StringBuilder();

        @Override
        public void onOpen(WebSocket ws) {
            ws.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                String text = buffer.toString();
                buffer.setLength(0);
                try {
                    handle(ws, JsonParser.parseString(text).getAsJsonObject());
                } catch (RuntimeException e) {
                    CelularMod.LOGGER.debug("Mensagem estranha do Discord", e);
                }
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
            CelularMod.LOGGER.info("Conexão com o Discord fechada ({}). Tentando de novo.", statusCode);
            reconnect();
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            CelularMod.LOGGER.warn("Erro na conexão com o Discord: {}", error.toString());
            reconnect();
        }
    }

    private static void handle(WebSocket ws, JsonObject msg) {
        int op = msg.get("op").getAsInt();
        if (msg.has("s") && !msg.get("s").isJsonNull()) {
            sequence = msg.get("s").getAsLong();
        }
        switch (op) {
            case 10 -> {
                long interval = msg.getAsJsonObject("d").get("heartbeat_interval").getAsLong();
                if (heartbeat != null) {
                    heartbeat.cancel(false);
                }
                heartbeat = scheduler.scheduleAtFixedRate(() -> beat(ws), interval / 2, interval,
                        TimeUnit.MILLISECONDS);
                JsonObject props = new JsonObject();
                props.addProperty("os", "linux");
                props.addProperty("browser", "celularfragmentado");
                props.addProperty("device", "celularfragmentado");
                JsonObject d = new JsonObject();
                d.addProperty("token", token);
                d.addProperty("intents", INTENTS);
                d.add("properties", props);
                JsonObject identify = new JsonObject();
                identify.addProperty("op", 2);
                identify.add("d", d);
                ws.sendText(identify.toString(), true);
            }
            case 1 -> beat(ws);
            case 7, 9 -> ws.sendClose(WebSocket.NORMAL_CLOSURE, "reconnect");
            case 0 -> {
                String type = msg.get("t").isJsonNull() ? "" : msg.get("t").getAsString();
                if (type.equals("READY")) {
                    CelularMod.LOGGER.info("Bot do Discord conectado.");
                } else if (type.equals("MESSAGE_CREATE")) {
                    onMessage(msg.getAsJsonObject("d"));
                }
            }
            default -> {
            }
        }
    }

    private static void beat(WebSocket ws) {
        JsonObject o = new JsonObject();
        o.addProperty("op", 1);
        if (sequence >= 0) {
            o.addProperty("d", sequence);
        } else {
            o.add("d", com.google.gson.JsonNull.INSTANCE);
        }
        ws.sendText(o.toString(), true);
    }

    private static void onMessage(JsonObject d) {
        if (!channel.equals(d.get("channel_id").getAsString())) {
            return;
        }
        JsonObject author = d.getAsJsonObject("author");
        if (author.has("bot") && author.get("bot").getAsBoolean()) {
            return;
        }
        String id = author.get("id").getAsString();
        String name = author.get("username").getAsString();
        if (author.has("global_name") && !author.get("global_name").isJsonNull()) {
            name = author.get("global_name").getAsString();
        }
        if (d.has("member") && d.get("member").isJsonObject()) {
            JsonObject member = d.getAsJsonObject("member");
            if (member.has("nick") && !member.get("nick").isJsonNull()) {
                name = member.get("nick").getAsString();
            }
        }
        String content = d.has("content") ? d.get("content").getAsString() : "";
        if (d.has("attachments") && d.getAsJsonArray("attachments").size() > 0) {
            content = (content + " [anexo]").strip();
        }
        if (content.isEmpty()) {
            return;
        }
        final String fname = name;
        final String text = content;
        MinecraftServer s = server;
        if (s != null) {
            s.execute(() -> SocialServer.fromDiscord(id, fname, text));
        }
    }
}
