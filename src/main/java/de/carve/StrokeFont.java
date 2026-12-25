package de.carve;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Map;

/**
 * A tiny handwritten line font. Every glyph lives on a grid x 0..4 / y 0..6 (baseline 0),
 * strokes are separated by ';', points by ' ', a point is two digits "xy".
 */
final class StrokeFont {
    record Glyph(double width, double[][][] strokes) {}

    private static final Map<Character, Glyph> GLYPHS = new HashMap<>();

    private static void add(char c, String data) {
        String[] strokes = data.split(";");
        double[][][] out = new double[strokes.length][][];
        int width = 0;
        for (int i = 0; i < strokes.length; i++) {
            String[] points = strokes[i].trim().split(" ");
            out[i] = new double[points.length][];
            for (int j = 0; j < points.length; j++) {
                int x = points[j].charAt(0) - '0', y = points[j].charAt(1) - '0';
                width = Math.max(width, x);
                out[i][j] = new double[]{x, y};
            }
        }
        GLYPHS.put(c, new Glyph(width, out));
    }

    static {
        add('A', "00 14 26 34 40;12 32");
        add('B', "00 06 36 45 44 33 03;33 42 41 30 00");
        add('C', "45 36 16 05 01 10 30 41");
        add('D', "00 06 26 44 42 20 00");
        add('E', "46 06 00 40;03 33");
        add('F', "46 06 00;03 33");
        add('G', "45 36 16 05 01 10 30 41 43 23");
        add('H', "00 06;40 46;03 43");
        add('I', "00 06");
        add('J', "36 31 20 10 01");
        add('K', "00 06;46 02;13 40");
        add('L', "06 00 30");
        add('M', "00 06 23 46 40");
        add('N', "00 06 40 46");
        add('O', "16 05 01 10 30 41 45 36 16");
        add('P', "00 06 36 45 44 33 03");
        add('Q', "16 05 01 10 30 41 45 36 16;22 40");
        add('R', "00 06 36 45 44 33 03;23 40");
        add('S', "45 36 16 05 04 13 33 42 41 30 10 01");
        add('T', "06 46;26 20");
        add('U', "06 01 10 30 41 46");
        add('V', "06 20 46");
        add('W', "06 10 24 30 46");
        add('X', "06 40;00 46");
        add('Y', "06 23 46;23 20");
        add('Z', "06 46 00 40");
        add('0', "16 05 01 10 30 41 45 36 16;11 35");
        add('1', "04 26 20;00 40");
        add('2', "05 16 36 45 44 00 40");
        add('3', "05 16 36 45 44 33 13;33 42 41 30 10 01");
        add('4', "30 36 02 42");
        add('5', "46 06 03 33 42 41 30 00");
        add('6', "36 16 04 01 10 30 41 42 33 03");
        add('7', "06 46 10");
        add('8', "13 04 05 16 36 45 44 33 13 02 01 10 30 41 42 33");
        add('9', "43 13 04 05 16 36 45 42 30 10");
        add('.', "00 01");
        add(',', "11 00");
        add('\'', "16 14");
        add('"', "16 14;36 34");
        add('!', "06 02;00 01");
        add('?', "05 16 36 45 44 22 21;20 21");
        add('-', "03 23");
        add('(', "26 14 12 20");
        add(')', "06 14 12 00");
        add(':', "01 02;04 05");
        add(';', "11 00;04 05");
        add('/', "00 46");
        add('&', "40 04 05 16 26 25 02 01 10 20 42");
        add('+', "21 25;03 43");
        add('%', "00 46;05 16;30 41");
        add('~', "21 26 46 44;21 10 00 01 11 21");
    }

    /** Maps typographic characters and accents to what the font can draw. */
    static String clean(String text) {
        String s = text.replace('’', '\'').replace('‘', '\'').replace('“', '"').replace('”', '"')
                .replace('–', '-').replace('—', '-').replace("…", "...").replace('♪', '~').replace('♫', '~')
                .replace("ß", "ss").toUpperCase(java.util.Locale.ROOT);
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == 'Ä' || c == 'Ö' || c == 'Ü' || c == ' ' || GLYPHS.containsKey(c)) out.append(c);
            else {
                for (char d : Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).toCharArray()) {
                    if (GLYPHS.containsKey(d)) out.append(d);
                    else if (Character.getType(d) != Character.NON_SPACING_MARK) out.append('?');
                }
            }
        }
        return out.toString();
    }

    static Glyph glyph(char c) {
        Glyph g = GLYPHS.get(c);
        if (g != null) return g;
        char base = c == 'Ä' ? 'A' : c == 'Ö' ? 'O' : c == 'Ü' ? 'U' : '?';
        Glyph b = GLYPHS.get(base);
        if (base == '?') return b;
        // umlaut: squash the letter and put two dots on top
        double[][][] strokes = new double[b.strokes().length + 2][][];
        for (int i = 0; i < b.strokes().length; i++) {
            strokes[i] = new double[b.strokes()[i].length][];
            for (int j = 0; j < strokes[i].length; j++) {
                strokes[i][j] = new double[]{b.strokes()[i][j][0], b.strokes()[i][j][1] * 0.78};
            }
        }
        strokes[b.strokes().length] = new double[][]{{1, 5.6}, {1, 6.3}};
        strokes[b.strokes().length + 1] = new double[][]{{3, 5.6}, {3, 6.3}};
        g = new Glyph(b.width(), strokes);
        GLYPHS.put(c, g);
        return g;
    }

    /** Width of a word in units of the letter height. */
    static double width(String word) {
        double w = 0;
        for (int i = 0; i < word.length(); i++) w += glyph(word.charAt(i)).width() / 6.0 + 0.26;
        return Math.max(0, w - 0.26);
    }
}
