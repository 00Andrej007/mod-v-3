package gw;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.ResolvableProfile;
import org.joml.Matrix3x2f;

// fullscreen 3D giveaway games
final class Arena {
    private static final class Fighter {
        String name;
        double x, y, z, vx, vy, vz, px, py, pz, yaw, tilt;
        int push;
    }

    static final List<String> OUTS = List.of("Sumo", "Bomb", "Lava", "Meteor", "UFO", "Lightning", "Anvil", "Freeze",
        "Tornado", "Black Hole", "Trapdoor", "Rocket", "Balloon", "Ghost", "Saw", "Cannon");
    static final List<String> RACES = List.of("Race", "Swim", "Space", "Climb", "Ice");
    private static final List<Fighter> FIGHTERS = new ArrayList<>();
    private static final Random R = new Random();
    private static final double COS = Math.cos(0.45), SIN = Math.sin(0.45), FAR = 500;
    private static final List<String> CAST = List.of("Steve", "Alex", "Ari", "Efe", "Kai", "Makena", "Noor", "Sunny", "Zuri");
    private static final int[] CAST_SKIN = {15, 0, 10, 11, 12, 13, 14, 16, 17};
    private static int small, winTick = -1;
    private static final Map<String, Integer> NEWS = new LinkedHashMap<>(); // who dropped out, and when
    private static String leader = "";
    private static long tickTime, frameTime;
    private static float shrink;
    private static double radius = 90;
    private static double camX, camY, scale;

    static void tick(Map<String, Integer> out) {
        Minecraft mc = Minecraft.getInstance();
        tickTime = System.nanoTime();
        if (small > 0) small--;
        if (mc.player != null && mc.player.hurtTime > 0) {
            var source = mc.player.getLastDamageSource();
            if (source != null && source.getEntity() instanceof Player && source.getEntity() != mc.player) small = 100;
        }
        if (Mod.playing == null) { FIGHTERS.clear(); NEWS.clear(); winTick = -1; return; }
        if (Mod.gameTicks == 0 && Mod.winner == null) init();
        if (Mod.winner != null && winTick < 0) winTick = Mod.gameTicks;
        if (Mod.playing.equals("Sumo")) sumoTick(out);
        for (String p : out.keySet()) NEWS.putIfAbsent(p, Mod.gameTicks);
    }

    private static void init() {
        FIGHTERS.clear(); NEWS.clear(); winTick = -1; radius = 90;
        String g = Mod.playing;
        if (RACES.contains(g) && Mod.ALIVE.size() > 8) { // 8 lanes, drawn once at the start
            Collections.shuffle(Mod.ALIVE, R);
            Mod.ALIVE.subList(8, Mod.ALIVE.size()).clear();
        }
        if (!OUTS.contains(g)) return;
        if (Mod.ALIVE.size() > 16) { // random finalists, everyone has the same chance
            Collections.shuffle(Mod.ALIVE, R);
            Mod.ALIVE.subList(16, Mod.ALIVE.size()).clear();
        }
        int n = Mod.ALIVE.size();
        for (int i = 0; i < n; i++) {
            Fighter f = new Fighter();
            f.name = Mod.ALIVE.get(i);
            double a = Math.PI * 2 * i / n;
            f.x = f.px = Math.sin(a) * 66;
            f.z = f.pz = Math.cos(a) * 66;
            f.yaw = a + Math.PI;
            FIGHTERS.add(f);
        }
    }

    private static void sumoTick(Map<String, Integer> out) {
        if (Mod.winner == null) radius = Math.max(10, 90 - Math.max(0, Mod.gameTicks - 60) * 0.25);
        for (Fighter f : FIGHTERS) {
            f.px = f.x; f.py = f.y; f.pz = f.z;
            if (f.push > 0) f.push--;
            if (out.containsKey(f.name)) { // falling off the platform
                f.vy -= 0.7; f.tilt -= 0.18;
                f.x += f.vx; f.y += f.vy; f.z += f.vz;
                continue;
            }
            Fighter target = null;
            double best = 1e9;
            for (Fighter o : FIGHTERS) {
                if (o == f || out.containsKey(o.name)) continue;
                double d = Math.hypot(o.x - f.x, o.z - f.z);
                if (d < best) { best = d; target = o; }
            }
            if (target != null) {
                double dx = (target.x - f.x) / (best + 0.01), dz = (target.z - f.z) / (best + 0.01);
                f.yaw = Math.atan2(dx, dz);
                f.vx += dx * 0.45 + R.nextGaussian() * 0.15;
                f.vz += dz * 0.45 + R.nextGaussian() * 0.15;
                if (best < 14) {
                    double force = 1 + R.nextDouble() * 3.5;
                    target.vx += dx * force; target.vz += dz * force;
                    f.vx -= dx; f.vz -= dz;
                    f.push = 6;
                }
            }
            f.vx *= 0.84; f.vz *= 0.84;
            f.x += f.vx; f.z += f.vz;
            double d = Math.hypot(f.x, f.z);
            if (d > radius) {
                if (Mod.ALIVE.size() > 1) {
                    Mod.ALIVE.remove(f.name);
                    out.put(f.name, Mod.gameTicks);
                    f.vy = 3;
                    Mod.sound(0.5f);
                } else { f.x *= radius / d; f.z *= radius / d; }
            }
        }
    }

    static void draw(GuiGraphicsExtractor g, List<String> slots, int lucky, Map<String, Integer> out) {
        int w = g.guiWidth(), h = g.guiHeight();
        long now = System.nanoTime();
        float step = Math.min(1, (now - frameTime) / 150_000_000f);
        frameTime = now;
        shrink += ((small > 0 ? 1 : 0) - shrink) * step;
        float s = 1 - 0.72f * shrink;
        g.pose().pushMatrix();
        g.pose().translate((w - w * s - 4) * shrink, 4 * shrink);
        g.pose().scale(s, s);
        g.fillGradient(0, 0, w, h, 0xF0070B1E, 0xF0301650);
        double time = (System.currentTimeMillis() % 1_000_000) / 50.0;
        for (int i = 0; i < 60; i++) { // stars
            int x = (i * 97) % Math.max(1, w), y = (int) ((i * 53 + time * (0.2 + i % 3 * 0.15)) % Math.max(1, h));
            g.fill(x, y, x + 1 + i % 2, y + 1 + i % 2, 0x80FFFFFF);
        }
        scale = Math.min(w / 260.0, h / 190.0);
        camX = w / 2.0; camY = h * 0.6;
        var font = Minecraft.getInstance().font;
        leader = "";
        if (Mod.winner != null && winTick >= 0 && Mod.gameTicks - winTick > 30) {
            winner(g, w, h, time);
        } else {
            switch (Mod.playing) {
                case "Race", "Swim", "Space", "Climb", "Ice" -> race(g, time);
                case "Claw", "Crown", "Arrow", "Towers" -> pick(g, slots, lucky, time);
                case "Wheel" -> wheel(g, slots, lucky, time);
                case "Spotlight" -> spotlight(g, slots, lucky, time);
                default -> {
                    if (OUTS.contains(Mod.playing)) elimination(g, out, time);
                    else reels(g, slots, lucky, time);
                }
            }
        }
        ranking(g);
        int row = 0; // small red messages, each stays for 3 seconds
        for (var e : NEWS.entrySet())
            if (Mod.gameTicks - e.getValue() < 60) {
                String text = e.getKey() + " is out!";
                int ny = h - 20 - 14 * row++;
                g.fill(6, ny - 3, 14 + font.width(text), ny + 11, 0xD0B91C1C);
                g.text(font, text, 10, ny, 0xFFFFFFFF);
            }
        String title = Mod.winner != null ? "WINNER: " + Mod.winner : Mod.playing.toUpperCase(Locale.ROOT);
        g.pose().pushMatrix();
        g.pose().translate(w / 2f, 8);
        g.pose().scale(2, 2);
        g.text(font, title, -font.width(title) / 2, 0, 0xFFFFD700);
        g.pose().popMatrix();
        if (Mod.number("prize", "0") > 0) {
            String prize = "Prize: " + Mod.money(Mod.number("prize", "0"));
            g.text(font, prize, (w - font.width(prize)) / 2, 30, 0xFF4ADE80);
        }
        g.pose().popMatrix();
    }

    // leaderboard on the right side, in every game
    private static void ranking(GuiGraphicsExtractor g) {
        boolean race = RACES.contains(Mod.playing);
        List<String> list = new ArrayList<>(Mod.ALIVE);
        if (race) list.sort((a, b) -> Double.compare(Mod.RACE.getOrDefault(b, 0.0), Mod.RACE.getOrDefault(a, 0.0)));
        if (Mod.winner != null) { list.remove(Mod.winner); list.add(0, Mod.winner); }
        int alive = list.size();
        List<String> gone = new ArrayList<>(NEWS.keySet());
        Collections.reverse(gone); // dropped out last = better place
        list.addAll(gone);
        int rows = Math.min(10, list.size()), side = g.guiWidth() - 116;
        var font = Minecraft.getInstance().font;
        g.fill(side, 44, side + 112, 62 + rows * 12, 0xC0101820);
        g.text(font, "LEADERBOARD", side + 5, 48, 0xFF55FFFF);
        for (int i = 0; i < rows; i++) {
            String p = list.get(i);
            boolean first = i == 0 && (race || Mod.winner != null);
            boolean placed = race || i >= alive || first; // still fighting = no place yet
            int color = first ? 0xFFFFD700 : NEWS.containsKey(p) ? 0xFFFF7777 : 0xFFFFFFFF;
            g.text(font, (placed ? (i + 1) + ". " : "- ") + font.plainSubstrByWidth(p, 86), side + 5, 60 + i * 12, color);
        }
    }

    private static void winner(GuiGraphicsExtractor g, int w, int h, double time) {
        scale = Math.min(w / 110.0, h / 80.0);
        camY = h * 0.82;
        disc(g, 22, -6, 0xFF8A6D00);
        disc(g, 22, 0, 0xFFFFD700);
        figure(g, Mod.winner, 0, Math.abs(Math.sin(time * 0.25)) * 6, 0, Math.sin(time * 0.05) * 0.9, 0, 0, -2.8 + Math.sin(time * 0.4) * 0.3, false);
        int[] colors = {0xFFFF5555, 0xFF55FF55, 0xFF55FFFF, 0xFFFF55FF, 0xFFFFD700};
        for (int i = 0; i < 100; i++) {
            int x = (int) ((i * 131 + Math.sin(time * 0.1 + i) * 12) % Math.max(1, w));
            int y = (int) ((i * 71 + time * (2 + i % 4)) % Math.max(1, h));
            g.fill(x, y, x + 3, y + 5, colors[i % colors.length]);
        }
    }

    private static void elimination(GuiGraphicsExtractor g, Map<String, Integer> out, double time) {
        String game = Mod.playing;
        boolean sumo = game.equals("Sumo");
        double a = sumo ? Math.min(1, (System.nanoTime() - tickTime) / 50_000_000.0) : 1;
        List<Fighter> order = new ArrayList<>(FIGHTERS);
        order.sort((p, q) -> Double.compare(p.z, q.z));
        for (Fighter f : order) // those falling behind the platform are drawn first
            if (sumo && out.containsKey(f.name) && f.z < 0 && f.y > -150) drawFighter(g, f, a, time);
        double r = sumo ? radius : 88;
        if (game.equals("Lava")) {
            disc(g, 125, -30, 0xFFE25822);
            disc(g, 100, -29, 0xFFFF9A1F);
        } else {
            disc(g, r + 3, -10, 0xFF4A3520);
            disc(g, r + 3, 0, 0xFFFFFFFF);
            disc(g, r, 0, sumo ? 0xFFC9A66B : 0xFF3B4252);
        }
        String holder = null;
        if (game.equals("Bomb") && Mod.winner == null && !Mod.ALIVE.isEmpty())
            holder = Mod.ALIVE.get((Mod.gameTicks / 4) % Math.min(16, Mod.ALIVE.size()));
        for (Fighter f : order) {
            Integer when = out.get(f.name);
            int age = when == null ? -1 : Mod.gameTicks - when;
            if (sumo) {
                if (when == null || (f.z >= 0 && f.y > -150)) drawFighter(g, f, a, time);
                continue;
            }
            if (game.equals("Lava")) {
                double y = age < 0 ? 0 : -age * age * 0.4;
                if (y < -34) continue;
                if (age < 0) { // own stone pillar
                    strip(g, f.x - 10, f.x + 10, f.z - 8, f.z + 8, -8, 0xFF4A4A4A);
                    strip(g, f.x - 10, f.x + 10, f.z - 8, f.z + 8, 0, 0xFF8A8A8A);
                }
                figure(g, f.name, f.x, y, f.z, 0, 0, age < 0 ? 0 : 1, age < 0 ? 0 : -2.8, true);
                continue;
            }
            if (!game.equals("Bomb") && !game.equals("Meteor")) {
                fate(g, game, f, age, time);
                continue;
            }
            boolean meteor = game.equals("Meteor");
            int t = meteor ? age - 6 : age; // meteor needs 6 ticks to arrive
            if (age < 0 || t < 0) {
                figure(g, f.name, f.x, 0, f.z, 0, 0, 0, 0, true);
                if (f.name.equals(holder)) {
                    ball(g, f.x, 46 + Math.sin(time) * 2, f.z, 7, 0xFF111111);
                    ball(g, f.x, 55, f.z, 2.5, (Mod.gameTicks & 2) == 0 ? 0xFFFF3333 : 0xFFFFD700);
                }
                if (age >= 0) ball(g, f.x + (6 - age) * 12, 20 + (6 - age) * 28, f.z, 10, 0xFFFF6A00);
            } else if (t < 25) {
                figure(g, f.name, f.x * (1 + t * 0.07), t * 9 - t * t * 0.3, f.z * (1 + t * 0.07), time * 0.5, -t * 0.4, 0, -2.5, false);
                if (t < 10)
                    for (int i = 0; i < 14; i++)
                        ball(g, f.x + Math.cos(i * 2.4) * t * 4, 14 + Math.sin(i * 1.7) * t * 4, f.z + Math.sin(i * 2.4) * t * 3,
                            Math.max(1, 6 - t * 0.5), i % 2 == 0 ? 0xFFFFAA00 : 0xFFFF4400);
            }
        }
    }

    private static void drawFighter(GuiGraphicsExtractor g, Fighter f, double a, double time) {
        double speed = Math.min(1, Math.hypot(f.vx, f.vz) / 1.5);
        double swing = Math.sin(time * 0.9 + f.yaw * 3) * speed;
        boolean falling = f.y < -0.1 || f.vy != 0;
        figure(g, f.name, f.px + (f.x - f.px) * a, f.py + (f.y - f.py) * a, f.pz + (f.z - f.pz) * a,
            f.yaw, f.tilt, swing, falling ? -2.8 : f.push > 0 ? -1.6 : swing * 0.6, true);
    }

    private static void race(GuiGraphicsExtractor g, double time) {
        List<String> runners = new ArrayList<>(Mod.ALIVE);
        runners.sort((a, b) -> Double.compare(Mod.RACE.getOrDefault(b, 0.0), Mod.RACE.getOrDefault(a, 0.0)));
        leader = Mod.winner != null ? Mod.winner : runners.get(0);
        List<String> lanes = Mod.ALIVE; // same lane from start to finish
        String game = Mod.playing;
        if (game.equals("Climb")) { climb(g, lanes, time); return; }
        int floor = game.equals("Swim") ? 0xFF1565C0 : game.equals("Space") ? 0xFF15103A : game.equals("Ice") ? 0xFFA8DDF0 : 0xFF9C3D2E;
        strip(g, -130, 130, -90, 80, -1, floor);
        for (int i = 0; i <= lanes.size(); i++) strip(g, -130, 130, -82 + i * 20, -81 + i * 20, 0, 0xFFFFFFFF);
        for (int k = 0; k < lanes.size() * 4; k++)
            strip(g, 104 + (k % 2) * 4, 108 + (k % 2) * 4, -82 + k * 5, -77 + k * 5, 0, 0xFFFFFFFF);
        for (int i = 0; i < lanes.size(); i++) {
            String p = lanes.get(i);
            double x = -112 + Math.min(1, Mod.RACE.getOrDefault(p, 0.0)) * 220;
            double swing = Mod.winner == null ? Math.sin(time * 0.9 + i * 2) : 0;
            double z = -72 + i * 20, yaw = Math.PI / 2 - 0.12; // look straight along the lane
            if (game.equals("Swim")) {
                figure(g, p, x, 3, z, yaw, 1.4, swing * 0.5, Mod.winner == null ? time * 0.6 : -2.8, true);
                for (int k = 1; k < 5; k++) ball(g, x - k * 9, 2, z + Math.sin(time + k) * 3, 4 - k * 0.6, 0xFFBBDEFB);
            } else if (game.equals("Space")) {
                double y = 12 + Math.sin(time * 0.2 + i) * 5;
                figure(g, p, x, y, z, yaw, 0.9, 0, -3.1, true);
                for (int k = 1; k < 5; k++) ball(g, x - k * 8, y - k, z, 5 - k, k < 3 ? 0xFFFFEB3B : 0xFFFF5722);
            } else if (game.equals("Ice")) {
                figure(g, p, x, 0, z, yaw + Math.sin(time * 0.15 + i) * 0.5, 0.35, swing * 0.4, -1.2, true);
            } else figure(g, p, x, Math.abs(swing) * 2, z, yaw, 0, swing, -swing, true);
        }
    }

    private static void climb(GuiGraphicsExtractor g, List<String> lanes, double time) {
        camY = g.guiHeight() * 0.78;
        strip(g, -120, 120, -20, 20, -1, 0xFF33691E);
        for (int i = 0; i < lanes.size(); i++) {
            String p = lanes.get(i);
            double x = (i - (lanes.size() - 1) / 2.0) * 28;
            int[] top = project(x, 100, -6), bottom = project(x, 0, -6);
            g.fill(top[0] - 8, top[1], top[0] - 6, bottom[1], 0xFF8D6E63);
            g.fill(top[0] + 6, top[1], top[0] + 8, bottom[1], 0xFF8D6E63);
            for (int y = top[1]; y < bottom[1]; y += 8) g.fill(top[0] - 8, y, top[0] + 8, y + 2, 0xFFA1887F);
            double swing = Mod.winner == null ? Math.sin(time * 0.9 + i * 2) : 0;
            figure(g, p, x, Math.min(1, Mod.RACE.getOrDefault(p, 0.0)) * 80, 0, Math.PI, 0, swing, -2.6 + swing * 0.5, true);
        }
    }

    // the new elimination games; t = ticks since this player dropped out (-1 = still in)
    private static void fate(GuiGraphicsExtractor g, String game, Fighter f, int t, double time) {
        double x = f.x, z = f.z;
        if (t < 0) { figure(g, f.name, x, 0, z, 0, 0, 0, 0, true); return; }
        switch (game) {
            case "UFO" -> {
                if (t > 26) return;
                int[] a = project(x, 95, z), b = project(x, 0, z);
                int half = (int) (9 * scale);
                g.fill(a[0] - half, a[1], a[0] + half, b[1], 0x5566FF99);
                figure(g, f.name, x, t * 3.2, z, t * 0.5, 0, 0, -2.8, false);
                for (int k = -2; k <= 2; k++) ball(g, x + k * 8, 98, z, 9 - Math.abs(k) * 2, 0xFF9E9E9E);
                ball(g, x, 106, z, 6, 0xFF4DD0E1);
            }
            case "Lightning" -> {
                if (t < 6) {
                    int[] b = project(x, 20, z);
                    for (int y = 0, k = 0; y < b[1]; y += 8, k++) {
                        int px = b[0] + (k % 2 == 0 ? -5 : 5);
                        g.fill(px - 2, y, px + 2, y + 9, 0xFFFFF176);
                    }
                    figure(g, f.name, x + (t % 2) * 4 - 2, 0, z, 0, 0, 0.8, -2.5, false);
                } else if (t < 30) {
                    ball(g, x, 3, z, 7, 0xFF212121);
                    ball(g, x, 8 + t, z, 4, 0x99757575);
                }
            }
            case "Anvil" -> {
                double y = Math.max(0, 100 - t * 18);
                if (y > 20) figure(g, f.name, x, 0, z, 0, 0, 0, -2.8, false);
                if (t > 35) return;
                strip(g, x - 11, x + 11, z - 8, z + 8, y + 2, 0xFF263238);
                ball(g, x, y + 8, z, 7, 0xFF37474F);
                ball(g, x - 6, y + 15, z, 6, 0xFF455A64);
                ball(g, x + 6, y + 15, z, 6, 0xFF455A64);
            }
            case "Freeze" -> {
                figure(g, f.name, x, 0, z, 0, 0, 0, -1.4, false);
                int[] a = project(x - 12, 36, z), b = project(x + 12, 0, z);
                g.fill(a[0], a[1], b[0], b[1], 0x7781D4FA);
                g.fill(a[0], a[1], b[0], a[1] + 2, 0xCCFFFFFF);
            }
            case "Tornado" -> {
                if (t > 28) return;
                figure(g, f.name, x + Math.cos(t * 0.7) * t, t * 3, z + Math.sin(t * 0.7) * t, t, -t * 0.2, 0.6, -2.5, false);
                for (int k = 0; k < 14; k++)
                    ball(g, x + Math.cos(time * 0.8 + k) * (4 + k * 1.5), k * 6, z + Math.sin(time * 0.8 + k) * 6, 3 + k * 0.3, 0x99CFD8DC);
            }
            case "Black Hole" -> {
                if (t > 22) return;
                double k = 1 - t / 22.0;
                ball(g, 0, 12, 0, 12 + Math.sin(time) * 2, 0xFF7B1FA2);
                ball(g, 0, 12, 0, 9, 0xFF000000);
                figure(g, f.name, x * k, (1 - k) * 12, z * k, t * 0.8, -t * 0.25, 0.8, -2.8, false);
            }
            case "Trapdoor" -> {
                strip(g, x - 10, x + 10, z - 8, z + 8, 0, 0xFF000000);
                if (t < 8) figure(g, f.name, x, -t * t * 0.6, z, 0, 0, 0.5, -2.8, false);
            }
            case "Rocket" -> {
                if (t > 22) return;
                double y = t * t * 0.4;
                figure(g, f.name, x + Math.sin(t * 2) * 2, y, z, t * 0.3, 0, 0, 0.2, false);
                for (int k = 1; k < 5; k++) ball(g, x, y - k * 7, z, 7 - k, k < 3 ? 0xFFFFEB3B : 0xFFFF5722);
            }
            case "Balloon" -> {
                if (t > 35) return;
                double y = t * 2.5, sway = Math.sin(t * 0.3) * 6;
                figure(g, f.name, x + sway, y, z, sway * 0.1, 0, 0.3, -2.9, false);
                ball(g, x + sway, y + 50, z, 11, 0xFFE53935);
            }
            case "Ghost" -> {
                strip(g, x - 7, x + 7, z - 4, z + 4, 0, 0xFF616161);
                ball(g, x, 8, z, 8, 0xFF9E9E9E);
                if (t < 35) ball(g, x + Math.sin(t * 0.4) * 8, 20 + t * 3, z, 9, 0x99FFFFFF);
            }
            case "Saw" -> {
                int hit = Math.max(0, t - 6);
                if (hit < 20) figure(g, f.name, x + hit * 5, hit * 7 - hit * hit * 0.3, z, 0, -hit * 0.5, 0, -2.5, false);
                if (t < 14) {
                    double sx = x - 60 + t * 10;
                    for (int k = 0; k < 8; k++) ball(g, sx + Math.cos(k * 0.79 + t) * 13, 14 + Math.sin(k * 0.79 + t) * 13, z, 3, 0xFFEEEEEE);
                    ball(g, sx, 14, z, 11, 0xFF90A4AE);
                }
            }
            default -> { // Cannon
                if (t > 22) return;
                double side = x < 0 ? -1 : 1;
                figure(g, f.name, x + side * t * 9, t * 10 - t * t * 0.4, z, t * 0.4, -t * 0.7, 0.5, -3, false);
                if (t < 10) ball(g, x, 12, z, 14 - t, 0xFFFF9800);
            }
        }
    }

    // Claw, Crown, Arrow, Towers: the winner is already drawn, the animation leads to them
    private static void pick(GuiGraphicsExtractor g, List<String> slots, int lucky, double time) {
        String game = Mod.playing;
        int n = slots.size();
        double part = Math.PI * 2 / n;
        double done = Mod.winner != null ? 1 : Math.min(1, Mod.gameTicks / 120.0);
        double ease = 1 - Math.pow(1 - done, 3);
        int lit = (int) Math.round(ease * (n * 4 + lucky)) % n;
        disc(g, 92, -10, 0xFF4A148C);
        disc(g, 92, 0, 0xFF283048);
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < n; i++) order.add(i);
        order.sort(Comparator.comparingDouble(i -> Math.cos(i * part)));
        if (game.equals("Arrow")) {
            double a = (Math.PI * 10 + lucky * part) * ease;
            for (int k = 0; k < 10; k++) ball(g, Math.sin(a) * k * 5, 2, Math.cos(a) * k * 5, k == 9 ? 7 : 3, 0xFFFF5252);
        }
        for (int i : order) {
            double x = Math.sin(i * part) * 74, z = Math.cos(i * part) * 70, y = 0;
            if (game.equals("Towers")) {
                y = (1 - done) * 45 * Math.abs(Math.sin(time * 0.12 + i * 2)) + done * (i == lucky ? 55 : 6);
                for (double h = 0; h < y; h += 6) strip(g, x - 9, x + 9, z - 7, z + 7, h, 0xFF78909C);
                strip(g, x - 9, x + 9, z - 7, z + 7, y, i == lucky && done >= 1 ? 0xFFFFD700 : 0xFFB0BEC5);
            } else if (game.equals("Crown") && i == lit) y = Math.abs(Math.sin(time * 0.6)) * 8;
            else if (game.equals("Claw") && i == lucky && Mod.winner != null) y = Math.min(30, (Mod.gameTicks - 120) * 2);
            figure(g, slots.get(i), x, y, z, 0, 0, 0, y > 0 && !game.equals("Towers") ? -2.8 : 0, true);
            if (game.equals("Crown") && i == lit)
                for (int k = -2; k <= 2; k++) ball(g, x + k * 3.5, y + 44 + (k % 2 == 0 ? 3 : 0), z, 2.5, 0xFFFFD700);
        }
        if (game.equals("Claw")) {
            int i = Mod.winner != null ? lucky : lit;
            double x = Math.sin(i * part) * 74, z = Math.cos(i * part) * 70;
            double y = 38 + (Mod.winner != null ? Math.min(30, (Mod.gameTicks - 120) * 2) : 10);
            int[] a = project(x, y, z);
            g.fill(a[0] - 1, 0, a[0] + 1, a[1], 0xFFCFD8DC);
            for (int k = -1; k <= 1; k += 2) {
                ball(g, x + k * 6, y - 2, z, 3, 0xFFB0BEC5);
                ball(g, x + k * 9, y - 7, z, 2.5, 0xFFB0BEC5);
            }
            ball(g, x, y, z, 4, 0xFF90A4AE);
        }
    }

    private static void wheel(GuiGraphicsExtractor g, List<String> slots, int lucky, double time) {
        int n = slots.size();
        double part = Math.PI * 2 / n;
        double done = Mod.winner != null ? 1 : Math.min(1, Mod.gameTicks / 120.0);
        double turn = (Math.PI * 10 - lucky * part) * (1 - Math.pow(1 - done, 3));
        disc(g, 92, -12, 0xFF6D28D9);
        disc(g, 92, 0, 0xFFFFD700);
        disc(g, 86, 0, 0xFF1F2440);
        strip(g, -10, 10, 58, 92, 0, 0xFFFFFFFF); // the winning spot
        List<int[]> order = new ArrayList<>();
        for (int i = 0; i < n; i++) order.add(new int[] {i});
        order.sort((a, b) -> Double.compare(Math.cos(a[0] * part + turn), Math.cos(b[0] * part + turn)));
        for (int[] o : order) {
            double a = o[0] * part + turn;
            figure(g, slots.get(o[0]), Math.sin(a) * 72, 0, Math.cos(a) * 72, a, 0, 0, 0, true);
        }
    }

    private static void spotlight(GuiGraphicsExtractor g, List<String> slots, int lucky, double time) {
        int n = slots.size();
        double done = Mod.winner != null ? 1 : Math.min(1, Mod.gameTicks / 120.0);
        int lit = (int) Math.round((1 - Math.pow(1 - done, 3)) * (n * 4 + lucky)) % n;
        strip(g, -120, 120, -80, 80, -1, 0xFF252A38);
        for (int i = 0; i < n; i++) {
            double x = -75 + (i % 4) * 50, z = -60 + (i / 4) * 40;
            if (i == lit) {
                strip(g, x - 14, x + 14, z - 12, z + 12, 0, 0xFFFFD700);
                int[] p = project(x, 0, z);
                int half = (int) (12 * scale);
                g.fill(p[0] - half, 0, p[0] + half, p[1], 0x30FFF3A0);
            }
            figure(g, slots.get(i), x, i == lit ? Math.abs(Math.sin(time * 0.6)) * 8 : 0, z, 0, 0, 0, i == lit ? -2.8 : 0, true);
        }
    }

    private static void reels(GuiGraphicsExtractor g, List<String> slots, int lucky, double time) {
        int n = slots.size();
        for (int reel = 0; reel < 3; reel++) {
            double x = -62 + reel * 62;
            double left = Mod.winner != null ? 0 : Math.max(0, 1 - Mod.gameTicks / (60.0 + reel * 30));
            int index = (int) Math.floor(lucky + Math.pow(left, 3) * (25 + reel * 10));
            strip(g, x - 22, x + 22, -18, 18, -10, 0xFF8A6D00);
            strip(g, x - 22, x + 22, -18, 18, 0, left == 0 ? 0xFFFFD700 : 0xFF555B6E);
            figure(g, slots.get(Math.floorMod(index, n)), x, 0, 0, left * left * 40, 0, 0, left == 0 ? -2.8 : 0, true);
        }
    }

    // world position -> {screen x, screen y}
    private static int[] project(double x, double y, double z) {
        double k = FAR / (FAR - (z * COS + y * SIN)) * scale;
        return new int[] {(int) Math.round(camX + x * k), (int) Math.round(camY - (y * COS - z * SIN) * k)};
    }

    // flat rectangle on the floor
    private static void strip(GuiGraphicsExtractor g, double x0, double x1, double z0, double z1, double y, int color) {
        int top = project(0, y, z0)[1], bottom = project(0, y, z1)[1];
        double mid = (z0 + z1) / 2;
        int rows = Math.max(1, (bottom - top) / 3);
        for (int i = 0; i < rows; i++) {
            double z = rows == 1 ? mid : z0 + (z1 - z0) * (i + 0.5) / rows;
            g.fill(project(x0, y, z)[0], top + (bottom - top) * i / rows, project(x1, y, z)[0], top + (bottom - top) * (i + 1) / rows, color);
        }
    }

    private static void disc(GuiGraphicsExtractor g, double r, double y, int color) {
        int parts = 36;
        for (int i = 0; i < parts; i++) {
            double z0 = -r + 2 * r * i / parts, z1 = -r + 2 * r * (i + 1) / parts, m = (z0 + z1) / 2;
            double half = Math.sqrt(Math.max(0, r * r - m * m));
            int[] a = project(-half, y, z0), b = project(half, y, z1);
            g.fill(project(-half, y, m)[0], a[1], project(half, y, m)[0], Math.max(a[1] + 1, b[1]), color);
        }
    }

    private static void ball(GuiGraphicsExtractor g, double x, double y, double z, double r, int color) {
        int[] p = project(x, y, z);
        int size = (int) Math.max(1, r * scale);
        for (int dy = -size; dy <= size; dy += 2) {
            int half = (int) Math.sqrt(size * size - dy * dy);
            g.fill(p[0] - half, p[1] + dy, p[0] + half + 1, p[1] + dy + 2, color);
        }
    }

    // a 3D player made of the real skin: head, hat, body, arms, legs
    private static void figure(GuiGraphicsExtractor g, String name, double x, double y, double z,
                               double yaw, double tilt, double legs, double arms, boolean label) {
        int cast = Mod.PLAYERS.size() == CAST.size() && Mod.PLAYERS.containsAll(CAST) ? CAST.indexOf(name) : -1;
        var skin = cast >= 0 ? DefaultPlayerSkin.get(new UUID(0, CAST_SKIN[cast]))
            : Minecraft.getInstance().playerSkinRenderCache()
                .getOrDefault(ResolvableProfile.createUnresolved(name)).playerSkin();
        Identifier tex = skin.body().texturePath();
        int aw = String.valueOf(skin.model()).equalsIgnoreCase("slim") ? 3 : 4;
        int[] base = project(x, y, z);
        double k = FAR / (FAR - (z * COS + y * SIN)) * scale;
        double[] pose = {Math.sin(yaw), Math.cos(yaw), Math.sin(tilt), Math.cos(tilt), base[0], base[1], k};
        // centre x, centre y, width, height, depth, u, v, limb angle, pivot y
        double[][] parts = {
            {0, 28, 8, 8, 8, 0, 0, 0, 0},
            {0, 18, 8, 12, 4, 16, 16, 0, 0},
            {-4 - aw / 2.0, 18, aw, 12, 4, 40, 16, arms, 22},
            {4 + aw / 2.0, 18, aw, 12, 4, 32, 48, legs == 0 ? arms : -arms, 22},
            {-2, 6, 4, 12, 4, 0, 16, legs * 0.9, 12},
            {2, 6, 4, 12, 4, 16, 48, -legs * 0.9, 12}
        };
        Arrays.sort(parts, Comparator.comparingDouble(p -> transform(pose, p[0], p[1], 0, p[7], p[8])[2]));
        for (double[] p : parts) {
            cuboid(g, tex, pose, p, 0, (int) p[5], (int) p[6]);
            if (p[1] == 28) cuboid(g, tex, pose, p, 0.5, 32, 0); // hat layer
        }
        if (label) {
            var font = Minecraft.getInstance().font;
            double[] head = transform(pose, 0, 36, 0, 0, 0);
            g.text(font, name, (int) head[0] - font.width(name) / 2, (int) head[1] - 10, name.equals(leader) ? 0xFFFFD700 : 0xFFFFFFFF);
        }
    }

    // local point -> {screen x, screen y, depth}
    private static double[] transform(double[] m, double x, double y, double z, double angle, double pivot) {
        if (angle != 0) {
            double c = Math.cos(angle), s = Math.sin(angle), dy = y - pivot, dz = z;
            y = pivot + dy * c - dz * s;
            z = dy * s + dz * c;
        }
        double ty = y * m[3] - z * m[2], tz = y * m[2] + z * m[3];
        double wx = x * m[1] + tz * m[0], wz = -x * m[0] + tz * m[1];
        return new double[] {m[4] + wx * m[6], m[5] - (ty * COS - wz * SIN) * m[6], wz * COS + ty * SIN};
    }

    private static void cuboid(GuiGraphicsExtractor g, Identifier tex, double[] m, double[] p, double grow, int u, int v) {
        double hx = p[2] / 2 + grow, hy = p[3] / 2 + grow, hz = p[4] / 2 + grow;
        int w = (int) p[2], h = (int) p[3], d = (int) p[4];
        face(g, tex, m, p, -hx, hy, hz, 2 * hx, 0, 0, 0, -2 * hy, 0, u + d, v + d, w, h, 0xFFFFFFFF);                 // front
        face(g, tex, m, p, hx, hy, -hz, -2 * hx, 0, 0, 0, -2 * hy, 0, u + 2 * d + w, v + d, w, h, 0xFFB0B0B0);        // back
        face(g, tex, m, p, -hx, hy, -hz, 0, 0, 2 * hz, 0, -2 * hy, 0, u, v + d, d, h, 0xFFC4C4C4);                    // right
        face(g, tex, m, p, hx, hy, hz, 0, 0, -2 * hz, 0, -2 * hy, 0, u + d + w, v + d, d, h, 0xFFC4C4C4);             // left
        face(g, tex, m, p, -hx, hy, -hz, 2 * hx, 0, 0, 0, 0, 2 * hz, u + d, v, w, d, 0xFFFFFFFF);                     // top
        face(g, tex, m, p, -hx, -hy, hz, 2 * hx, 0, 0, 0, 0, -2 * hz, u + d + w, v, w, d, 0xFF909090);                // bottom
    }

    // draws one skin rectangle as a slanted surface, only if it faces the camera
    private static void face(GuiGraphicsExtractor g, Identifier tex, double[] m, double[] p,
                             double ox, double oy, double oz, double ux, double uy, double uz,
                             double vx, double vy, double vz, int u, int v, int w, int h, int shade) {
        ox += p[0]; oy += p[1];
        double[] o = transform(m, ox, oy, oz, p[7], p[8]);
        double[] a = transform(m, ox + ux, oy + uy, oz + uz, p[7], p[8]);
        double[] b = transform(m, ox + vx, oy + vy, oz + vz, p[7], p[8]);
        double uX = a[0] - o[0], uY = a[1] - o[1], vX = b[0] - o[0], vY = b[1] - o[1];
        if (uX * vY - uY * vX <= 0) return;
        g.pose().pushMatrix();
        g.pose().mul(new Matrix3x2f((float) (uX / w), (float) (uY / w), (float) (vX / h), (float) (vY / h), (float) o[0], (float) o[1]));
        g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, u, v, w, h, w, h, 64, 64, shade);
        g.pose().popMatrix();
    }
}
