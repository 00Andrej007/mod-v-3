package gw;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class Menu extends Screen {
    private static final String[] TABS = {"Giveaway", "Profit", "Auktion", "Einstellungen"};
    private static final String[] GAMES = {"Zufall", "Rennen", "Glücksrad", "Sumo"};
    private static final String[][] FIELDS = {{"command", "Chat-Befehl", "!join"}, {"twitch", "Twitch-Name", ""}, {"youtube", "YouTube-Name", ""}};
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
            button("Spiel: " + GAMES[mode], x, y, 110, () -> { mode = (mode + 1) % GAMES.length; rebuildWidgets(); });
            button("Start", x + 114, y, 70, this::start);
            button("Leeren", x + 188, y, 70, () -> { Mod.PLAYERS.clear(); alive.clear(); playing = winner = null; });
        } else if (tab == 1) {
            button("Zurücksetzen", x, y, 110, () -> Mod.earned = Mod.spent = 0);
        } else if (tab == 2) {
            button(Mod.auction ? "Auktion stoppen" : "Auktion starten", x, y, 130, () -> {
                if (!Mod.auction) { Mod.topBid = 0; Mod.topBidder = "-"; }
                Mod.auction = !Mod.auction;
                rebuildWidgets();
            });
        } else {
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
        if (playing.equals("Rennen")) {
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
        g.fill(left, top, left + 380, top + 230, 0xE0101820);
        g.fill(left, top, left + 380, top + 22, 0xFF0E7490);
        g.fill(left + 101, top + 22, left + 102, top + 230, 0xFF22D3EE);
        g.text(font, "DONUT STREAM  |  " + TABS[tab], left + 8, top + 7, 0xFFFFFFFF);
        int x = left + 110, y = top + 30;
        if (tab == 0) {
            String head = winner != null ? "Gewinner: " + winner : playing != null ? playing + " läuft ..." : "Teilnehmer: " + Mod.PLAYERS.size();
            g.text(font, head, x, y, 0xFFFFD700);
            if (playing != null && playing.equals("Glücksrad") && !alive.isEmpty()) {
                String shown = winner != null ? winner : alive.get((ticks / 3) % alive.size());
                face(g, shown, x + 108, y + 40, 48);
                g.centeredText(font, shown, x + 132, y + 96, 0xFFFFFFFF);
            } else {
                int i = 0;
                for (String p : playing == null ? Mod.PLAYERS : alive) {
                    if (i >= 9) break;
                    int move = "Rennen".equals(playing) ? (int) (Math.min(1, race.getOrDefault(p, 0.0)) * 160) : 0;
                    int row = y + 14 + i++ * 17;
                    face(g, p, x + move, row, 14);
                    g.text(font, p, x + move + 18, row + 3, p.equals(winner) ? 0xFFFFD700 : 0xFFFFFFFF);
                }
            }
        } else if (tab == 1) {
            g.text(font, "Eingenommen: " + Mod.money(Mod.earned), x, y + 10, 0xFF4ADE80);
            g.text(font, "Ausgegeben: " + Mod.money(Mod.spent), x, y + 26, 0xFFF87171);
            g.text(font, "Profit: " + Mod.money(Mod.earned - Mod.spent), x, y + 46, 0xFFFFD700);
        } else if (tab == 2) {
            g.text(font, Mod.auction ? "Auktion läuft: höchste Zahlung führt" : "Auktion ist aus", x, y + 10, 0xFFFFFFFF);
            g.text(font, "Höchstbietender: " + Mod.topBidder, x, y + 30, 0xFFFFD700);
            g.text(font, "Gebot: " + Mod.money(Mod.topBid), x, y + 46, 0xFF4ADE80);
            face(g, Mod.topBidder, x, y + 64, 32);
        } else {
            for (int i = 0; i < FIELDS.length; i++)
                g.text(font, FIELDS[i][1], x, top + 31 + i * 40, 0xFF22D3EE);
        }
        super.extractRenderState(g, mx, my, delta);
    }
}
