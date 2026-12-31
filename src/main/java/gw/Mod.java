package gw;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

public class Mod implements ClientModInitializer {
    static final String[] GAMES = {"Random", "Race", "Wheel", "Sumo"};
    static final Set<String> PLAYERS = new LinkedHashSet<>();
    static final Properties CONFIG = new Properties();
    static final List<String> ALIVE = new ArrayList<>();
    static final Map<String, Double> RACE = new HashMap<>();
    static final Map<String, Double> BIDS = new HashMap<>();
    static final Random RANDOM = new Random();
    static double earned, spent;
    static int mode, joinTicks, auctionTicks, gameTicks, noticeTicks, showTicks, auctionShow;
    static String playing, winner, notice = "", lastMoney = "-";
    private static String lastKey = "";
    private static long lastTime;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("donutgiveaway.properties");
    private static final String SUM = "\\$\\s?([\\d.,]+)\\s?([KMBT]?)";
    private static final Pattern GOT = Pattern.compile("(\\.?\\w{3,16}) (?:has )?(?:paid|sent) you " + SUM, Pattern.CASE_INSENSITIVE);
    private static final Pattern OUT = Pattern.compile("you (?:have )?(?:paid|sent) \\.?\\w{3,16} " + SUM, Pattern.CASE_INSENSITIVE);
    private static final Pattern SOLD = Pattern.compile("(?:sold.*?|^\\+\\s?)" + SUM, Pattern.CASE_INSENSITIVE);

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

    static void startGiveaway() {
        PLAYERS.clear(); ALIVE.clear(); playing = winner = null; showTicks = 0;
        joinTicks = Math.max(5, (int) number("jointime", "30")) * 20;
    }

    static void startGame() {
        joinTicks = 0;
        if (PLAYERS.isEmpty()) return;
        playing = GAMES[mode == 0 ? 1 + RANDOM.nextInt(GAMES.length - 1) : mode];
        winner = null; gameTicks = 0; showTicks = 0;
        ALIVE.clear(); ALIVE.addAll(PLAYERS); RACE.clear();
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
        if (auctionShow > 0) auctionShow--;
        if (showTicks > 0 && --showTicks == 0) { playing = winner = null; }
        if (joinTicks > 0 && --joinTicks == 0) startGame();
        if (auctionTicks > 0 && --auctionTicks == 0) { auctionShow = 300; sound(0.6f); }
        if (playing == null || winner != null || ALIVE.isEmpty()) return;
        gameTicks++;
        if (playing.equals("Race")) {
            for (String p : ALIVE)
                if (RACE.merge(p, RANDOM.nextDouble() * 0.02, Double::sum) >= 1) { winner = p; break; }
        } else if (playing.equals("Sumo")) {
            if (ALIVE.size() > 1 && gameTicks % Math.max(2, 100 / PLAYERS.size()) == 0) ALIVE.remove(RANDOM.nextInt(ALIVE.size()));
            if (ALIVE.size() == 1) winner = ALIVE.get(0);
        } else if (gameTicks > 80) winner = ALIVE.get(RANDOM.nextInt(ALIVE.size()));
        if (winner != null) { showTicks = 300; sound(1.6f); }
    }

    private static void read(String raw, boolean overlay) {
        String text = raw.replaceAll("§.", "").trim();
        if (!overlay) join(text);
        if (!text.contains("$") || text.matches(".*\\w\\s*[:»]\\s.*")) return;
        lastMoney = text;
        Matcher in = GOT.matcher(text), out = OUT.matcher(text), sold = SOLD.matcher(text);
        if (in.find()) {
            double v = amount(in.group(2), in.group(3));
            earned += v;
            if (auctionTicks > 0 && v >= number("minbid", "0")) {
                BIDS.merge(in.group(1), v, Double::sum);
                sound(1.2f);
            }
        } else if (out.find()) spent += amount(out.group(1), out.group(2));
        else if (sold.find()) {
            String key = sold.group(1) + sold.group(2);
            long now = System.currentTimeMillis();
            if (!key.equals(lastKey) || now - lastTime > 1500) earned += amount(sold.group(1), sold.group(2));
            lastKey = key; lastTime = now;
        }
    }

    private static void join(String text) {
        if (joinTicks == 0) return;
        Matcher m = Pattern.compile("(\\.?\\w{3,16})\\s*[:»>]\\s*" + Pattern.quote(get("command", "!join")) + "(\\s|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        var connection = Minecraft.getInstance().getConnection();
        if (m.find() && connection != null && connection.getPlayerInfo(m.group(1)) != null && PLAYERS.add(m.group(1))) {
            notice = m.group(1) + " joined!";
            noticeTicks = 60;
            sound(1.0f);
        }
    }

    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        int[] inset = {5, 3, 2, 1, 1};
        for (int i = 0; i < 5; i++) {
            g.fill(x + inset[i], y + i, x + w - inset[i], y + i + 1, color);
            g.fill(x + inset[i], y + h - i - 1, x + w - inset[i], y + h - i, color);
        }
        g.fill(x, y + 5, x + w, y + h - 5, color);
    }

    static void face(GuiGraphicsExtractor g, String name, int x, int y, int size) {
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(name);
        if (info != null) PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
    }

    private static void panel(GuiGraphicsExtractor g, String place, int w, List<String> lines, List<String> faces) {
        float s = (float) Math.max(0.5, Math.min(2, number("scale", "1")));
        int h = lines.size() * 16 + 8;
        int sw = (int) (g.guiWidth() / s), sh = (int) (g.guiHeight() / s);
        int x = place.endsWith("left") || place.equals("Left") ? 6 : place.endsWith("right") || place.equals("Right") ? sw - w - 6 : (sw - w) / 2;
        int y = place.startsWith("Bottom") ? sh - h - 40 : place.equals("Left") || place.equals("Right") ? (sh - h) / 2 : 6;
        g.pose().pushMatrix();
        g.pose().scale(s, s);
        box(g, x, y, w, h, 0xC0101820);
        for (int i = 0; i < lines.size(); i++) {
            String name = i < faces.size() ? faces.get(i) : "";
            if (!name.isEmpty()) face(g, name, x + 6, y + 5 + i * 16, 12);
            g.text(Minecraft.getInstance().font, lines.get(i), x + (name.isEmpty() ? 8 : 22), y + 7 + i * 16, i == 0 ? 0xFFFFD700 : 0xFFFFFFFF);
        }
        g.pose().popMatrix();
    }

    private static void hud(GuiGraphicsExtractor g) {
        List<String> lines = new ArrayList<>(), faces = new ArrayList<>(List.of(""));
        String place = get("eventpos", "Top");
        if (auctionTicks > 0 || auctionShow > 0) {
            lines.add("AUCTION: " + get("item", "Item") + (auctionTicks > 0 ? "  " + auctionTicks / 20 + "s" : "  ENDED"));
            for (var e : top()) { lines.add(e.getKey() + "  " + money(e.getValue())); faces.add(e.getKey()); }
            if (BIDS.isEmpty()) lines.add("Min bid: " + money(number("minbid", "0")));
        } else if (playing != null) {
            lines.add(winner != null ? "Winner: " + winner : playing + " running ...");
            if (playing.equals("Wheel")) {
                String shown = winner != null ? winner : ALIVE.get((gameTicks / 3) % ALIVE.size());
                lines.add(shown); faces.add(shown);
            } else for (String p : ALIVE.subList(0, Math.min(6, ALIVE.size()))) {
                lines.add(p + (playing.equals("Race") ? "  " + (int) Math.min(100, RACE.getOrDefault(p, 0.0) * 100) + "%" : ""));
                faces.add(p);
            }
        } else if (joinTicks > 0) {
            lines.add("GIVEAWAY starts in " + joinTicks / 20 + "s");
            lines.add("Type " + get("command", "!join") + "  (" + PLAYERS.size() + " joined)");
            if (noticeTicks > 0) lines.add(notice);
            if (!get("twitch", "").isEmpty()) lines.add("Twitch: " + get("twitch", ""));
            if (!get("youtube", "").isEmpty()) lines.add("YouTube: " + get("youtube", ""));
        }
        if (!lines.isEmpty()) panel(g, place, 190, lines, faces);
        if (get("profithud", "On").equals("On"))
            panel(g, get("profitpos", "Top left"), 110,
                List.of("Profit: " + money(earned - spent), "Earned: " + money(earned), "Spent: " + money(spent)), List.of());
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
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("donutgiveaway", "hud"), (g, delta) -> hud(g));
    }
}
