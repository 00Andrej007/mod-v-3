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
        "Tornado", "Black Hole", "Trapdoor", "Rocket", "Balloon", "Ghost", "Saw", "Cannon", "Warden");
    static final List<String> RACES = List.of("Race", "Swim", "Space", "Climb", "Ice", "Water Slide");
    private static final List<Fighter> FIGHTERS = new ArrayList<>();
    private static final Random R = new Random();
    private static final double COS = Math.cos(0.45), SIN = Math.sin(0.45), FAR = 500;
    private static final List<String> CAST = List.of("Steve", "Alex", "Ari", "Efe", "Kai", "Makena", "Noor", "Sunny", "Zuri");
    private static final int[] CAST_SKIN = {15, 0, 10, 11, 12, 13, 14, 16, 17};
    private static int small, winTick = -1;
    private static final String HERO = "wild_Andrej007";
    private static double wx, wz, pwx, pwz, wyaw; // the warden
    private static int texSize = 64;
    private static int swing; // warden attack
    private static Fighter victim;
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
        if (Mod.playing.equals("Warden")) wardenTick(out);
        if (Mod.playing.equals("Saiyan Blast") && Mod.winner == null) {
            int t = Mod.gameTicks;
            if (t == 120 || t == 180 || t == 240 || t == 255 || t == 380) Mod.sound(t < 240 ? 0.6f : t == 380 ? 1.8f : 0.5f);
        }
        for (String p : out.keySet()) NEWS.putIfAbsent(p, Mod.gameTicks);
    }

    private static void init() {
        FIGHTERS.clear(); NEWS.clear(); winTick = -1; radius = 90; wx = pwx = 0; wz = pwz = -85; swing = 0; victim = null;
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
            if (!g.equals("Sumo")) { // spread out instead of a circle
                f.x = f.px = -60 + 40 * (i % 4) + R.nextInt(11) - 5;
                f.z = f.pz = -48 + 32 * (i / 4) + R.nextInt(11) - 5;
                f.yaw = 0;
            }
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
                case "Wheel", "Spotlight", "Slots", "Claw", "Crown", "Arrow", "Towers", "Climb" -> room(g, "oak_planks", "stone_bricks", -12);
                default -> { }
            }
            switch (Mod.playing) {
                case "Race", "Swim", "Space", "Climb", "Ice" -> race(g, time);
                case "Water Slide" -> slide(g, time);
                case "Warden" -> ancient(g, out, time);
                case "Saiyan Blast" -> blast(g, slots, lucky, time);
                case "Claw", "Crown", "Arrow", "Towers" -> pick(g, slots, lucky, time);
                case "Wheel" -> wheel(g, slots, lucky, time);
                case "Spotlight" -> spotlight(g, slots, lucky, time);
                default -> {
                    if (OUTS.contains(Mod.playing)) elimination(g, out, time);
                    else reels(g, slots, lucky, time);
                }
            }
        }
        if (!Mod.playing.equals("Saiyan Blast") || Mod.winner != null) ranking(g);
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
            room(g, "blackstone", "blackstone", -40);
            disc(g, 125, -30, 0xFFE25822);
            disc(g, 100, -29, 0xFFFF9A1F);
        } else {
            scenery(g, game);
            platform(g, floor(game), r);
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
        String ground = game.equals("Swim") ? "blue_concrete" : game.equals("Space") ? "obsidian" : game.equals("Ice") ? "packed_ice" : "red_sand";
        room(g, game.equals("Space") ? "end_stone" : "moss_block", game.equals("Space") ? "obsidian" : "oak_planks", -17);
        for (int z = -80; z <= 80; z += 16)
            for (int x = -128; x <= 128; x += 16) block(g, ground, x, -17, z, 16);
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

    // ---------- Minecraft blocks ----------
    private static double[] point(double x, double y, double z) {
        double k = FAR / (FAR - (z * COS + y * SIN)) * scale;
        return new double[] {camX + x * k, camY - (y * COS - z * SIN) * k};
    }

    private static void quad(GuiGraphicsExtractor g, Identifier tex, double[] o, double[] a, double[] b, int shade) {
        double ux = a[0] - o[0], uy = a[1] - o[1], vx = b[0] - o[0], vy = b[1] - o[1];
        if (ux * vy - uy * vx <= 0) return;
        g.pose().pushMatrix();
        g.pose().mul(new Matrix3x2f((float) (ux / 16), (float) (uy / 16), (float) (vx / 16), (float) (vy / 16), (float) o[0], (float) o[1]));
        g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0, 0, 16, 16, 16, 16, 16, 16, shade);
        g.pose().popMatrix();
    }

    private static void block(GuiGraphicsExtractor g, String name, double x, double y, double z, double s) {
        Identifier tex = Identifier.withDefaultNamespace("textures/block/" + name + ".png");
        double a = x - s / 2, b = x + s / 2, c = z - s / 2, d = z + s / 2, t = y + s;
        quad(g, tex, point(a, t, c), point(a, t, d), point(a, y, c), light(z, 150));
        quad(g, tex, point(b, t, d), point(b, t, c), point(b, y, d), light(z, 150));
        quad(g, tex, point(a, t, d), point(b, t, d), point(a, y, d), light(z, 195));
        quad(g, tex, point(a, t, c), point(b, t, c), point(a, t, d), light(z, 255));
    }

    // things further back are darker, which gives depth
    private static int light(double z, int base) {
        int v = (int) (base * Math.max(0.4, Math.min(1, 1 + (z - 40) / 280)));
        return 0xFF000000 | v << 16 | v << 8 | v;
    }

    // a whole landscape: ground to the screen edges and a block wall or hills behind
    private static void room(GuiGraphicsExtractor g, String ground, String wall, double y) {
        Identifier tex = Identifier.withDefaultNamespace("textures/block/" + ground + ".png");
        for (int z = -112; z <= 128; z += 16)
            for (int x = -208; x <= 208; x += 16)
                quad(g, tex, point(x - 8, y, z - 8), point(x + 8, y, z - 8), point(x - 8, y, z + 8), light(z, 255));
        for (int x = -192; x <= 192; x += 16) {
            int high = 2 + Math.floorMod(x / 16 * 5, 4);
            for (int i = 0; i < high; i++) block(g, wall, x, y + i * 16, -120, 16);
        }
    }

    private static void platform(GuiGraphicsExtractor g, String name, double r) {
        for (int z = -88; z <= 88; z += 16)
            for (int x = -88; x <= 88; x += 16)
                if (Math.hypot(x, z) <= r + 8) block(g, name, x, -16, z, 16);
    }

    private static String floor(String game) {
        return switch (game) {
            case "Sumo" -> "sandstone_top";
            case "Bomb" -> "red_sand";
            case "Meteor" -> "netherrack";
            case "UFO" -> "coarse_dirt";
            case "Lightning", "Balloon", "Tornado" -> "moss_block";
            case "Anvil" -> "stone_bricks";
            case "Freeze" -> "snow";
            case "Black Hole" -> "end_stone";
            case "Trapdoor" -> "oak_planks";
            case "Rocket" -> "smooth_stone";
            case "Ghost" -> "soul_sand";
            case "Saw" -> "spruce_planks";
            default -> "sand";
        };
    }

    private static void scenery(GuiGraphicsExtractor g, String game) {
        int sky = switch (game) {
            case "Meteor", "Bomb" -> 0xFF7A1F10;
            case "Black Hole", "UFO" -> 0xFF1A0833;
            case "Ghost", "Lightning", "Tornado" -> 0xFF37474F;
            default -> 0xFF64A8FF;
        };
        g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), sky, 0xFF101820);
        boolean trees = floor(game).equals("moss_block") || game.equals("UFO") || game.equals("Saw");
        String land = trees ? "moss_block" : game.equals("Meteor") || game.equals("Bomb") ? "netherrack"
            : game.equals("Freeze") ? "snow" : game.equals("Black Hole") ? "end_stone" : "coarse_dirt";
        room(g, land, game.equals("Freeze") ? "packed_ice" : land.equals("moss_block") ? "moss_block" : land, -32);
        String deco = game.equals("Meteor") ? "blackstone" : game.equals("Freeze") ? "packed_ice" : game.equals("Black Hole") ? "obsidian" : "cobblestone";
        for (int i = -1; i <= 1; i++) {
            if (i == 0) continue;
            double x = i * 120;
            for (int h = 0; h < 4; h++) block(g, trees ? "oak_log" : deco, x, h * 16 - 16, -70, 16);
            if (trees)
                for (int k = -1; k <= 1; k++) {
                    block(g, "moss_block", x + k * 16, 48, -70, 16);
                    if (k == 0) block(g, "moss_block", x, 64, -70, 16);
                }
        }
    }

    // ---------- Warden in the ancient city ----------
    private static void wardenTick(Map<String, Integer> out) {
        pwx = wx; pwz = wz;
        Fighter prey = null;
        double best = 1e9;
        for (Fighter f : FIGHTERS) {
            f.px = f.x; f.py = f.y; f.pz = f.z;
            if (out.containsKey(f.name)) { f.x += f.vx; f.z += f.vz; f.vy -= 0.8; f.y = Math.max(0, f.y + f.vy); f.vx *= 0.9; f.vz *= 0.9; continue; }
            double dx = f.x - wx, dz = f.z - wz, d = Math.hypot(dx, dz) + 0.01;
            if (d < best) { best = d; prey = f; }
            f.vx = f.vx * 0.85 + dx / d * 0.2 + R.nextGaussian() * 0.5 - f.x * 0.002;
            f.vz = f.vz * 0.85 + dz / d * 0.2 + R.nextGaussian() * 0.5 - f.z * 0.002;
            f.x = Math.max(-90, Math.min(90, f.x + f.vx));
            f.z = Math.max(-70, Math.min(75, f.z + f.vz));
            f.yaw = Math.atan2(f.vx, f.vz);
        }
        if (prey == null || Mod.winner != null || Mod.gameTicks < 40) return;
        if (swing > 0) {
            swing--;
            if (swing == 5 && victim != null && Mod.ALIVE.size() > 1) { // the moment of impact
                Mod.ALIVE.remove(victim.name);
                out.put(victim.name, Mod.gameTicks);
                victim.vx = Math.sin(wyaw) * 7; victim.vz = Math.cos(wyaw) * 7; victim.vy = 8;
                Mod.sound(0.5f);
            }
            return;
        }
        double speed = 1.6 + Mod.gameTicks * 0.006;
        wyaw = Math.atan2(prey.x - wx, prey.z - wz);
        wx += Math.sin(wyaw) * Math.min(speed, best);
        wz += Math.cos(wyaw) * Math.min(speed, best);
        if (best < 22 && Mod.ALIVE.size() > 1) { swing = 12; victim = prey; }
    }

    private static void ancient(GuiGraphicsExtractor g, Map<String, Integer> out, double time) {
        g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), 0xFF02080C, 0xFF07222A);
        room(g, "deepslate_tiles", "deepslate_bricks", 0);
        for (int x = -48; x <= 48; x += 16) // the portal frame
            for (int y = 0; y <= 64; y += 16)
                if (Math.abs(x) == 48 || y == 64) block(g, "reinforced_deepslate_side", x, y, -104, 16);
        for (int x = -120; x <= 120; x += 80) { // pillars with lamps
            for (int y = 0; y < 48; y += 16) block(g, "polished_deepslate", x, y, -72, 16);
            block(g, "glowstone", x, 48, -72, 10);
        }
        for (int i = 0; i < 14; i++)
            block(g, "sculk_catalyst_top", (i * 67) % 192 - 96, -15.5, (i * 41) % 144 - 72, 16);
        double a = Math.min(1, (System.nanoTime() - tickTime) / 50_000_000.0);
        double mx = pwx + (wx - pwx) * a, mz = pwz + (wz - pwz) * a;
        List<Fighter> order = new ArrayList<>(FIGHTERS);
        order.sort((p, q) -> Double.compare(p.z, q.z));
        boolean drawn = false;
        for (Fighter f : order) {
            if (!drawn && f.z > mz) { warden(g, mx, mz, time); drawn = true; }
            double x = f.px + (f.x - f.px) * a, z = f.pz + (f.z - f.pz) * a, y = f.py + (f.y - f.py) * a;
            double run = Math.sin(time * 1.1 + f.x);
            if (out.containsKey(f.name)) figure(g, f.name, x, y + 3, z, f.yaw, -1.5, 0, -2.8, false);
            else figure(g, f.name, x, y, z, f.yaw, 0.25, run, run, true);
        }
        if (!drawn) warden(g, mx, mz, time);
    }

    // uses the game's own warden texture
    private static void warden(GuiGraphicsExtractor g, double x, double z, double time) {
        Identifier tex = Identifier.withDefaultNamespace("textures/entity/warden/warden.png");
        int[] base = project(x, 0, z);
        double k = FAR / (FAR - z * COS) * scale * 1.15;
        double[] pose = {Math.sin(wyaw), Math.cos(wyaw), 0, 1, base[0], base[1], k};
        double step = swing > 0 ? 0 : Math.sin(time * 0.5) * 0.6;
        // attack: arms go up, slam down, come back
        double hit = swing > 6 ? -2.9 * (12 - swing) / 5.0 : swing > 3 ? -0.5 : 0;
        double[][] parts = {
            {0, 23.5, 18, 21, 11, 0, 0, 0, 0},
            {0, 42, 16, 16, 10, 0, 32, 0, 0},
            {-13, 20, 8, 28, 8, 44, 50, swing > 0 ? hit : step, 34},
            {13, 20, 8, 28, 8, 0, 58, swing > 0 ? hit : -step, 34},
            {-6, 6.5, 6, 13, 6, 76, 48, -step, 13},
            {6, 6.5, 6, 13, 6, 76, 76, step, 13}
        };
        Arrays.sort(parts, Comparator.comparingDouble(p -> transform(pose, p[0], p[1], 0, p[7], p[8])[2]));
        texSize = 128;
        for (double[] p : parts) cuboid(g, tex, pose, p, 0, (int) p[5], (int) p[6]);
        texSize = 64;
        if (swing > 0 && swing <= 5) // broken blocks fly around
            for (int i = 0; i < 12; i++) {
                double r = (6 - swing) * 7;
                block(g, "deepslate_tiles", x + Math.sin(wyaw) * 18 + Math.cos(i * 0.52) * r, Math.sin(i * 1.7) * 8 + swing * 3,
                    z + Math.cos(wyaw) * 18 + Math.sin(i * 0.52) * r, 5);
            }
    }

    // ---------- Water slide ----------
    private static double[] track(double p) {
        return new double[] {Math.sin(p * Math.PI * 3) * 55, 85 * (1 - p), -75 + 140 * p};
    }

    private static void slide(GuiGraphicsExtractor g, double time) {
        g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), 0xFF64B5F6, 0xFFB3E5FC);
        for (int y = -16; y < 80; y += 16) block(g, "oak_planks", 0, y, -95, 16);
        room(g, "sand", "sandstone_top", -12);
        disc(g, 60, -8, 0xFF1565C0);
        for (int i = 0; i < 60; i++) {
            double[] p = track(i / 60.0), q = track((i + 1) / 60.0);
            strip(g, p[0] - 30, p[0] + 30, p[2], q[2] + 1, p[1] - 3, 0xFFFFC107);
            strip(g, p[0] - 26, p[0] + 26, p[2], q[2] + 1, p[1] - 2, (i + (int) (time / 2)) % 5 == 0 ? 0xFFB3E5FC : 0xFF29B6F6);
        }
        List<String> riders = new ArrayList<>(Mod.ALIVE);
        riders.sort(Comparator.comparingDouble(n -> Mod.RACE.getOrDefault(n, 0.0)));
        leader = riders.get(riders.size() - 1);
        for (String n : riders) {
            double done = Math.min(1, Mod.RACE.getOrDefault(n, 0.0));
            double[] p = track(done);
            double x = p[0] + (Mod.ALIVE.indexOf(n) - 3.5) * 6;
            figure(g, n, x, p[1] + 2, p[2], Math.cos(done * Math.PI * 3) * 0.8, -1.1, 0, -2.8, true);
            if (Mod.winner == null)
                for (int k = 1; k < 4; k++) ball(g, x + Math.sin(time + k * 2) * 5, p[1] + 3 + k * 2, p[2] - k * 5, 3.5 - k * 0.7, 0xCCFFFFFF);
        }
    }

    // ---------- Saiyan Blast ----------
    private static void say(GuiGraphicsExtractor g, String text, double x, double y, double z) {
        var font = Minecraft.getInstance().font;
        int[] p = project(x, y, z);
        int half = font.width(text) / 2 + 4;
        g.fill(p[0] - half, p[1] - 14, p[0] + half, p[1], 0xF0FFFFFF);
        g.text(font, text, p[0] - half + 4, p[1] - 11, 0xFF101010, false);
    }

    private static void blast(GuiGraphicsExtractor g, List<String> slots, int lucky, double time) {
        int t = Mod.gameTicks, w = g.guiWidth(), h = g.guiHeight();
        String hero = HERO, survivor = slots.get(lucky);
        List<String> crowd = new ArrayList<>(slots);
        crowd.removeIf(hero::equalsIgnoreCase);
        g.fillGradient(0, 0, w, h, t > 120 && t < 300 ? 0xFF2A1650 : 0xFF64A8FF, 0xFFBFE3FF);
        if (t >= 300) { // close-ups: two fail to get up, the third one makes it
            int scene = Math.min(2, (t - 300) / 40), local = t - 300 - scene * 40;
            List<String> others = new ArrayList<>(crowd);
            others.remove(survivor);
            String name = scene < others.size() && scene < 2 ? others.get(scene) : survivor;
            scale = Math.min(w / 100.0, h / 70.0);
            camY = h * 0.8;
            g.fillGradient(0, 0, w, h, 0xFF151515, 0xFF4E4E4E);
            for (int x = -48; x <= 48; x += 16) block(g, "stone", x, -16, 0, 16);
            for (int x = -40; x <= 40; x += 80) block(g, "cobblestone", x, 0, -10, 16);
            boolean stands = scene == 2;
            double up = stands ? Math.min(1, local / 25.0) : local < 25 ? Math.sin(local / 25.0 * Math.PI) * 0.6 : 0;
            double shake = up > 0 && up < 1 ? Math.sin(t * 2.5) * 1.5 : 0;
            figure(g, name, shake, (1 - up) * 3, 0, 0.5, -1.5 * (1 - up), 0, stands && up >= 1 ? -2.8 : -0.4, false);
            say(g, stands && up >= 1 ? name + " SURVIVED!" : name, 0, 42, 0);
            return;
        }
        if (t > 120 && t < 290) { camX += Math.sin(t * 2.7) * 3; camY += Math.cos(t * 3.1) * 2; }
        room(g, "moss_block", "moss_block", 0);
        for (int c = 0; c < 3; c++) // the mountain
            for (int y = 0; y < 48 + c * 24; y += 16) block(g, "stone", 96 + c * 16, y, -6, 16);
        if (t >= 262) {
            ball(g, 92, 24, 4, 16, 0xFF3E3E3E);
            ball(g, 92, 24, 4, 12, 0xFF000000);
        }
        double rise = t < 120 ? 0 : Math.min(12, (t - 120) * 0.4);
        if (t >= 130)
            for (int i = 0; i < 16; i++) {
                double flame = (time * 3 + i * 11) % 45;
                ball(g, -90 + Math.sin(i * 2.4) * (13 - flame / 5), flame, Math.cos(i * 2.4) * 6, 5 - flame / 11, 0x99FFD600);
            }
        figure(g, hero, -90, rise, 0, Math.PI / 2 - 0.5, 0, 0, t >= 180 && t < 300 ? -1.6 : 0, true);
        for (int i = 0; i < crowd.size(); i++) {
            double x = -10 + (i % 5) * 18, z = -14 + (i / 5) * 14, y = 0, tilt = 0;
            double arms = 0, yaw = -Math.PI / 2 + 0.5;
            if (t >= 60 && t < 120) { y = Math.abs(Math.sin(time * 0.8 + i)) * 5; arms = -1.8; }
            if (t >= 245) {
                double fly = Math.min(1, (t - 245 - i % 5) / 18.0);
                if (fly >= 1) continue;
                if (fly > 0) { x += (92 - x) * fly; y = Math.sin(fly * Math.PI) * 15 + 20 * fly; tilt = -fly * 5; arms = -3; }
            }
            figure(g, crowd.get(i), x, y, z, yaw, tilt, 0, arms, false);
        }
        if (t >= 10 && t < 60) say(g, "You have been naughty!", -90, 46, 0);
        if (t >= 65 && t < 120) {
            say(g, "HAHAHA!", 10, 44, 0);
            if (t > 85) say(g, "Sure, noob LOL", 55, 60, 0);
        }
        if (t >= 135 && t < 180) say(g, "SUPER SAIYAN!", -90, 58, 0);
        if (t >= 180 && t < 240) {
            say(g, t < 195 ? "Ka..." : t < 210 ? "Ka... me..." : t < 225 ? "Ka... me... ha..." : "Ka... me... ha... me...", -90, 58, 0);
            ball(g, -72, 20 + rise, 6, 2 + (t - 180) / 10.0 + Math.sin(time), 0xFF40C4FF);
            ball(g, -72, 20 + rise, 6, 1 + (t - 180) / 18.0, 0xFFFFFFFF);
        }
        if (t >= 240 && t < 290) {
            say(g, "HAAAAA!", -90, 58, 0);
            double end = -72 + Math.min(1, (t - 240) / 12.0) * 165;
            for (double x = -72; x <= end; x += 7) ball(g, x, 20 + rise * (92 - x) / 164, 6, 13 + Math.sin(time * 2 + x), 0xCC40C4FF);
            for (double x = -72; x <= end; x += 5) ball(g, x, 20 + rise * (92 - x) / 164, 6, 6, 0xFFFFFFFF);
        }
        if (t >= 288) g.fill(0, 0, w, h, 0xC0FFFFFF);
    }

    private static void climb(GuiGraphicsExtractor g, List<String> lanes, double time) {
        camY = g.guiHeight() * 0.78;
        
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

        // Subtle per-frame movement makes active players feel less static.
        // This is evaluated only while an arena figure is being drawn.
        if (label) {
            double animTime = System.nanoTime() / 1_000_000_000.0;
            double phase = animTime * 7.0 + x * 0.035 + z * 0.045;
            double gait = Math.sin(phase);
            double idle = Math.sin(phase * 0.5 + 1.2);
            legs += gait * 0.16;
            arms -= gait * 0.11;
            y += Math.abs(gait) * 0.35 + idle * 0.12;
            tilt += idle * 0.012;
        }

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
        g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, u, v, w, h, w, h, texSize, texSize, shade);
        g.pose().popMatrix();
    }
}
