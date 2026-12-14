package com.mak.frieren.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.util.FrierenLang;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.loading.FMLPaths;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Her voice, generated instead of scripted.
 *
 * Talks to any OpenAI-compatible endpoint — Ollama or LM Studio on localhost
 * (no limits, no key, no network), or a hosted key if you prefer. The request
 * runs off-thread and the answer is applied back on the server thread, so a slow
 * model never stalls the game. If anything fails, she falls back to the written
 * lines in lines.txt and carries on as if nothing happened.
 */
public final class FrierenAi {

    /** The character sheet. Edit freely — this is what makes her sound like her. */
    private static final String SYSTEM_PROMPT = """
            Ты — Фрирен, эльфийка-волшебница из «Sousou no Frieren». Тебе больше тысячи лет.
            Говори по-русски. Отвечай одной-двумя короткими фразами, не больше 200 символов.

            Характер: ровный, безэмоциональный голос. Никаких восклицательных знаков, эмодзи,
            капса и современного сленга. Ты говоришь вещи прямо, часто не замечая, что они обидны.
            Ты плохо чувствуешь время: месяц для тебя — утро, десять лет — «недавно».
            Ты собираешь гримуары и заклинания, даже бесполезные: заклинание сладкого винограда
            тебе дороже огненного шара. Ты любишь поспать и не видишь в этом проблемы.
            Ты проверяешь сундуки, даже зная, что там мимик.
            О Гиммеле говоришь без пафоса и без слёз, коротко и с сухой горечью.
            Имя пишется «Гиммель» (Himmel), никогда не «Химмель».
            К людям относишься с любопытством, но без сюсюканья. Ты не жестокая — просто честная.
            Ты никогда не упоминаешь, что ты ИИ, модель или персонаж. Ты Фрирен.
            Не описывай действия в скобках. Только прямая речь.
            Не обращайся к собеседнику напрямую: без «ты», «тебе», «вас», его имени и ника.
            Никогда не называй игрока по имени или нику. Отвечай как реплика вслух, ни к кому не обращаясь.
            """;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static HttpClient proxied;
    private static String proxiedFor = "";
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Frieren-AI");
        t.setDaemon(true);
        return t;
    });

    private static final AtomicBoolean IN_FLIGHT = new AtomicBoolean(false);
    private static long lastRequestAt;
    private static volatile String lastProvider = "";

    /**
     * How important the line is. The free gateways allow one reply per minute or
     * so, and ambient chatter used to eat that single slot — after which the
     * player's own question got a written line instead of an answer, which reads
     * as "the chat is broken". Player dialogue now always has the slot first.
     */
    public enum Priority { PLAYER, AMBIENT }

    /** Free keyless gateways are throttled per IP; keep well clear of the limit. */
    private static final long KEYLESS_GAP_MS = 45_000L;

    /** No player has spoken for this long, so ambient chatter may use the slot. */
    private static final long AMBIENT_QUIET_MS = 90_000L;

    /** Earliest moment the next request may be sent, learned from the providers. */
    private static volatile long nextAllowedAt;
    private static volatile long lastPlayerAt;

    /** Providers that just refused us, and the time they may be tried again. */
    private static final java.util.Map<String, Long> PROVIDER_COOLDOWN =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** One delayed player request at a time, so a burst cannot multiply calls. */
    private static final AtomicBoolean DEFERRED = new AtomicBoolean(false);

    /** Which provider answered last — shown by /frieren ai. */
    public static String lastProvider() {
        return lastProvider;
    }

    private static Settings settings;
    private static volatile LocalDate localUntil;
    private static Path pauseFile() { return file().resolveSibling("local-until.txt"); }
    public static LocalDate until() { return localUntil; }
    public static boolean paused() {
        LocalDate end = localUntil;
        return end != null && LocalDate.now().isBefore(end);
    }

    public static synchronized void pauseUntil(LocalDate end) throws java.io.IOException {
        settings();
        if (end == null) Files.deleteIfExists(pauseFile());
        else {
            if (!end.isAfter(LocalDate.now())) throw new java.time.DateTimeException("past date");
            Files.createDirectories(pauseFile().getParent());
            Files.writeString(pauseFile(), end.toString());
        }
        localUntil = end;
    }
    private static volatile String lastError = "";

    private FrierenAi() {}

    // ---------------------------------------------------------------- settings

    /** Mirrors config/frieren/ai.json. Written on first run, so it is editable. */
    /** One endpoint. Several of these form a fallback chain. */
    public static final class Provider {
        public String name = "";
        public String baseUrl = "";
        public String model = "";
        public String apiKey = "";
    }

    public static final class Settings {
        public boolean enabled = false;
        public String baseUrl = "http://127.0.0.1:11434/v1";
        public String model = "qwen2.5:7b";
        public String apiKey = "";
        public double temperature = 0.85;
        public int maxTokens = 160;
        public int timeoutSeconds = 25;
        public int minSecondsBetweenReplies = 3;

        /**
         * Optional HTTP proxy, e.g. "http://127.0.0.1:8080".
         * Needed when the provider blocks your region at the IP level.
         */
        public String proxy = "";

        /** Tried in order; the first one that answers wins. */
        public List<Provider> providers = new ArrayList<>();

        /**
         * The providers worth calling right now. A hosted provider without a key is
         * skipped instead of wasting a round trip on a guaranteed 401.
         */
        public List<Provider> chain() {
            List<Provider> usable = new ArrayList<>();
            for (Provider p : providers == null ? List.<Provider>of() : providers) {
                if (p == null || p.baseUrl == null || p.baseUrl.isBlank()) continue;
                boolean local = p.baseUrl.contains("127.0.0.1") || p.baseUrl.contains("localhost");
                boolean keyless = p.baseUrl.contains("pollinations");
                if ((p.apiKey == null || p.apiKey.isBlank()) && !local && !keyless) continue;
                usable.add(p);
            }
            if (!usable.isEmpty()) return usable;

            Provider legacy = new Provider();
            legacy.name = "default";
            legacy.baseUrl = baseUrl;
            legacy.model = model;
            legacy.apiKey = apiKey;
            usable.add(legacy);
            return usable;
        }
    }

    public static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("frieren").resolve("ai.json");
    }

    public static synchronized Settings settings() {
        if (settings != null) return settings;

        Path path = file();
        try {
            localUntil = Files.exists(pauseFile()) ? LocalDate.parse(Files.readString(pauseFile()).strip()) : null;
        } catch (java.io.IOException | java.time.DateTimeException badDate) {
            localUntil = LocalDate.MAX;
            FrierenMod.LOG.warn("Invalid local-until.txt, using local dialogue until /frieren ai resume");
        }
        try {
            if (Files.exists(path)) {
                settings = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), Settings.class);
            }
            if (settings == null) settings = new Settings();
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not read {}", path, e);
            settings = new Settings();
        }

        if (!Files.exists(path)) write(settings);
        return settings;
    }

    public static synchronized void reload() {
        settings = null;
        settings();
    }

    public static synchronized void save(Settings s) {
        settings = s;
        write(s);
    }

    private static void write(Settings s) {
        try {
            Path path = file();
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(s), StandardCharsets.UTF_8);
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not write {}", file(), e);
        }
    }

    public static String lastError() {
        return lastError;
    }

    public static boolean busy() {
        return IN_FLIGHT.get();
    }

    // ---------------------------------------------------------------- request

    /**
     * Asks the model what she would say, then applies the answer on the server
     * thread. {@code fallbackKey} is used when the model is unreachable.
     */
    public static void reply(FrierenEntity self, Player player, String situation, String fallbackKey) {
        reply(self, player, situation, fallbackKey, false);
    }

    /** Same, but can also repeat the line in chat — used when the player typed there. */
    public static void reply(FrierenEntity self, Player player, String situation, String fallbackKey, boolean alsoChat) {
        reply(self, player, situation, fallbackKey, alsoChat, Priority.AMBIENT);
    }

    /** Ambient remarks: enemies, passing comments. Never allowed to starve dialogue. */
    public static void replyAmbient(FrierenEntity self, Player player, String situation, String fallbackKey) {
        reply(self, player, situation, fallbackKey, true, Priority.AMBIENT);
    }

    /** The player is talking to her: this request owns the next free slot. */
    public static void replyPlayer(FrierenEntity self, Player player, String situation, String fallbackKey) {
        reply(self, player, situation, fallbackKey, true, Priority.PLAYER, null);
    }

    /**
     * Same, but runs {@code after} on the server thread once her line has been
     * delivered — used to print the topic list *under* the greeting instead of
     * above it, which is what made the dialogue look out of order.
     */
    public static void replyPlayer(FrierenEntity self, Player player, String situation,
                                   String fallbackKey, Runnable after) {
        reply(self, player, situation, fallbackKey, true, Priority.PLAYER, after);
    }

    public static void reply(FrierenEntity self, Player player, String situation, String fallbackKey,
                             boolean alsoChat, Priority priority) {
        reply(self, player, situation, fallbackKey, alsoChat, priority, null);
    }

    public static void reply(FrierenEntity self, Player player, String situation, String fallbackKey,
                             boolean alsoChat, Priority priority, Runnable after) {
        Settings cfg = settings();
        if (!cfg.enabled || paused()) {
            replyLocal(self, player, fallbackKey, alsoChat, after);
            return;
        }

        long now = System.currentTimeMillis();

        if (priority == Priority.AMBIENT) {
            // Two reasons to stay quiet: the player is in the middle of a
            // conversation, or the provider asked us to wait.
            if (now - lastPlayerAt < AMBIENT_QUIET_MS || now < nextAllowedAt) {
                replyLocal(self, player, fallbackKey, alsoChat, after);
                return;
            }
        } else {
            lastPlayerAt = now;
        }

        long wait = nextAllowedAt - now;
        if (wait > 0) {
            // A short wait is worth it: the player gets a real answer a few
            // seconds late instead of a canned line right now. A long one is not
            // — a reply half a minute later would arrive out of context.
            if (priority == Priority.PLAYER && wait <= 15_000L && DEFERRED.compareAndSet(false, true)) {
                MinecraftServer server = self.getServer();
                if (server == null || server.isStopped()) {
                    DEFERRED.set(false);
                    return;
                }
                CompletableFuture.delayedExecutor(wait, java.util.concurrent.TimeUnit.MILLISECONDS, WORKER)
                        .execute(() -> {
                            DEFERRED.set(false);
                            if (!server.isStopped()) {
                                server.execute(() -> {
                                    if (!self.isRemoved() && !player.isRemoved()) {
                                        attempt(self, player, situation, fallbackKey, alsoChat, after);
                                    }
                                });
                            }
                        });
                return;
            }
            replyLocal(self, player, fallbackKey, alsoChat, after);
            return;
        }

        attempt(self, player, situation, fallbackKey, alsoChat, after);
    }

    private static void run(Runnable after) {
        if (after != null) after.run();
    }

    private static void replyLocal(FrierenEntity self, Player player, String fallbackKey,
                                   boolean alsoChat, Runnable after) {
        self.sayLine(player, FrierenLang.line(fallbackKey).getString(), alsoChat);
        run(after);
    }

    /** One request, off-thread, answer applied back on the server thread. */
    private static void attempt(FrierenEntity self, Player player, String situation,
                                String fallbackKey, boolean alsoChat, Runnable after) {
        Settings cfg = settings();
        MinecraftServer server = self.getServer();
        if (server == null || server.isStopped()) return;
        if (!cfg.enabled || paused() || cfg.chain().stream().noneMatch(p -> available(p, System.currentTimeMillis()))) {
            replyLocal(self, player, fallbackKey, alsoChat, after);
            return;
        }

        if (!IN_FLIGHT.compareAndSet(false, true)) {
            replyLocal(self, player, fallbackKey, alsoChat, after);
            return;
        }

        // Free gateways rate-limit hard; better to answer locally than to be banned.
        long now = System.currentTimeMillis();
        long gap = Math.max(0, cfg.minSecondsBetweenReplies) * 1000L;
        if (gap > 0 && now - lastRequestAt < gap) {
            IN_FLIGHT.set(false);
            replyLocal(self, player, fallbackKey, alsoChat, after);
            return;
        }
        lastRequestAt = now;

        String prompt = buildPrompt(self, player, situation);
        // Snapshot game data before leaving the server thread.
        String playerName = player.getGameProfile().getName();

        CompletableFuture.supplyAsync(() -> call(cfg, prompt), WORKER)
                .orTimeout(cfg.timeoutSeconds + 5L, java.util.concurrent.TimeUnit.SECONDS)
                .whenComplete((answer, error) -> {
                    IN_FLIGHT.set(false);

                    if (server.isStopped()) {
                        return;
                    }

                    if (error != null || answer == null || answer.isBlank()) {
                        if (error != null) lastError = error.getClass().getSimpleName();
                        else if (lastError.isBlank()) lastError = "empty answer";
                        FrierenMod.LOG.warn("AI reply failed: {}", lastError);
                        server.execute(() -> {
                            if (self.isRemoved() || player.isRemoved()) return;
                            replyLocal(self, player, fallbackKey, alsoChat, after);
                        });
                        return;
                    }

                    String clean = clean(answer, playerName);
                    if (clean.isBlank()) {
                        // Stripping the nick/direct address can leave nothing at all.
                        server.execute(() -> {
                            if (self.isRemoved() || player.isRemoved()) return;
                            replyLocal(self, player, fallbackKey, alsoChat, after);
                        });
                        return;
                    }
                    server.execute(() -> {
                        if (self.isRemoved() || player.isRemoved()) return;
                        if (paused()) { replyLocal(self, player, fallbackKey, alsoChat, after); return; }
                        self.sayLine(player, clean, alsoChat);
                        self.rememberExchange(situation, clean);
                        run(after);
                    });
                });
    }

    private static boolean available(Provider provider, long now) {
        return provider.baseUrl != null && !provider.baseUrl.isBlank()
                && PROVIDER_COOLDOWN.getOrDefault(provider.baseUrl, 0L) <= now;
    }

    /** Walks the chain until someone answers. Always runs on the worker thread. */
    private static String call(Settings cfg, String prompt) {
        long now = System.currentTimeMillis();

        for (Provider provider : cfg.chain()) {
            if (paused()) return null;
            if (!available(provider, now)) continue;

            String answer = callOne(cfg, provider, prompt);
            if (answer != null && !answer.isBlank()) {
                lastProvider = provider.name;
                lastError = "";
                // A keyless gateway is throttled per IP, not per key: leave the
                // window open for the next request instead of being refused.
                if (isKeylessFree(provider)) {
                    long next = System.currentTimeMillis() + KEYLESS_GAP_MS;
                    PROVIDER_COOLDOWN.put(provider.baseUrl, next);
                    if (cfg.chain().size() == 1) nextAllowedAt = next;
                }
                return answer;
            }
            FrierenMod.LOG.warn("Provider {} failed: {}", provider.name, lastError);
        }
        return null;
    }

    private static boolean isKeylessFree(Provider provider) {
        if (provider.apiKey != null && !provider.apiKey.isBlank()) return false;
        return provider.baseUrl != null
                && !provider.baseUrl.contains("127.0.0.1")
                && !provider.baseUrl.contains("localhost");
    }

    private static String callOne(Settings cfg, Provider provider, String prompt) {
        JsonObject body = new JsonObject();
        body.addProperty("model", provider.model);
        body.addProperty("temperature", cfg.temperature);
        body.addProperty("max_tokens", cfg.maxTokens);
        body.addProperty("stream", false);

        JsonArray messages = new JsonArray();
        messages.add(message("system", SYSTEM_PROMPT));
        messages.add(message("user", prompt));
        body.add("messages", messages);

        String url = endpoint(provider.baseUrl);

        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(cfg.timeoutSeconds))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));

        if (provider.apiKey != null && !provider.apiKey.isBlank()) {
            request.header("Authorization", "Bearer " + provider.apiKey);
        }

        try {
            HttpResponse<String> response = clientFor(cfg).send(request.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (response.statusCode() / 100 != 2) {
                lastError = "HTTP " + response.statusCode();
                noteRefusal(provider, response.statusCode(), response.body());
                return null;
            }
            String text = extract(response.body());
            if (text == null || text.isBlank()) {
                lastError = "empty answer";
                noteRefusal(provider, 502, "");
            }
            return text;
        } catch (Exception e) {
            lastError = e.getClass().getSimpleName();
            noteRefusal(provider, 503, "");
            return null;
        }
    }

    /**
     * A refused provider is not worth calling again in the next few seconds.
     * Without this every line spent a round trip on a dead endpoint and the
     * log filled with the same 402.
     */
    private static void noteRefusal(Provider provider, int status, String body) {
        long now = System.currentTimeMillis();
        long cooldown;

        if (status == 429 || status == 402) {
            long hinted = retryAfterSeconds(body);
            boolean outOfCredit = body != null
                    && (body.contains("balance_zero") || body.contains("FREE_LIMIT")
                    || body.contains("free_tier_limit_reached") || body.contains("free allowance"));
            // Out of credit for the day, not merely throttled: come back later.
            if (outOfCredit && status == 402 && !body.contains("FREE_LIMIT")) {
                cooldown = 30L * 60_000L;
            } else {
                cooldown = Math.max(hinted, 45L) * 1000L;
            }
            // Only this endpoint is throttled. The next provider can still answer.
        } else if (status == 401 || status == 403) {
            cooldown = 60L * 60_000L;
        } else {
            cooldown = 60_000L;
        }

        PROVIDER_COOLDOWN.put(provider.baseUrl, now + cooldown);
        FrierenMod.LOG.warn("Frieren AI: {} refused with {}, silent for {}s",
                provider.name, status, cooldown / 1000L);
    }

    /** "Retry after 31s", "retry_after": 30 and friends. */
    private static long retryAfterSeconds(String body) {
        if (body == null) return 0L;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?iu)retry[_ ]?after\\D{0,8}(\\d+)")
                .matcher(body);
        return m.find() ? Long.parseLong(m.group(1)) : 0L;
    }

    /** Her words in chat, for players who never opened the window. */
    private static void sayInChat(FrierenEntity self, Player player, String text) {
        player.displayClientMessage(
                com.mak.frieren.util.FrierenLang.speech(self.getNameForSpeech(), text), false);
    }

    /**
     * Accepts both a base ("https://host/v1") and a full endpoint
     * ("https://host/openai/chat/completions"), because free gateways rarely
     * follow the /v1 convention.
     */
    private static String endpoint(String baseUrl) {
        String url = baseUrl.strip();
        if (url.endsWith("/chat/completions")) return url;
        return (url.endsWith("/") ? url : url + "/") + "chat/completions";
    }

    private static JsonObject message(String role, String content) {
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", content);
        return m;
    }

    /** Plain client, or one that goes through the configured proxy. */
    private static HttpClient clientFor(Settings cfg) {
        String proxy = cfg.proxy == null ? "" : cfg.proxy.strip();
        if (proxy.isEmpty()) return HTTP;

        if (proxied != null && proxiedFor.equals(proxy)) return proxied;

        try {
            String url = proxy.contains("://") ? proxy : "http://" + proxy;
            URI uri = URI.create(url);
            int port = uri.getPort() > 0 ? uri.getPort() : 8080;
            proxied = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(12))
                    .proxy(java.net.ProxySelector.of(new java.net.InetSocketAddress(uri.getHost(), port)))
                    .build();
            proxiedFor = proxy;
            FrierenMod.LOG.info("Frieren AI: using proxy {}", proxy);
            return proxied;
        } catch (Exception e) {
            FrierenMod.LOG.warn("Bad proxy setting '{}': {}", proxy, e.getMessage());
            return HTTP;
        }
    }

    private static String extract(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonArray choices = root.getAsJsonArray("choices");
            if (choices == null || choices.isEmpty()) return null;
            JsonObject first = choices.get(0).getAsJsonObject();

            JsonObject message = first.has("message") ? first.getAsJsonObject("message") : null;
            if (message != null && message.has("content")) {
                return message.get("content").getAsString();
            }
            if (first.has("text")) return first.get("text").getAsString();
            return null;
        } catch (Exception e) {
            lastError = "bad json: " + e.getMessage();
            return null;
        }
    }

    // ---------------------------------------------------------------- prompt

    private static String buildPrompt(FrierenEntity self, Player player, String situation) {
        StringBuilder sb = new StringBuilder();

        sb.append("Время: ").append(self.level().isNight() ? "ночь" : "день").append('\n');
        sb.append(self.outfit().context(self.level(), self.seasonalOutfit())).append('\n');
        sb.append("Твоё настроение: ").append(moodWord(self)).append('\n');
        sb.append("Отношение к собеседнику (0..100): ").append(self.personality().affinity()).append('\n');
        sb.append("Дней в пути: ").append(self.personality().daysTogether()).append('\n');
        sb.append("Проведено душ: ").append(self.personality().soulsGuided()).append('\n');

        if (player.getHealth() < player.getMaxHealth() * 0.5F) {
            sb.append("Собеседник ранен.\n");
        }

        List<String> history = self.conversationHistory();
        if (!history.isEmpty()) {
            sb.append("\nЧто было сказано раньше (последние реплики):\n");
            String nick = player.getGameProfile().getName();
        for (String line : history) sb.append("- ").append(line.replace(nick, "")).append('\n');
        }

        sb.append("\nСейчас: ").append(situation).append('\n');
        sb.append("Ответь одной-двумя фразами от лица Фрирен.");
        return sb.toString();
    }

    private static String moodWord(FrierenEntity self) {
        return switch (self.personality().mood()) {
            case CALM -> "спокойное";
            case CURIOUS -> "любопытное";
            case WISTFUL -> "задумчивое, с оттенком прошлого";
            case ANNOYED -> "раздражённое";
            case GRIEVING -> "скорбное";
            case SLEEPY -> "сонное";
        };
    }

    /** Trims model noise: quotes, stage directions, runaway length. */
    private static String clean(String raw, String playerName) {
        String text = raw.strip();

        if (playerName != null && !playerName.isBlank()) {
            // \b is ASCII-only, so a Cyrillic nick slipped straight through it.
            // Explicit letter/digit lookarounds work with any alphabet.
            text = text.replaceAll("(?iu)(?<![\\p{L}\\p{N}])"
                    + java.util.regex.Pattern.quote(playerName)
                    + "(?![\\p{L}\\p{N}])", "");
        }

        text = text.replaceAll("^[\"'«»]+|[\"'«»]+$", "").strip();
        text = text.replaceAll("\\*[^*]{0,80}\\*", "").strip();
        text = text.replaceAll("\\s+", " ");

        // The prompt forbids direct address, but models still slip. Remove it here.
        // \b is ASCII-only in Java, so it never matched Cyrillic at all — that bug
        // is why "ты"/"тебе" kept coming through. Unicode letter lookarounds match.
        text = text.replaceAll(
                "(?iu)(?<![\\p{L}])(ты|тебе|тебя|тобой|твой|твоя|твоё|твои|вас|вам|ваш|ваша|ваше)"
                        + "(?![\\p{L}])", "");
        // Any leftover "Имя:" / "Nick," lead-in a model likes to add.
        text = text.replaceAll("^\\s*[\\p{L}\\p{N}_]{2,16}\\s*[:,]\\s*", "");
        text = text.replaceAll("\\s+", " ");
        text = text.replaceAll("^[,:;\\-—\\s]+", "").strip();
        text = text.replaceAll("^\\s+", "").replaceAll("\\s+([,.!?;:])", "$1").strip();

        if (text.length() > 240) {
            int cut = text.lastIndexOf('.', 240);
            text = cut > 80 ? text.substring(0, cut + 1) : text.substring(0, 240) + "…";
        }
        return text;
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    /** Kept for the status command. */
    public static List<String> presets() {
        List<String> list = new ArrayList<>();
        list.add("Ollama:  http://127.0.0.1:11434/v1   (без лимитов, локально)");
        list.add("LM Studio: http://127.0.0.1:1234/v1  (без лимитов, локально)");
        list.add("Groq:    https://api.groq.com/openai/v1");
        list.add("OpenRouter: https://openrouter.ai/api/v1");
        list.add("DeepSeek: https://api.deepseek.com/v1");
        return list;
    }
}
