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
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public class Mod implements ClientModInitializer {
    static final Set<String> PLAYERS = new LinkedHashSet<>();
    static final Properties CONFIG = new Properties();
    static double earned, spent, topBid;
    static String topBidder = "-";
    static boolean auction;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("donutgiveaway.properties");
    private static final Pattern GOT = Pattern.compile("(\\.?\\w{3,16}) paid you \\$([\\d.,]+)([KMBT]?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAID = Pattern.compile("You paid \\.?\\w{3,16} \\$([\\d.,]+)([KMBT]?)", Pattern.CASE_INSENSITIVE);

    static String get(String key, String fallback) { return CONFIG.getProperty(key, fallback); }

    static void save() {
        try (Writer w = Files.newBufferedWriter(FILE)) { CONFIG.store(w, null); } catch (IOException ignored) { }
    }

    static double amount(String number, String unit) {
        try {
            double value = Double.parseDouble(number.replace(",", "").replaceAll("\\.$", ""));
            int power = unit.isEmpty() ? 0 : "KMBT".indexOf(unit.toUpperCase()) + 1;
            return value * Math.pow(1000, power);
        } catch (NumberFormatException e) { return 0; }
    }

    static String money(double v) {
        String[] units = {"", "K", "M", "B", "T"};
        int i = 0;
        while (Math.abs(v) >= 1000 && i < 4) { v /= 1000; i++; }
        return "$" + Math.round(v * 100) / 100.0 + units[i];
    }

    @Override
    public void onInitializeClient() {
        try (Reader r = Files.newBufferedReader(FILE)) { CONFIG.load(r); } catch (IOException ignored) { }
        KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "Giveaway Menu", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) mc.gui.setScreen(new Menu());
        });
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) { money(msg.getString(), true); join(msg.getString()); } });
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, time) -> join(msg.getString()));
    }

    private static void money(String text, boolean system) {
        if (text.contains(":")) return;
        Matcher in = GOT.matcher(text), out = PAID.matcher(text);
        if (in.find()) {
            double v = amount(in.group(2), in.group(3));
            earned += v;
            if (auction && v > topBid) { topBid = v; topBidder = in.group(1); }
        } else if (out.find()) spent += amount(out.group(1), out.group(2));
    }

    private static void join(String text) {
        String command = Pattern.quote(get("command", "!join"));
        Matcher m = Pattern.compile("(\\.?\\w{3,16})\\s*[:»>]\\s*" + command + "(\\s|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        var connection = Minecraft.getInstance().getConnection();
        if (m.find() && connection != null && connection.getPlayerInfo(m.group(1)) != null)
            PLAYERS.add(m.group(1));
    }
}
