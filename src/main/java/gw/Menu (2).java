package gw;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class Menu extends Screen {
    private static final String[] TABS = {"Giveaway", "Profit", "Auction", "Settings"};
    private static final String[] GAMES = {"Random", "Race", "Wheel", "Sumo"};
    private static final String[][] FIELDS = {{"command", "Chat command", "!join"}, {"twitch", "Twitch name", ""}, {"youtube", "YouTube name", ""}};
    private static final String[] COLORS = {"Cyan", "Purple", "Red", "Green", "Gold"};
    private static final int[] HEADER = {0xFF0E7490, 0xFF6D28D9, 0xFFB91C1C, 0xFF15803D, 0xFFB45309};
    private static final int[] ACCENT = {0xFF22D3EE, 0xFFC4B5FD, 0xFFF87171, 0xFF4ADE80, 0xFFFBBF24};
    private static final String[] BACKGROUNDS = {"Dark", "Black", "Glass"};
    private static final int[] BACK = {0xE0101820, 0xF0000000, 0x80101820};
    private static int tab, mode;
    private final Random random = new Random();
    private final List<String> alive = new ArrayList<>();
    private final Map<String, Double> race = new HashMap<>();
    private String playing, winner;
    private int ticks, left, top;

    Menu() { super(Component.literal("Giveaway")); }

    @Override
    public boolean isPauseScreen() { return false; }

    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).build());
    }

    @Override
    protected void init() {
        left = width / 2 - 190;
        top = height / 2 - 115;
        for (int i = 0; i < TABS.length; i++) {
            int n = i;
            button((i == tab ? "> " : "") + TABS[i], left + 6, top + 30 + i * 24, 90, () -> { tab = n; rebuildWidgets(); });
        }
        int x = left + 110, y = top + 200;
        if (tab == 0) {
            button("Game: " + GAMES[mode], x, y, 110, () -> { mode = (mode + 1) % GAMES.length; rebuildWidgets(); });
            button("Start", x + 114, y, 70, this::start);
            button("Clear", x + 188, y, 70, () -> { Mod.PLAYERS.clear(); alive.clear(); playing = winner = null; });
        } else if (tab == 1) {
            button("Reset", x, y, 110, () -> Mod.earned = Mod.spent = 0);
        } else if (tab == 2) {
            button(Mod.auction ? "Stop auction" : "Start auction", x, y, 130, () -> {
                if (!Mod.auction) { Mod.topBid = 0; Mod.topBidder = "-"; }
                Mod.auction = !Mod.auction;
                rebuildWidgets();
            });
        } else {
            button("Color: " + COLORS[choice("color", COLORS)], x, y, 100, () -> next("color", COLORS));
            button("Background: " + BACKGROUNDS[choice("background", BACKGROUNDS)], x + 104, y, 130, () -> next("background", BACKGROUNDS));
            for (int i = 0; i < FIELDS.length; i++) {
                String[] f = FIELDS[i];
                EditBox box = new EditBox(font, x, top + 42 + i * 40, 200, 18, Component.literal(f[1]));
                box.setMaxLength(32);
                box.setValue(Mod.get(f[0], f[2]));
                box.setResponder(v -> { Mod.CONFIG.setProperty(f[0], v.isBlank() ? f[2] : v.trim()); Mod.save(); });
                addRenderableWidget(box);
            }
        }
    }

    private static int choice(String key, String[] options) {
        return Math.max(0, Arrays.asList(options).indexOf(Mod.get(key, options[0])));
    }

    private void next(String key, String[] options) {
        Mod.CONFIG.setProperty(key, options[(choice(key, options) + 1) % options.length]);
        Mod.save();
        rebuildWidgets();
    }

    private void start() {
        if (Mod.PLAYERS.isEmpty()) return;
        playing = GAMES[mode == 0 ? 1 + random.nextInt(GAMES.length - 1) : mode];
        winner = null;
        ticks = 0;
        alive.clear();
        alive.addAll(Mod.PLAYERS);
        race.clear();
    }

    @Override
    public void tick() {
        if (playing == null || winner != null || alive.isEmpty()) return;
        ticks++;
        if (playing.equals("Race")) {
            for (String p : alive)
                if (race.merge(p, random.nextDouble() * 0.02, Double::sum) >= 1) { winner = p; break; }
        } else if (playing.equals("Sumo")) {
            if (alive.size() > 1 && ticks % Math.max(2, 100 / Mod.PLAYERS.size()) == 0) alive.remove(random.nextInt(alive.size()));
            if (alive.size() == 1) winner = alive.get(0);
        } else if (ticks > 80) winner = alive.get(random.nextInt(alive.size()));
    }

    private void face(GuiGraphicsExtractor g, String name, int x, int y, int size) {
        var info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(name);
        if (info != null) PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(left, top, left + 380, top + 230, BACK[choice("background", BACKGROUNDS)]);
        g.fill(left, top, left + 380, top + 22, HEADER[choice("color", COLORS)]);
        g.fill(left + 101, top + 22, left + 102, top + 230, ACCENT[choice("color", COLORS)]);
        g.text(font, "DONUT STREAM  |  " + TABS[tab], left + 8, top + 7, 0xFFFFFFFF);
        int x = left + 110, y = top + 30;
        if (tab == 0) {
            String head = winner != null ? "Winner: " + winner : playing != null ? playing + " running ..." : "Players: " + Mod.PLAYERS.size();
            g.text(font, head, x, y, 0xFFFFD700);
            if (playing != null && playing.equals("Wheel") && !alive.isEmpty()) {
                String shown = winner != null ? winner : alive.get((ticks / 3) % alive.size());
                face(g, shown, x + 108, y + 40, 48);
                g.centeredText(font, shown, x + 132, y + 96, 0xFFFFFFFF);
            } else {
                int i = 0;
                for (String p : playing == null ? Mod.PLAYERS : alive) {
                    if (i >= 9) break;
                    int move = "Race".equals(playing) ? (int) (Math.min(1, race.getOrDefault(p, 0.0)) * 160) : 0;
                    int row = y + 14 + i++ * 17;
                    face(g, p, x + move, row, 14);
                    g.text(font, p, x + move + 18, row + 3, p.equals(winner) ? 0xFFFFD700 : 0xFFFFFFFF);
                }
            }
        } else if (tab == 1) {
            g.text(font, "Earned: " + Mod.money(Mod.earned), x, y + 10, 0xFF4ADE80);
            g.text(font, "Spent: " + Mod.money(Mod.spent), x, y + 26, 0xFFF87171);
            g.text(font, "Profit: " + Mod.money(Mod.earned - Mod.spent), x, y + 46, 0xFFFFD700);
        } else if (tab == 2) {
            g.text(font, Mod.auction ? "Auction running: highest payment leads" : "Auction is off", x, y + 10, 0xFFFFFFFF);
            g.text(font, "Top bidder: " + Mod.topBidder, x, y + 30, 0xFFFFD700);
            g.text(font, "Bid: " + Mod.money(Mod.topBid), x, y + 46, 0xFF4ADE80);
            face(g, Mod.topBidder, x, y + 64, 32);
        } else {
            for (int i = 0; i < FIELDS.length; i++)
                g.text(font, FIELDS[i][1], x, top + 31 + i * 40, ACCENT[choice("color", COLORS)]);
        }
        super.extractRenderState(g, mx, my, delta);
    }
}
