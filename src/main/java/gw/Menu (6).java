package gw;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;

public class Menu extends Screen {
    private static final String[] TABS = {"Giveaway", "Profit", "Auction", "HUD", "Settings", "Animation"};
    private static final String[] COLORS = {"Cyan", "Purple", "Red", "Green", "Gold"};
    private static final int[] HEADER = {0xFF0E7490, 0xFF6D28D9, 0xFFB91C1C, 0xFF15803D, 0xFFB45309};
    private static final String[] BACKGROUNDS = {"Dark", "Black", "Glass"};
    private static final int[] BACK = {0xE0101820, 0xF0000000, 0x80101820};
    private static final String[] PLACES = {"Top left", "Top right", "Bottom left", "Bottom right"};
    private static final String[] EVENTS = {"Top", "Left", "Right"};
    private static final String[] SIZES = {"1", "1.25", "1.5", "0.75"};
    private static final String[] ONOFF = {"On", "Off"};
    private static int tab;
    private final List<String[]> labels = new ArrayList<>();
    private int left, top;
    private static String search = "";
    private final Button[] results = new Button[8];
    private final Item[] found = new Item[8];

    Menu() { super(Component.literal("Giveaway")); }

    @Override
    public boolean isPauseScreen() { return false; }

    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> { action.run(); rebuildWidgets(); }).bounds(x, y, w, 20).build());
    }

    private static int choice(String key, String[] options) {
        return Math.max(0, Arrays.asList(options).indexOf(Mod.get(key, options[0])));
    }

    private void cycle(String label, String key, String[] options, int x, int y) {
        button(label + ": " + options[choice(key, options)], x, y, 200,
            () -> Mod.set(key, options[(choice(key, options) + 1) % options.length]));
    }

    private void field(String key, String label, String fallback, int row) {
        int y = top + 42 + row * 34;
        EditBox box = new EditBox(font, left + 110, y, 200, 16, Component.literal(label));
        box.setMaxLength(32);
        box.setValue(Mod.get(key, fallback));
        box.setResponder(v -> Mod.set(key, v.isBlank() ? fallback : v.trim()));
        addRenderableWidget(box);
        labels.add(new String[] {label, String.valueOf(y - 11)});
    }

    private void input(String key, String label, String fallback, int x, int y, int w) {
        EditBox box = new EditBox(font, x, y, w, 16, Component.literal(label));
        box.setMaxLength(32);
        box.setValue(Mod.get(key, fallback));
        box.setResponder(v -> Mod.set(key, v.isBlank() ? fallback : v.trim()));
        addRenderableWidget(box);
    }

    private void itemSearch() {
        int x = left + 110;
        for (int i = 0; i < results.length; i++) {
            int n = i;
            results[i] = addRenderableWidget(Button.builder(Component.literal(""), b -> {
                Mod.set("item", Mod.itemName(found[n]));
                Mod.set("itemid", BuiltInRegistries.ITEM.getKey(found[n]).toString());
                rebuildWidgets();
            }).bounds(x + (i % 2) * 131, top + 60 + (i / 2) * 21, 129, 20).build());
        }
        EditBox box = new EditBox(font, x, top + 41, 260, 16, Component.literal("Search item"));
        box.setMaxLength(40);
        box.setValue(search);
        box.setResponder(this::filter);
        addRenderableWidget(box);
        filter(search);
    }

    private void filter(String text) {
        search = text;
        String query = text.trim().toLowerCase(Locale.ROOT);
        int n = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (n >= results.length) break;
            if (item == Items.AIR || !Mod.itemName(item).toLowerCase(Locale.ROOT).contains(query)) continue;
            found[n] = item;
            results[n].setMessage(Component.literal("    " + font.plainSubstrByWidth(Mod.itemName(item), 100)));
            results[n++].visible = true;
        }
        while (n < results.length) { found[n] = null; results[n++].visible = false; }
    }

    @Override
    protected void init() {
        left = width / 2 - 190;
        top = height / 2 - 115;
        labels.clear();
        for (int i = 0; i < TABS.length; i++) {
            int n = i;
            button((i == tab ? "> " : "") + TABS[i], left + 6, top + 30 + i * 24, 90, () -> tab = n);
        }
        int x = left + 110, y = top + 200;
        if (tab == 0) {
            field("jointime", "Join time (seconds)", "30", 0);
            field("prize", "Prize (e.g. 500K or 5M)", "0", 1);
            button("Game: " + Mod.GAMES[Mod.mode], x, top + 96, 150, () -> Mod.mode = (Mod.mode + 1) % Mod.GAMES.length);
            button("-20s", x + 154, top + 96, 46, () -> {
                if (Mod.joinTicks > 0) Mod.joinTicks = Math.max(1, Mod.joinTicks - 400);
            });
            button("Test run", x + 204, top + 96, 60, () -> { Mod.testRun(); minecraft.gui.setScreen(null); });
            button("Open giveaway", x, y, 110, Mod::startGiveaway);
            button("Start now", x + 114, y, 80, () -> { Mod.startGame(); minecraft.gui.setScreen(null); });
            button("Cancel", x + 198, y, 60, () -> { Mod.joinTicks = 0; Mod.waiting = false; Mod.playing = Mod.winner = null; Mod.PLAYERS.clear(); });
        } else if (tab == 1) {
            cycle("Profit on screen", "profithud", ONOFF, x, top + 110);
            button("Reset", x, y, 110, () -> Mod.start = Mod.start < 0 ? -1 : Mod.balance);
        } else if (tab == 2) {
            itemSearch();
            String id = Mod.get("itemid", "");
            if (!id.isEmpty()) input("value:" + id, "Value", "0", x, top + 178, 82);
            input("minbid", "Minimum bid", "0", x + 89, top + 178, 82);
            input("auctiontime", "Time (seconds)", "60", x + 178, top + 178, 82);
            button("Start auction", x, y, 110, Mod::startAuction);
            button("Stop", x + 114, y, 70, () -> Mod.auctionTicks = Mod.auctionShow = 0);
        } else if (tab == 3) {
            cycle("Size", "scale", SIZES, x, top + 40);
            cycle("Profit position", "profitpos", PLACES, x, top + 66);
            cycle("Auction/giveaway position", "eventpos", EVENTS, x, top + 92);
            button("Reset giveaway position", x, top + 118, 200, Mod::resetPosition);
        } else if (tab == 5) {
            field("animmin", "Minimum payment (e.g. 1M)", "1M", 0);
            cycle("Animations", "anim", ONOFF, x, top + 66);
            for (int i = 0; i < 3; i++) {
                int factor = (int) Math.pow(10, i);
                button("Test " + (i + 1), x + i * 88, y, 84, () -> {
                    Mod.animate("Test", Math.max(1, Mod.number("animmin", "1M")) * factor);
                    minecraft.gui.setScreen(null);
                });
            }
        } else {
            field("command", "Chat command", "!join", 0);
            field("twitch", "Twitch name", "", 1);
            field("youtube", "YouTube name", "", 2);
            cycle("Color", "color", COLORS, x, top + 140);
            cycle("Background", "background", BACKGROUNDS, x, top + 166);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        Mod.box(g, left, top, 380, 230, BACK[choice("background", BACKGROUNDS)]);
        Mod.box(g, left + 4, top + 4, 372, 20, HEADER[choice("color", COLORS)]);
        g.text(font, "DONUT STREAM  |  " + TABS[tab], left + 12, top + 10, 0xFFFFFFFF);
        int x = left + 110;
        for (String[] l : labels) g.text(font, l[0], x, Integer.parseInt(l[1]), 0xFFAAAAAA);
        if (tab == 0) {
            g.text(font, "Players: " + Mod.PLAYERS.size(), x, top + 122, 0xFFFFD700);
            int i = 0;
            for (String p : Mod.PLAYERS) {
                if (i >= 8) break;
                Mod.face(g, p, x + (i % 2) * 130, top + 134 + (i / 2) * 16, 12);
                g.text(font, p, x + 16 + (i % 2) * 130, top + 136 + (i++ / 2) * 16, 0xFFFFFFFF);
            }
        } else if (tab == 1) {
            g.text(font, "Start: " + (Mod.start < 0 ? "type /bal" : Mod.money(Mod.start)), x, top + 40, 0xFFFFFFFF);
            g.text(font, "Balance: " + Mod.money(Mod.balance), x, top + 56, 0xFF4ADE80);
            g.text(font, "Profit: " + Mod.money(Mod.start < 0 ? 0 : Mod.balance - Mod.start), x, top + 76, 0xFFFFD700);
            g.text(font, "Last $ message:", x, top + 144, 0xFFAAAAAA);
            g.text(font, font.plainSubstrByWidth(Mod.lastMoney, 260), x, top + 158, 0xFFFFFFFF);
        } else if (tab == 2) {
            g.text(font, "Search item", x, top + 30, 0xFFAAAAAA);
            String id = Mod.get("itemid", "");
            if (id.isEmpty()) g.text(font, "Click an item to select it", x, top + 151, 0xFFAAAAAA);
            else {
                g.item(new ItemStack(Mod.item(id)), x, top + 147);
                double value = Mod.number("value:" + id, "0");
                g.text(font, Mod.get("item", "Item") + "  |  " + Mod.money(value), x + 22, top + 151, 0xFFFFD700);
                g.text(font, "Value", x, top + 167, 0xFFAAAAAA);
            }
            g.text(font, "Min bid", x + 89, top + 167, 0xFFAAAAAA);
            g.text(font, "Time (s)", x + 178, top + 167, 0xFFAAAAAA);
        } else if (tab == 5) {
            g.text(font, "Small: from minimum", x, top + 100, 0xFFFFFFFF);
            g.text(font, "Big: 10x minimum", x, top + 116, 0xFFFFD700);
            g.text(font, "Insane: 100x minimum", x, top + 132, 0xFFFF5555);
        }
        super.extractRenderState(g, mx, my, delta);
        for (int i = 0; tab == 2 && i < results.length; i++)
            if (found[i] != null) g.item(new ItemStack(found[i]), results[i].getX() + 2, results[i].getY() + 2);
    }
}
