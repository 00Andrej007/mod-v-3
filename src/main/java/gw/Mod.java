package gw;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.SSLSocketFactory;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

public class Mod implements ClientModInitializer {
    static final String[] GAMES = {"Random", "Race", "Wheel", "Sumo", "Bomb", "Lava", "Meteor", "Slots", "Spotlight"};
    static final Set<String> PLAYERS = new LinkedHashSet<>();
    static final Properties CONFIG = new Properties();
    static final List<String> ALIVE = new ArrayList<>();
    static final Map<String, Double> RACE = new HashMap<>();
    static final Map<String, Double> BIDS = new HashMap<>();
    static final Random RANDOM = new Random();
    static double balance, start = -1;
    private static int animTicks, animLength, animTier;
    private static String animText = "";
    private static long balUntil;
    static int mode, joinTicks, auctionTicks, gameTicks, noticeTicks, showTicks, auctionShow;
    static String playing, winner, notice = "", lastMoney = "-";
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("donutgiveaway.properties");
    private static final String SUM = "\\$\\s?([\\d.,]+)\\s?([KMBT]?)";
    private static final Pattern GOT = Pattern.compile("(\\.?\\w{3,16}) (?:has )?(?:paid|sent) you " + SUM, Pattern.CASE_INSENSITIVE);

    private static final Map<String, Integer> OUT = new HashMap<>();
    private static final List<String> SLOTS = new ArrayList<>();
    private static int wheelWinner;
    private static boolean testing;
    // Minecraft's default characters and the number of their skin
    private static final List<String> CAST = List.of("Steve", "Alex", "Ari", "Efe", "Kai", "Makena", "Noor", "Sunny", "Zuri");
    private static final int[] CAST_SKIN = {15, 0, 10, 11, 12, 13, 14, 16, 17};
    private static String lastOut = "";
    private static final int[] PARTY = {0xFFE74C3C, 0xFF3498DB, 0xFF2ECC71, 0xFF9B59B6, 0xFFE67E22, 0xFF1ABC9C};
    private static int boxX, boxY, boxW, boxH;
    private static double grabX, grabY;
    private static boolean dragging;

    static volatile String twitchStatus = "";
    private static volatile Socket twitch;

    // reads the Twitch chat anonymously (no password or token needed)
    private static void startTwitch() {
        stopTwitch();
        String channel = get("twitch", "").trim().toLowerCase(Locale.ROOT).replaceAll("/+$", "");
        channel = channel.substring(channel.lastIndexOf('/') + 1).replaceAll("[^a-z0-9_]", "");
        if (channel.isEmpty()) { twitchStatus = "Twitch: enter your name in the menu"; return; }
        String name = channel;
        twitchStatus = "Twitch: connecting...";
        try {
            Socket socket = SSLSocketFactory.getDefault().createSocket();
            twitch = socket;
            Thread thread = new Thread(() -> listen(socket, name), "giveaway-twitch");
            thread.setDaemon(true);
            thread.start();
        } catch (IOException e) { twitchStatus = "Twitch: connection failed"; }
    }

    private static void listen(Socket socket, String channel) {
        try (socket) {
            socket.connect(new java.net.InetSocketAddress("irc.chat.twitch.tv", 6697), 5000);
            var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            var out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            out.print("NICK justinfan" + (10000 + new Random().nextInt(80000)) + "\r\n");
            out.print("JOIN #" + channel + "\r\n");
            out.flush();
            String line;
            while ((line = in.readLine()) != null) {
                if (line.startsWith("PING")) { out.print("PONG :tmi.twitch.tv\r\n"); out.flush(); continue; }
                if (line.contains(" JOIN #") && twitch == socket) twitchStatus = "Twitch: connected to " + channel;
                int at = line.indexOf(" PRIVMSG #" + channel + " :");
                if (at < 0) continue;
                String message = line.substring(line.indexOf(" :", at) + 2);
                Minecraft.getInstance().execute(() -> { if (twitch == socket) twitchJoin(message); });
            }
        } catch (IOException e) {
            if (twitch == socket) twitchStatus = "Twitch: connection lost";
        }
    }

    private static void stopTwitch() {
        Socket old = twitch;
        twitch = null;
        if (old != null) try { old.close(); } catch (IOException ignored) { }
    }

    private static void twitchJoin(String message) {
        if (joinTicks == 0) return;
        String cmd = get("command", "!join").trim();
        Matcher m = Pattern.compile("^\\s*" + Pattern.quote(cmd) + "\\s+(\\.?\\w{3,16})(?!\\w)", Pattern.CASE_INSENSITIVE).matcher(message);
        if (m.find()) add(m.group(1));
    }

    private static void add(String name) {
        if (name.equalsIgnoreCase("IGN") || !PLAYERS.add(name)) return;
        notice = name + " joined!";
        noticeTicks = 60;
        sound(1.0f);
    }

    // drag the giveaway box with the mouse while the timer is running
    private static boolean press(double mx, double my) {
        if (joinTicks == 0 || mx < boxX || mx > boxX + boxW || my < boxY || my > boxY + boxH) return false;
        grabX = mx - boxX; grabY = my - boxY;
        return dragging = true;
    }

    private static boolean drag(double mx, double my) {
        if (!dragging) return false;
        double s = Math.max(0.5, Math.min(2, number("scale", "1")));
        CONFIG.setProperty("dragx", String.valueOf((int) Math.max(0, (mx - grabX) / s)));
        CONFIG.setProperty("dragy", String.valueOf((int) Math.max(0, (my - grabY) / s)));
        return true;
    }

    private static boolean release() {
        if (!dragging) return false;
        dragging = false;
        if (CONFIG.containsKey("dragx")) set("dragx", get("dragx", "0"));
        return true;
    }

    static void resetPosition() {
        CONFIG.remove("dragx"); CONFIG.remove("dragy");
        set("eventpos", get("eventpos", "Top"));
    }

    static String get(String key, String fallback) { return CONFIG.getProperty(key, fallback); }

    static void set(String key, String value) {
        CONFIG.setProperty(key, value);
        try (Writer w = Files.newBufferedWriter(FILE)) { CONFIG.store(w, null); } catch (IOException ignored) { }
    }

    static double amount(String number, String unit) {
        try {
            double v = Double.parseDouble(number.replace(",", "").replaceAll("\\.$", ""));
            return v * Math.pow(1000, unit.isEmpty() ? 0 : "KMBT".indexOf(unit.toUpperCase()) + 1);
        } catch (NumberFormatException e) { return 0; }
    }

    static double number(String key, String fallback) {
        Matcher m = Pattern.compile("([\\d.,]+)\\s?([KMBTkmbt]?)").matcher(get(key, fallback));
        return m.find() ? amount(m.group(1), m.group(2)) : 0;
    }

    static String money(double v) {
        String[] units = {"", "K", "M", "B", "T"};
        int i = 0;
        while (Math.abs(v) >= 1000 && i < 4) { v /= 1000; i++; }
        return "$" + Math.round(v * 100) / 100.0 + units[i];
    }

    static void sound(float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch));
    }

    static String itemName(Item item) {
        StringBuilder name = new StringBuilder();
        for (String w : BuiltInRegistries.ITEM.getKey(item).getPath().split("_"))
            name.append(name.length() == 0 ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return name.toString();
    }

    static Item item(String id) {
        Identifier key = Identifier.tryParse(id);
        return key == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(key);
    }

    static void animate(String player, double v) {
        double min = Math.max(1, number("animmin", "1M"));
        if (v < min) return;
        int tier = v >= min * 100 ? 3 : v >= min * 10 ? 2 : 1;
        if (animTicks > 0 && tier < animTier) return;
        animTier = tier;
        animTicks = animLength = 40 + tier * 40;
        animText = player + " paid you " + money(v) + "!";
        sound(0.8f + tier * 0.3f);
    }

    private static void animation(GuiGraphicsExtractor g) {
        if (animTicks <= 0) return;
        int age = animLength - animTicks, w = g.guiWidth(), h = g.guiHeight();
        if (animTier == 3 && age < 20) g.fill(0, 0, w, h, ((100 - age * 5) << 24) | 0xFFD700);
        Random r = new Random(7);
        int count = animTier == 1 ? 20 : animTier == 2 ? 60 : 150;
        ItemStack[] drops = {new ItemStack(Items.GOLD_NUGGET), new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.DIAMOND), new ItemStack(Items.EMERALD)};
        for (int i = 0; i < count; i++) {
            int x = r.nextInt(Math.max(1, w - 16));
            int y = -20 - r.nextInt(h) + age * (4 + r.nextInt(5));
            if (y < h) g.item(drops[r.nextInt(animTier + 1)], x, y);
        }
        int[] colors = {0xFFFF5555, 0xFF55FF55, 0xFF55FFFF, 0xFFFF55FF, 0xFFFFD700};
        int bursts = animTier == 1 ? 0 : animTier == 2 ? 4 : 10;
        for (int b = 0; b < bursts; b++) {
            int cx = w / 8 + r.nextInt(Math.max(1, w * 3 / 4)), cy = h / 8 + r.nextInt(Math.max(1, h / 2));
            int t = age - b * 12;
            if (t < 0 || t > 30) continue;
            for (int i = 0; i < 24; i++) {
                double a = Math.PI * 2 * i / 24;
                int px = cx + (int) (Math.cos(a) * t * 2.5), py = cy + (int) (Math.sin(a) * t * 2.5) + t * t / 40;
                g.fill(px, py, px + 3, py + 3, colors[b % colors.length]);
            }
        }
        float s = 1 + animTier * 0.5f;
        var font = Minecraft.getInstance().font;
        g.pose().pushMatrix();
        g.pose().translate(w / 2f, h / 4f);
        g.pose().scale(s, s);
        g.text(font, animText, -font.width(animText) / 2, 0, colors[animTier == 3 ? (age / 3) % colors.length : 4]);
        g.pose().popMatrix();
    }

    static void testRun() {
        if (joinTicks > 0) return; // do not throw out real players
        testing = true;
        PLAYERS.clear(); PLAYERS.addAll(CAST);
        startGame();
    }

    static void startGiveaway() {
        testing = false;
        PLAYERS.clear(); ALIVE.clear(); playing = winner = null; showTicks = 0;
        notice = ""; noticeTicks = 0;
        joinTicks = Math.max(5, (int) number("jointime", "30")) * 20;
        startTwitch();
    }

    static void startGame() {
        joinTicks = 0;
        if (PLAYERS.isEmpty()) return;
        playing = GAMES[mode == 0 ? 1 + RANDOM.nextInt(GAMES.length - 1) : mode];
        winner = null; gameTicks = 0; showTicks = 0;
        ALIVE.clear(); ALIVE.addAll(PLAYERS); RACE.clear(); OUT.clear(); lastOut = "";
        // pick the wheel result now so the wheel can stop exactly on it
        SLOTS.clear(); SLOTS.addAll(PLAYERS);
        String lucky = SLOTS.get(RANDOM.nextInt(SLOTS.size()));
        if (SLOTS.size() > 16) {
            Collections.shuffle(SLOTS, RANDOM);
            SLOTS.remove(lucky);
            SLOTS.subList(15, SLOTS.size()).clear();
            SLOTS.add(RANDOM.nextInt(16), lucky);
        }
        wheelWinner = SLOTS.indexOf(lucky);
    }

    static void startAuction() {
        BIDS.clear(); auctionShow = 0;
        auctionTicks = Math.max(5, (int) number("auctiontime", "60")) * 20;
    }

    static List<Map.Entry<String, Double>> top() {
        List<Map.Entry<String, Double>> list = new ArrayList<>(BIDS.entrySet());
        list.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return list.subList(0, Math.min(3, list.size()));
    }

    private static void tick() {
        if (noticeTicks > 0) noticeTicks--;
        if (joinTicks == 0 && twitch != null) stopTwitch();
        if (animTicks > 0) {
            animTicks--;
            if (animTier == 3 && animTicks % 20 == 0) sound(1.4f);
        }
        if (auctionShow > 0) auctionShow--;
        if (showTicks > 0 && --showTicks == 0) { playing = winner = null; }
        if (joinTicks > 0 && --joinTicks == 0) startGame();
        if (auctionTicks > 0 && --auctionTicks == 0) { auctionShow = 300; sound(0.6f); }
        if (playing != null && winner != null) gameTicks++; // lets the last animation finish
        if (playing == null || winner != null || ALIVE.isEmpty()) return;
        gameTicks++;
        if (playing.equals("Race")) {
            for (String p : ALIVE)
                if (RACE.merge(p, RANDOM.nextDouble() * 0.02, Double::sum) >= 1) { winner = p; break; }
        } else if (playing.equals("Sumo")) {
            if (ALIVE.size() > 1 && gameTicks % Math.max(3, 160 / PLAYERS.size()) == 0)
                OUT.put(ALIVE.remove(RANDOM.nextInt(ALIVE.size())), gameTicks);
            if (ALIVE.size() == 1) winner = ALIVE.get(0);
        } else if (playing.equals("Bomb") || playing.equals("Lava") || playing.equals("Meteor")) {
            if (ALIVE.size() > 1 && gameTicks % Math.max(6, 160 / PLAYERS.size()) == 0) {
                int hit = playing.equals("Bomb") ? (gameTicks / 4) % Math.min(16, ALIVE.size()) : RANDOM.nextInt(ALIVE.size());
                lastOut = ALIVE.remove(hit);
                OUT.put(lastOut, gameTicks);
                sound(0.5f);
            }
            if (ALIVE.size() == 1) winner = ALIVE.get(0);
        } else if (gameTicks >= 120) winner = SLOTS.get(wheelWinner);
        if (winner != null) { showTicks = 300; sound(1.6f); }
    }

    private static void read(String raw, boolean overlay) {
        String text = raw.replaceAll("§.", "").trim();
        if (!overlay) join(text);
        if (!text.contains("$") || text.matches(".*\\w\\s*[:»]\\s.*")) return;
        lastMoney = text;
        Matcher bal = Pattern.compile(SUM, Pattern.CASE_INSENSITIVE).matcher(text);
        if (System.currentTimeMillis() < balUntil && bal.find()) {
            balance = amount(bal.group(1), bal.group(2));
            if (start < 0) start = balance;
            balUntil = 0;
            return;
        }
        Matcher in = GOT.matcher(text);
        if (in.find()) {
            double v = amount(in.group(2), in.group(3));
            if (get("anim", "On").equals("On")) animate(in.group(1), v);
            if (auctionTicks > 0 && v >= number("minbid", "0")) {
                BIDS.merge(in.group(1), v, Double::sum);
                sound(1.2f);
            }
        }
    }

    // "!join Name" or just "!join" (then the sender's name is used)
    private static void join(String text) {
        if (joinTicks == 0) return;
        String cmd = get("command", "!join").trim();
        Matcher m = Pattern.compile(Pattern.quote(cmd) + "(?:\\s+(\\.?\\w{3,16}))?\\s*$", Pattern.CASE_INSENSITIVE).matcher(text);
        if (!m.find()) return;
        String name = m.group(1);
        if (name == null) {
            Matcher sender = Pattern.compile("(\\.?\\w{3,16})[^\\w]*[:»>]\\s*$").matcher(text.substring(0, m.start()));
            if (sender.find()) name = sender.group(1);
        }
        if (name != null) add(name);
    }

    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        int[] inset = {5, 3, 2, 1, 1};
        for (int i = 0; i < 5; i++) {
            g.fill(x + inset[i], y + i, x + w - inset[i], y + i + 1, color);
            g.fill(x + inset[i], y + h - i - 1, x + w - inset[i], y + h - i, color);
        }
        g.fill(x, y + 5, x + w, y + h - 5, color);
    }

    // loads the real skin by name, even if the player is not in the tab list
    static void face(GuiGraphicsExtractor g, String name, int x, int y, int size) {
        int cast = testing ? CAST.indexOf(name) : -1;
        var skin = cast >= 0 ? DefaultPlayerSkin.get(new UUID(0, CAST_SKIN[cast]))
            : Minecraft.getInstance().playerSkinRenderCache()
                .getOrDefault(ResolvableProfile.createUnresolved(name))
                .playerSkin();
        PlayerFaceExtractor.extractRenderState(g, skin, x, y, size);
    }

    private static void panel(GuiGraphicsExtractor g, String place, int w, List<String> lines, List<String> faces) {
        float s = (float) Math.max(0.5, Math.min(2, number("scale", "1")));
        int h = lines.size() * 16 + 8;
        int sw = (int) (g.guiWidth() / s), sh = (int) (g.guiHeight() / s);
        int x = place.endsWith("left") || place.equals("Left") ? 6 : place.endsWith("right") || place.equals("Right") ? sw - w - 6 : (sw - w) / 2;
        int y = place.startsWith("Bottom") ? sh - h - 40 : place.equals("Left") || place.equals("Right") ? (sh - h) / 2 : 6;
        boolean giveaway = lines.get(0).startsWith("GIVEAWAY") || lines.get(0).startsWith("Winner") || lines.get(0).endsWith("running ...");
        if (giveaway && CONFIG.containsKey("dragx")) {
            x = Math.max(0, Math.min(sw - w, (int) number("dragx", "0")));
            y = Math.max(0, Math.min(sh - h, (int) number("dragy", "0")));
        }
        if (giveaway) { boxX = (int) (x * s); boxY = (int) (y * s); boxW = (int) (w * s); boxH = (int) (h * s); }
        g.pose().pushMatrix();
        g.pose().scale(s, s);
        box(g, x, y, w, h, 0xC0101820);
        for (int i = 0; i < lines.size(); i++) {
            String name = i < faces.size() ? faces.get(i) : "";
            if (name.startsWith("#")) g.item(new ItemStack(item(name.substring(1))), x + 4, y + 3 + i * 16);
            else if (!name.isEmpty()) face(g, name, x + 6, y + 5 + i * 16, 12);
            g.text(Minecraft.getInstance().font, lines.get(i), x + (name.isEmpty() ? 8 : 22), y + 7 + i * 16, i == 0 ? 0xFFFFD700 : 0xFFFFFFFF);
        }
        g.pose().popMatrix();
    }

    private static void disc(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt(r * r - dy * dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    private static void center(GuiGraphicsExtractor g, String text, int cx, int y, int color) {
        var font = Minecraft.getInstance().font;
        g.text(font, text, cx - font.width(text) / 2, y, color);
    }

    private static void arena(GuiGraphicsExtractor g) {
        int w = 260, h = 210, x = (g.guiWidth() - w) / 2, y = (g.guiHeight() - h) / 2, cx = x + w / 2, cy = y + 118;
        box(g, x, y, w, h, 0xE0101820);
        center(g, winner != null ? "WINNER: " + winner : playing.toUpperCase(Locale.ROOT), cx, y + 8, 0xFFFFD700);
        if (number("prize", "0") > 0) center(g, "Prize: " + money(number("prize", "0")), cx, y + 20, 0xFF4ADE80);
        if (playing.equals("Wheel")) wheel(g, cx, cy);
        else if (playing.equals("Race")) race(g, x, y + 36, w);
        else if (playing.equals("Sumo")) sumo(g, cx, cy);
        else if (playing.equals("Bomb")) bomb(g, cx, cy);
        else if (playing.equals("Slots")) slots(g, cx, cy);
        else if (playing.equals("Spotlight")) spotlight(g, cx, y + 50);
        else fall(g, cx, y + 44);
    }

    private static void wheel(GuiGraphicsExtractor g, int cx, int cy) {
        int n = SLOTS.size(), r = 78;
        double part = Math.PI * 2 / n;
        double done = winner != null ? 1 : Math.min(1, gameTicks / 120.0);
        double turn = (Math.PI * 10 - wheelWinner * part) * (1 - Math.pow(1 - done, 3));
        disc(g, cx, cy, r + 3, 0xFFFFD700);
        for (int dy = -r; dy <= r; dy += 2) {
            int half = (int) Math.sqrt(r * r - dy * dy), from = -half, color = 0;
            for (int dx = -half; dx <= half + 2; dx += 2) {
                double a = Math.atan2(dy, dx) + Math.PI / 2 - turn + part / 2;
                int slot = (int) Math.floor((a % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2) / part) % n;
                int next = dx > half ? 0 : PARTY[(slot == n - 1 && n % PARTY.length == 1) ? 3 : slot % PARTY.length];
                if (dx == -half) color = next;
                if (next != color) { g.fill(cx + from, cy + dy, cx + Math.min(dx, half), cy + dy + 2, color); from = dx; color = next; }
            }
        }
        for (int i = 0; i < n; i++) {
            double a = i * part + turn - Math.PI / 2;
            face(g, SLOTS.get(i), cx + (int) (Math.cos(a) * 58) - 7, cy + (int) (Math.sin(a) * 58) - 7, 14);
        }
        disc(g, cx, cy, 10, 0xFFFFFFFF);
        for (int i = 0; i < 12; i++) g.fill(cx - 6 + i / 2, cy - r - 8 + i, cx + 7 - i / 2, cy - r - 7 + i, 0xFFFFFFFF);
        if (winner != null) face(g, winner, cx - 8, cy - 8, 16);
    }

    private static void race(GuiGraphicsExtractor g, int x, int y, int w) {
        List<String> runners = new ArrayList<>(ALIVE);
        if (runners.size() > 8) runners.sort((a, b) -> Double.compare(RACE.getOrDefault(b, 0.0), RACE.getOrDefault(a, 0.0)));
        int finish = x + w - 16;
        for (int i = 0; i < Math.min(8, runners.size()); i++) {
            String p = runners.get(i);
            int lane = y + i * 21;
            g.fill(x + 8, lane + 19, x + w - 8, lane + 20, 0xFF555555);
            for (int k = 0; k < 10; k++) g.fill(finish + (k % 2) * 2, lane + k * 2, finish + (k % 2) * 2 + 2, lane + k * 2 + 2, 0xFFFFFFFF);
            int px = x + 10 + (int) (Math.min(1, RACE.getOrDefault(p, 0.0)) * (finish - x - 20));
            int step = winner == null ? (gameTicks / 2 + i) % 2 : 0;
            face(g, p, px, lane, 10);
            g.fill(px + 2, lane + 10, px + 8, lane + 15, PARTY[i % PARTY.length]);
            g.fill(px + 2 - step * 2, lane + 15, px + 4 - step * 2, lane + 19, 0xFFDDDDDD);
            g.fill(px + 6 + step * 2, lane + 15, px + 8 + step * 2, lane + 19, 0xFFDDDDDD);
            g.text(Minecraft.getInstance().font, p, px > x + w / 2 ? x + 10 : px + 14, lane + 4, 0xFFFFFFFF);
        }
    }

    private static void sumo(GuiGraphicsExtractor g, int cx, int cy) {
        disc(g, cx, cy, 64, 0xFFFFFFFF);
        disc(g, cx, cy, 60, 0xFFC9A66B);
        int i = 0, n = PLAYERS.size();
        for (String p : PLAYERS) {
            Integer out = OUT.get(p);
            int t = out == null ? gameTicks : out;
            double a = Math.PI * 2 * i / n + t * 0.03;
            double r = 35 + 14 * Math.sin(t * 0.25 + i * 2);
            int size = 14, age = out == null ? 0 : gameTicks - out;
            i++;
            if (p.equals(winner)) { r = 0; size = 28; }
            if (out != null) {
                if (age > 16) continue;
                r += age * 5;
                size = Math.max(4, 14 - age / 2);
            }
            int px = cx + (int) (Math.cos(a) * r) - size / 2, py = cy + (int) (Math.sin(a) * r) - size / 2;
            if (out != null) py -= (int) (Math.sin(age / 16.0 * Math.PI) * 20);
            face(g, p, px, py, size);
        }
    }

    private static void bomb(GuiGraphicsExtractor g, int cx, int cy) {
        int n = Math.min(16, ALIVE.size());
        int holder = (gameTicks / 4) % n;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n - Math.PI / 2;
            int px = cx + (int) (Math.cos(a) * 66), py = cy + (int) (Math.sin(a) * 66);
            if (i == holder && winner == null) disc(g, px, py, 13, (gameTicks / 2) % 2 == 0 ? 0xFFFF3333 : 0xFFFFAA00);
            face(g, ALIVE.get(i), px - 8, py - 8, 16);
        }
        if (winner != null) { face(g, winner, cx - 16, cy - 16, 32); return; }
        double a = Math.PI * 2 * holder / n - Math.PI / 2;
        int bx = cx + (int) (Math.cos(a) * 42), by = cy + (int) (Math.sin(a) * 42);
        disc(g, bx, by, 8, 0xFF000000);
        g.fill(bx + 3, by - 12, bx + 5, by - 7, 0xFFC9A66B);
        g.fill(bx + 2, by - 15, bx + 6, by - 12, 0xFFFFD700);
        if (!lastOut.isEmpty()) center(g, "BOOM " + lastOut, cx, cy - 4, 0xFFFF5555);
    }

    private static void slots(GuiGraphicsExtractor g, int cx, int cy) {
        int n = SLOTS.size();
        for (int reel = 0; reel < 3; reel++) {
            int x = cx - 85 + reel * 60;
            box(g, x, cy - 62, 50, 124, 0xFF333A44);
            g.fill(x + 2, cy - 20, x + 48, cy + 20, 0xFFB8860B);
            double left = winner != null ? 0 : Math.max(0, 1 - gameTicks / (60.0 + reel * 30));
            double index = wheelWinner + Math.pow(left, 3) * (25 + reel * 10);
            int base = (int) Math.floor(index);
            for (int k = -1; k <= 2; k++) {
                int py = cy - 16 + (int) ((k - (index - base)) * 40);
                if (py >= cy - 60 && py <= cy + 28) face(g, SLOTS.get(Math.floorMod(base + k, n)), x + 9, py, 32);
            }
        }
    }

    private static void spotlight(GuiGraphicsExtractor g, int cx, int y) {
        int n = SLOTS.size();
        double done = winner != null ? 1 : Math.min(1, gameTicks / 120.0);
        int lit = (int) Math.round((1 - Math.pow(1 - done, 3)) * (n * 4 + wheelWinner)) % n;
        for (int i = 0; i < n; i++) {
            int px = cx - 110 + (i % 4) * 58, py = y + (i / 4) * 38;
            box(g, px, py, 46, 34, i == lit ? 0xFFFFD700 : 0xFF333A44);
            face(g, SLOTS.get(i), px + 10, py + 4, 26);
        }
    }

    // Lava: players drop into the lava. Meteor: meteors hit them.
    private static void fall(GuiGraphicsExtractor g, int cx, int y) {
        boolean lava = playing.equals("Lava");
        List<String> shown = new ArrayList<>(PLAYERS.size() > 32 ? ALIVE.subList(0, Math.min(32, ALIVE.size())) : PLAYERS);
        if (lava) {
            g.fill(cx - 124, y + 148, cx + 124, y + 162, 0xFFE25822);
            for (int x = cx - 124; x < cx + 120; x += 8)
                g.fill(x, y + 145 + ((x / 8 + gameTicks / 5) & 1) * 2, x + 8, y + 150, 0xFFFF9A1F);
        }
        for (int i = 0; i < shown.size(); i++) {
            String p = shown.get(i);
            int px = cx - 118 + (i % 8) * 30, py = y + (i / 8) * 36;
            Integer out = OUT.get(p);
            int age = out == null ? 0 : gameTicks - out;
            if (out == null) {
                g.fill(px - 1, py + 20, px + 21, py + 24, lava ? 0xFF8B5A2B : 0xFF3CA55C);
                face(g, p, px, py, 20);
            } else if (lava) {
                int down = py + age * age;
                if (down < y + 140) face(g, p, px, down, 20);
            } else if (age < 10) {
                face(g, p, px, py, 20);
                disc(g, px + 10 + (10 - age) * 4, py + 10 - (10 - age) * 8, 6, 0xFFFF6A00);
            } else if (age < 20) {
                disc(g, px + 10, py + 10, age - 6, 0xFFFFAA00);
            }
        }
    }

    private static void hud(GuiGraphicsExtractor g) {
        List<String> lines = new ArrayList<>(), faces = new ArrayList<>(List.of(""));
        String place = get("eventpos", "Top");
        if (auctionTicks > 0 || auctionShow > 0) {
            lines.add("AUCTION: " + get("item", "Item") + (auctionTicks > 0 ? "  " + auctionTicks / 20 + "s" : "  ENDED"));
            String id = get("itemid", "");
            if (!id.isEmpty()) {
                faces.set(0, "#" + id);
                if (number("value:" + id, "0") > 0) { lines.add("Value: " + money(number("value:" + id, "0"))); faces.add(""); }
            }
            for (var e : top()) { lines.add(e.getKey() + "  " + money(e.getValue())); faces.add(e.getKey()); }
            if (BIDS.isEmpty()) lines.add("Min bid: " + money(number("minbid", "0")));
        } else if (playing != null) {
            arena(g);
        } else if (joinTicks > 0) {
            lines.add("GIVEAWAY starts in " + joinTicks / 20 + "s");
            lines.add("Type " + get("command", "!join") + " IGN to join (" + PLAYERS.size() + ")");
            if (!twitchStatus.contains("connected to")) lines.add(twitchStatus);
            if (number("prize", "0") > 0) lines.add("Prize: " + money(number("prize", "0")));
            if (noticeTicks > 0) lines.add(notice);
            if (!get("twitch", "").isEmpty()) lines.add("Twitch: " + get("twitch", ""));
            if (!get("youtube", "").isEmpty()) lines.add("YouTube: " + get("youtube", ""));
        }
        if (!lines.isEmpty()) panel(g, place, 190, lines, faces);
        if (get("profithud", "On").equals("On"))
            panel(g, get("profitpos", "Top left"), 110,
                start < 0 ? List.of("Profit: type /bal") : List.of("Profit: " + money(balance - start), "Balance: " + money(balance)), List.of());
        animation(g);
    }

    @Override
    public void onInitializeClient() {
        try (Reader r = Files.newBufferedReader(FILE)) { CONFIG.load(r); } catch (IOException ignored) { }
        KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "Giveaway Menu", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            tick();
            while (key.consumeClick()) mc.gui.setScreen(new Menu());
        });
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> read(msg.getString(), overlay));
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, time) -> read(msg.getString(), false));
        ClientSendMessageEvents.COMMAND.register(command -> {
            if (command.trim().matches("(?i)bal|balance|money")) balUntil = System.currentTimeMillis() + 5000;
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            ScreenMouseEvents.allowMouseClick(screen).register((current, e) -> {
                boolean onMenu = current instanceof Menu && Math.abs(e.x() - width / 2.0) < 190 && Math.abs(e.y() - height / 2.0) < 115;
                return onMenu || !press(e.x(), e.y());
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((current, e, dx, dy) -> !drag(e.x(), e.y()));
            ScreenMouseEvents.allowMouseRelease(screen).register((current, e) -> !release());
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("donutgiveaway", "hud"), (g, delta) -> hud(g));
    }
}
