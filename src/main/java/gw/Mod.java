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
    static final String[] GAMES = {"Random", "Race", "Wheel", "Sumo", "Bomb", "Lava", "Meteor", "Slots", "Spotlight",
        "UFO", "Lightning", "Anvil", "Freeze", "Tornado", "Black Hole", "Trapdoor", "Rocket", "Balloon", "Ghost", "Saw", "Cannon",
        "Swim", "Space", "Climb", "Ice", "Claw", "Crown", "Arrow", "Towers", "Warden", "Water Slide", "Saiyan Blast"};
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
    static boolean waiting;
    // winner check: does the winner still write in chat?
    private static final Map<String, String> OWNER = new HashMap<>(); // IGN -> Twitch name
    private static String check, answer;
    private static final Set<String> INGAME = new HashSet<>(); // Minecraft chat senders who already joined
    private static int checkTicks;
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
                int bang = line.indexOf('!');
                String sender = line.startsWith(":") && bang > 1 && bang < at ? line.substring(1, bang) : "";
                Minecraft.getInstance().execute(() -> { if (twitch == socket) { twitchJoin(sender, message); twitchAnswer(sender, message); } });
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

    private static void twitchAnswer(String sender, String message) {
        if (check == null || answer != null || checkTicks >= 400) return;
        String owner = OWNER.getOrDefault(check.toLowerCase(Locale.ROOT), check);
        if (sender.equalsIgnoreCase(owner)) answered(message);
    }

    private static void answered(String message) {
        answer = message;
        sound(1.8f);
    }

    private static void winnerPanel(GuiGraphicsExtractor g) {
        if (check == null) return;
        float s = (float) Math.max(0.5, Math.min(2, number("scale", "1")));
        boolean below = get("profithud", "On").equals("On") && get("profitpos", "Top left").equals("Top left");
        int x = 6, y = below ? 52 : 6, w = 190;
        var font = Minecraft.getInstance().font;
        g.pose().pushMatrix();
        g.pose().scale(s, s);
        box(g, x, y, w, 60, answer != null ? 0xE0145A2E : checkTicks >= 400 ? 0xE05A1414 : 0xE0101820);
        face(g, check, x + 6, y + 6, 24);
        g.text(font, "WINNER", x + 36, y + 8, 0xFFFFD700);
        g.text(font, check, x + 36, y + 20, 0xFFFFFFFF);
        if (answer == null && checkTicks >= 400) {
            g.text(font, "Didn't claim!", x + 8, y + 36, 0xFFFF5555);
            g.text(font, testing ? "Test run finished" : "Giveaway restarts...", x + 8, y + 47, 0xFFFFFFFF);
        } else if (answer == null) {
            g.text(font, "Type in chat! " + (400 - checkTicks + 19) / 20 + "s", x + 8, y + 36, 0xFFFF5555);
            String owner = OWNER.get(check.toLowerCase(Locale.ROOT));
            if (owner != null) g.text(font, "Twitch: " + owner, x + 8, y + 47, 0xFFAAAAAA);
        } else {
            g.text(font, "Still here!", x + 8, y + 36, 0xFF4ADE80);
            g.text(font, font.plainSubstrByWidth(answer, w - 16), x + 8, y + 47, 0xFFFFFFFF);
        }
        g.pose().popMatrix();
    }

    private static void twitchJoin(String sender, String message) {
        if (joinTicks == 0) return;
        String cmd = get("command", "!join").trim();
        Matcher m = Pattern.compile("^\\s*" + Pattern.quote(cmd) + "\\s+(\\.?\\w{3,16})(?!\\w)", Pattern.CASE_INSENSITIVE).matcher(message);
        if (!m.find() || OWNER.containsValue(sender)) return; // one join per Twitch account
        int before = PLAYERS.size();
        add(m.group(1));
        if (PLAYERS.size() > before && !sender.isEmpty()) OWNER.put(m.group(1).toLowerCase(Locale.ROOT), sender);
    }

    private static void add(String name) {
        // "Steve" and "steve" are the same account
        if (name.equalsIgnoreCase("IGN") || PLAYERS.stream().anyMatch(name::equalsIgnoreCase) || !PLAYERS.add(name)) return;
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
        if (joinTicks > 0 || waiting) return; // do not throw out real players
        testing = true;
        PLAYERS.clear(); PLAYERS.addAll(CAST);
        startGame();
    }

    static void startGiveaway() {
        testing = false; waiting = false; check = null; OWNER.clear(); INGAME.clear();
        PLAYERS.clear(); ALIVE.clear(); playing = winner = null; showTicks = 0;
        notice = ""; noticeTicks = 0;
        joinTicks = Math.max(5, (int) number("jointime", "30")) * 20;
        startTwitch();
    }

    static void startGame() {
        joinTicks = 0; waiting = false; check = null;
        if (PLAYERS.isEmpty()) return;
        playing = GAMES[mode == 0 ? 1 + RANDOM.nextInt(GAMES.length - 1) : mode];
        winner = null; gameTicks = 0; showTicks = 0;
        ALIVE.clear(); ALIVE.addAll(PLAYERS); RACE.clear(); OUT.clear();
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
        Arena.tick(OUT);
        if (noticeTicks > 0) noticeTicks--;
        if (PLAYERS.isEmpty()) check = null; // Cancel in the menu
        if (joinTicks == 0 && !waiting && playing == null && check == null && twitch != null) stopTwitch();
        if (check != null && answer == null) { // 20 seconds to claim
            checkTicks++;
            if (checkTicks == 400) sound(0.5f);
            if (checkTicks >= 480) { // show "Didn't claim" for 4 seconds, then restart
                if (testing) check = null; else startGiveaway();
            }
        }
        if (animTicks > 0) {
            animTicks--;
            if (animTier == 3 && animTicks % 20 == 0) sound(1.4f);
        }
        if (auctionShow > 0) auctionShow--;
        if (showTicks > 0 && --showTicks == 0) {
            check = winner; answer = null; checkTicks = 0;
            playing = winner = null;
        }
        if (joinTicks > 0 && --joinTicks == 0) waiting = true;
        if (auctionTicks > 0 && --auctionTicks == 0) { auctionShow = 300; sound(0.6f); }
        if (playing != null && winner != null) gameTicks++; // lets the last animation finish
        if (playing == null || winner != null || ALIVE.isEmpty()) return;
        gameTicks++;
        if (Arena.RACES.contains(playing)) {
            for (String p : ALIVE)
                if (RACE.merge(p, RANDOM.nextDouble() * 0.02, Double::sum) >= 1) { winner = p; break; }
        } else if (playing.equals("Sumo") || playing.equals("Warden")) { // Arena decides who is caught
            if (ALIVE.size() == 1) winner = ALIVE.get(0);
        } else if (Arena.OUTS.contains(playing)) {
            if (ALIVE.size() > 1 && gameTicks % Math.max(6, 160 / PLAYERS.size()) == 0) {
                int hit = playing.equals("Bomb") ? (gameTicks / 4) % Math.min(16, ALIVE.size()) : RANDOM.nextInt(ALIVE.size());
                OUT.put(ALIVE.remove(hit), gameTicks);
                sound(0.5f);
            }
            if (ALIVE.size() == 1) winner = ALIVE.get(0);
        } else if (gameTicks >= (playing.equals("Saiyan Blast") ? 420 : 120)) winner = SLOTS.get(wheelWinner);
        if (winner != null) { showTicks = 110; sound(1.6f); }
    }

    private static void read(String raw, boolean overlay) {
        String text = raw.replaceAll("§.", "").trim();
        if (!overlay) join(text);
        if (!overlay && check != null && answer == null && checkTicks < 400) { // winner writes in the Minecraft chat
            Matcher said = Pattern.compile("(?<![\\w.])" + Pattern.quote(check) + "[^\\w\\s]{0,3}\\s?[:»>]\\s*(.+)$", Pattern.CASE_INSENSITIVE).matcher(text);
            if (said.find()) answered(said.group(1));
        }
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
        Matcher sender = Pattern.compile("(\\.?\\w{3,16})[^\\w]*[:»>]\\s*$").matcher(text.substring(0, m.start()));
        String person = sender.find() ? sender.group(1).toLowerCase(Locale.ROOT) : null;
        String name = m.group(1) != null ? m.group(1) : person == null ? null : sender.group(1);
        if (name == null || (person != null && INGAME.contains(person))) return; // one join per player
        int before = PLAYERS.size();
        add(name);
        if (PLAYERS.size() > before && person != null) INGAME.add(person);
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
        boolean giveaway = lines.get(0).startsWith("GIVEAWAY");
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
            Arena.draw(g, SLOTS, wheelWinner, OUT);
        } else if (waiting) {
            lines.add("GIVEAWAY: SOON");
            lines.add("Players: " + PLAYERS.size());
            if (number("prize", "0") > 0) lines.add("Prize: " + money(number("prize", "0")));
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
        winnerPanel(g);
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
