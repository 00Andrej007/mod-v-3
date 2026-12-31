package gw;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class Menu extends Screen {
    private static final String[] MODES = {"Zufall", "Rennen", "Auslosung"};
    private static int mode = 0;
    private final Random random = new Random();
    private final Map<String, Double> race = new LinkedHashMap<>();
    private String playing, winner;
    private int ticks;

    Menu() { super(Component.literal("Giveaway")); }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Spiel: " + MODES[mode]), b -> {
            mode = (mode + 1) % MODES.length;
            b.setMessage(Component.literal("Spiel: " + MODES[mode]));
        }).bounds(width / 2 - 155, height - 30, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Start"), b -> start())
            .bounds(width / 2 - 50, height - 30, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Leeren"), b -> {
            Mod.PLAYERS.clear(); race.clear(); playing = winner = null;
        }).bounds(width / 2 + 55, height - 30, 100, 20).build());
    }

    private void start() {
        if (Mod.PLAYERS.isEmpty()) return;
        playing = MODES[mode == 0 ? 1 + random.nextInt(2) : mode];
        winner = null;
        ticks = 0;
        race.clear();
        Mod.PLAYERS.forEach(p -> race.put(p, 0.0));
    }

    @Override
    public void tick() {
        if (playing == null || winner != null) return;
        ticks++;
        if (playing.equals("Rennen")) {
            List<String> done = new ArrayList<>();
            race.replaceAll((p, v) -> v + random.nextDouble() * 0.02);
            race.forEach((p, v) -> { if (v >= 1) done.add(p); });
            if (!done.isEmpty()) winner = done.get(random.nextInt(done.size()));
        } else if (ticks > 60) {
            List<String> all = new ArrayList<>(race.keySet());
            winner = all.get(random.nextInt(all.size()));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        String head = winner != null ? "Gewinner: " + winner
            : playing != null ? playing + " läuft ..." : "Teilnehmer: " + Mod.PLAYERS.size();
        g.centeredText(font, head, width / 2, 10, 0xFFFFD700);
        int max = Math.max(1, (height - 70) / 18), i = 0;
        for (String p : Mod.PLAYERS) {
            if (i >= max) break;
            boolean racing = "Rennen".equals(playing);
            int x = 20 + (racing ? (int) (Math.min(1, race.getOrDefault(p, 0.0)) * (width - 140)) : 0);
            int y = 28 + i++ * 18;
            var info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(p);
            if (info != null) PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, 16);
            g.text(font, p, x + 20, y + 4, p.equals(winner) ? 0xFFFFD700 : 0xFFFFFFFF);
        }
    }
}
