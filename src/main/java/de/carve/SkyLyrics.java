package de.carve;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** Draws the current lyric line as glowing handwriting on an arc in the sky. */
final class SkyLyrics {
    static final String[] LOOKS = {"Neon Pink", "Theme", "Eigene Farbe", "Mint", "Eis", "Gold", "Regenbogen", "Sunset", "Kreide", "Fett"};
    private static final int[] FIXED = {0xFF4FD8, 0, 0, 0x45F0B0, 0x8FD8FF, 0xFFC94D, 0, 0, 0xF4F4F4, 0xFFFFFF};

    private record Word(String text, double x, double row, double size, long start) {}

    private static double anchor = Double.NaN;
    private static long lastFrame;

    /** Forget the fixed position so the text is placed in front of you again. */
    static void recenter() { anchor = Double.NaN; }

    static int color(int look, double t, int alpha) {
        int rgb = switch (look) {
            case 1 -> Settings.wave(t * 4, 255);
            case 2 -> Settings.rgb(2);
            case 6 -> Color.HSBtoRGB((float) (t * 0.8 + System.currentTimeMillis() % 6000 / 6000.0), 0.55f, 1f);
            case 7 -> Color.HSBtoRGB((float) (0.93 + 0.19 * t), 0.7f, 1f);
            default -> FIXED[look];
        };
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    private static List<Word> layout(String text, long duration, double maxWidth) {
        String[] raw = StrokeFont.clean(text).trim().split("\\s+");
        int chars = 0;
        for (String w : raw) chars += w.length() + 1;
        long span = Math.min((long) (duration * 0.75), 90L * chars + 300);

        List<List<Word>> rows = new ArrayList<>();
        List<Double> widths = new ArrayList<>();
        List<Word> row = new ArrayList<>();
        double x = 0;
        int before = 0;
        for (String w : raw) {
            // short filler words are written smaller, like handwriting
            double size = w.length() <= 3 && raw.length > 2 ? 0.72 : 1.0;
            double width = StrokeFont.width(w) * size;
            if (!row.isEmpty() && x + 0.55 + width > maxWidth) {
                rows.add(row);
                widths.add(x);
                row = new ArrayList<>();
                x = 0;
            }
            if (!row.isEmpty()) x += 0.55;
            row.add(new Word(w, x, 0, size, span * before / Math.max(1, chars)));
            x += width;
            before += w.length() + 1;
        }
        rows.add(row);
        widths.add(x);

        List<Word> out = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            double shift = -widths.get(r) / 2 + (rows.size() > 1 ? (r % 2 == 0 ? -0.6 : 0.6) : 0);
            double y = (rows.size() - 1) / 2.0 - r;
            for (Word w : rows.get(r)) out.add(new Word(w.text(), w.x() + shift, y, w.size(), w.start()));
        }
        return out;
    }

    static void render(Minecraft mc, float partial, long now) {
        if (!Settings.on("Sky Lyrics") || Lyrics.lines.isEmpty()) return;
        double yaw = Math.toRadians(mc.player.getViewYRot(partial));
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        if (Double.isNaN(anchor)) anchor = yaw;
        else if (Settings.number("lyricsFollow", 1) == 1) {
            double diff = Math.IEEEremainder(yaw - anchor, Math.PI * 2);
            // only move once you look clearly away, then glide
            if (Math.abs(diff) > 0.35) anchor += (diff - Math.signum(diff) * 0.35) * Math.min(1, dt * 3);
        }

        long pos = Lyrics.position();
        int index = -1;
        while (index + 1 < Lyrics.lines.size() && Lyrics.lines.get(index + 1).time() <= pos) index++;
        if (index < 0) return;
        Lyrics.Line line = Lyrics.lines.get(index);
        long next = index + 1 < Lyrics.lines.size() ? Lyrics.lines.get(index + 1).time() : line.time() + 6000;
        long duration = Math.min(next - line.time(), 9000), age = pos - line.time();
        if (line.text().isEmpty() || age > duration) return;

        double radius = 16 + Settings.number("lyricsDistance", 2) * 4;
        double height = radius * (0.6 + Settings.number("lyricsSize", 2) * 0.2) / 16;
        double elevation = Math.toRadians(6 + Settings.number("lyricsHeight", 2) * 6);
        int look = Math.floorMod(Settings.number("lyricsLook", 0), LOOKS.length);
        draw(mc.player.getPosition(partial).add(0, 1.6, 0), anchor, radius, height, elevation, look,
                layout(line.text(), duration, radius * 1.2 / height), age, duration);
    }

    private static Vec3 place(Vec3 eye, double center, double radius, double arc, double y) {
        double a = center + arc / radius;
        return eye.add(-Math.sin(a) * radius, y, Math.cos(a) * radius);
    }

    private static void draw(Vec3 eye, double center, double radius, double height, double elevation, int look,
                             List<Word> words, long age, long duration) {
        double fade = Math.min(1, (duration - age) / 350.0);
        double total = 1;
        for (Word w : words) total = Math.max(total, Math.abs(w.x()) * 2 + 1);
        double base = Math.tan(elevation) * radius;
        float scale = (float) (0.8 + Settings.number("lyricsSize", 2) * 0.1);
        float core = (look == 9 ? 5.5f : look == 8 ? 2.0f : 3.0f) * scale;

        for (int n = 0; n < words.size(); n++) {
            Word w = words.get(n);
            double shown = Math.min(1, (age - w.start()) / 320.0);
            if (shown <= 0) continue;
            double rise = Math.pow(1 - shown, 3) * -0.35 + (1 - fade) * 0.5;
            double size = height * w.size();
            double cursor = w.x() * height;
            int count = w.text().length();
            for (int c = 0; c < count; c++) {
                // letters appear one after another
                double letter = Math.max(0, Math.min(1, shown * (count + 1) - c));
                StrokeFont.Glyph glyph = StrokeFont.glyph(w.text().charAt(c));
                double t = (cursor / height + total / 2) / total;
                int alpha = (int) (255 * fade * letter);
                if (alpha > 8) {
                    int stroke = 0;
                    for (double[][] points : glyph.strokes()) {
                        Vec3 last = null;
                        for (int p = 0; p < points.length; p++) {
                            double jitter = look == 8 ? 0.22 : 0.1;
                            int seed = w.text().charAt(c) * 31 + n * 17 + c * 7 + stroke * 5 + p * 3;
                            double gx = points[p][0] / 6 + Math.sin(seed * 12.9) * jitter / 6;
                            double gy = points[p][1] / 6 + Math.sin(seed * 78.2) * jitter / 6;
                            double x = cursor + (gx + gy * 0.16) * size;
                            double bend = Math.sin(x / (total * height) * 3 + System.currentTimeMillis() / 1400.0) * height * 0.08;
                            double y = base + w.row() * height * 1.45 + gy * size + rise * height + bend;
                            Vec3 point = place(eye, center, radius, x, y);
                            if (last != null) segment(last, point, look, t, alpha, core);
                            last = point;
                        }
                        stroke++;
                    }
                }
                cursor += (glyph.width() / 6 + 0.26) * size;
            }
        }
    }

    private static void segment(Vec3 a, Vec3 b, int look, double t, int alpha, float core) {
        if (look != 8 && look != 9) {
            Gizmos.line(a, b, color(look, t, alpha / 9), core * 4.0f);
            Gizmos.line(a, b, color(look, t, alpha / 4), core * 2.2f);
        }
        if (look == 9) Gizmos.line(a, b, color(1, t, alpha / 2), core * 1.8f);
        Gizmos.line(a, b, color(look, t, alpha), core);
    }
}
