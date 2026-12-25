package de.carve;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.List;

public class LyricsScreen extends Screen {
    private static final int W = 300, H = 216;
    private static final String[] STEPS = {"XS", "S", "M", "L", "XL"};
    private static String query = "";
    private EditBox input;
    private List<Path> saved = List.of();

    public LyricsScreen() { super(Component.literal("Sky Lyrics")); }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }

    @Override
    protected void init() {
        input = new EditBox(font, left() + 8, top() + 24, W - 70, 16, Component.literal("Song"));
        input.setMaxLength(100);
        input.setValue(query);
        input.setResponder(text -> query = text);
        addRenderableWidget(input);
        saved = Lyrics.saved();
    }

    private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, String text, int color) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + 16;
        CarveVisuals.round(g, x, y, w, 16, hover ? 0xFF333333 : 0xFF222222);
        String cut = font.plainSubstrByWidth(text, w - 6);
        g.text(font, cut, x + (w - font.width(cut)) / 2, y + 4, color, false);
    }

    private static boolean hit(double mx, double my, int x, int y, int w) {
        return mx >= x && mx < x + w && my >= y && my < y + 16;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        int x = left(), y = top();
        CarveVisuals.round(g, x, y, W, H, 0xF0121212);
        g.text(font, "Sky Lyrics", x + 8, y + 9, Settings.wave(0, 255), false);
        String state = Lyrics.title.isEmpty() ? "kein Song" : (Lyrics.playing ? "> " : "|| ") + Lyrics.title;
        String cut = font.plainSubstrByWidth(state, W - 90);
        g.text(font, cut, x + W - 8 - font.width(cut), y + 9, 0xFF9A9A9A, false);
        input.extractRenderState(g, mx, my, delta);
        button(g, mx, my, x + W - 58, y + 24, 50, "Suchen", 0xFFFFFFFF);

        boolean online = !Lyrics.results.isEmpty();
        int count = Math.min(6, online ? Lyrics.results.size() : saved.size());
        for (int i = 0; i < count; i++) {
            String name = online ? Lyrics.results.get(i).title() : saved.get(i).getFileName().toString();
            button(g, mx, my, x + 8, y + 44 + i * 17, W - 16, name, online ? 0xFFFFFFFF : 0xFFB8B8B8);
        }
        if (count == 0) g.text(font, "Songname eingeben oder .lrc nach config/snowvisuals/lyrics", x + 8, y + 48, 0xFF707070, false);
        g.text(font, font.plainSubstrByWidth(Lyrics.status, W - 16), x + 8, y + 148, 0xFF9A9A9A, false);

        button(g, mx, my, x + 8, y + 160, 70, Lyrics.playing ? "Pause" : "Play", Settings.wave(0, 255));
        button(g, mx, my, x + 82, y + 160, 70, "Neustart", 0xFFFFFFFF);
        button(g, mx, my, x + 156, y + 160, 66, "-0.5s", 0xFFFFFFFF);
        button(g, mx, my, x + 226, y + 160, 66, "+0.5s", 0xFFFFFFFF);

        int look = Math.floorMod(Settings.number("lyricsLook", 0), SkyLyrics.LOOKS.length);
        button(g, mx, my, x + 8, y + 178, 140, "Look: " + SkyLyrics.LOOKS[look], SkyLyrics.color(look, 0.5, 255));
        button(g, mx, my, x + 152, y + 178, 140, Settings.number("lyricsFollow", 1) == 1 ? "Folgt dem Blick" : "Fest am Ort", 0xFFFFFFFF);
        button(g, mx, my, x + 8, y + 196, 68, "Größe " + STEPS[Settings.number("lyricsSize", 2)], 0xFFFFFFFF);
        button(g, mx, my, x + 80, y + 196, 68, "Höhe " + STEPS[Settings.number("lyricsHeight", 2)], 0xFFFFFFFF);
        button(g, mx, my, x + 152, y + 196, 68, "Weite " + STEPS[Settings.number("lyricsDistance", 2)], 0xFFFFFFFF);
        button(g, mx, my, x + 224, y + 196, 68, "Zurück", 0xFFFFFFFF);
    }

    private static void cycle(String key, int def, int size) {
        Settings.set(key, Math.floorMod(Settings.number(key, def) + 1, size));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int x = left(), y = top();
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        if (hit(mx, my, x + W - 58, y + 24, 50)) Lyrics.search(query);
        else if (hit(mx, my, x + 8, y + 160, 70)) Lyrics.toggle();
        else if (hit(mx, my, x + 82, y + 160, 70)) Lyrics.restart();
        else if (hit(mx, my, x + 156, y + 160, 66)) Lyrics.nudge(-500);
        else if (hit(mx, my, x + 226, y + 160, 66)) Lyrics.nudge(500);
        else if (hit(mx, my, x + 8, y + 178, 140)) cycle("lyricsLook", 0, SkyLyrics.LOOKS.length);
        else if (hit(mx, my, x + 152, y + 178, 140)) { cycle("lyricsFollow", 1, 2); SkyLyrics.recenter(); }
        else if (hit(mx, my, x + 8, y + 196, 68)) cycle("lyricsSize", 2, 5);
        else if (hit(mx, my, x + 80, y + 196, 68)) cycle("lyricsHeight", 2, 5);
        else if (hit(mx, my, x + 152, y + 196, 68)) cycle("lyricsDistance", 2, 5);
        else if (hit(mx, my, x + 224, y + 196, 68)) onClose();
        else {
            boolean online = !Lyrics.results.isEmpty();
            int count = Math.min(6, online ? Lyrics.results.size() : saved.size());
            for (int i = 0; i < count; i++) {
                if (!hit(mx, my, x + 8, y + 44 + i * 17, W - 16)) continue;
                SkyLyrics.recenter();
                if (online) {
                    Lyrics.choose(Lyrics.results.get(i));
                    Lyrics.results = List.of();
                    saved = Lyrics.saved();
                } else Lyrics.loadFile(saved.get(i));
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER) {
            Lyrics.search(query);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() { minecraft.gui.setScreen(new MenuScreen()); }

    @Override
    public boolean isPauseScreen() { return false; }
}
