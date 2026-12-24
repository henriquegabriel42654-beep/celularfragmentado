package com.henriquegabriel.celular.client;

import net.minecraft.client.gui.GuiGraphics;

/** Ícones dos apps em pixel art 9x9, desenhados com retângulos (sem textura). */
public enum Glyphs {
    RIFT(
            ".....##..",
            "....##...",
            "...##....",
            "..#####..",
            "....##...",
            "...##....",
            "..##.....",
            ".##......",
            ".#......."),
    ERAS(
            ".......##",
            ".......##",
            ".....####",
            ".....####",
            "...######",
            "...######",
            ".########",
            ".########",
            "#########"),
    CAMERA(
            "..#####..",
            "#########",
            "#.......#",
            "#..###..#",
            "#.#...#.#",
            "#.#...#.#",
            "#..###..#",
            "#.......#",
            "#########"),
    GALLERY(
            "#########",
            "#.......#",
            "#..##...#",
            "#..##...#",
            "#.......#",
            "#...#...#",
            "#..###..#",
            "#.#####.#",
            "#########"),
    CHAT(
            ".#######.",
            "#########",
            "#.......#",
            "#.......#",
            "#########",
            ".#######.",
            "..###....",
            "..##.....",
            "..#......"),
    PHONE(
            "###.....#",
            "####...##",
            "####..###",
            "###..####",
            "###.#####",
            ".########",
            "..#######",
            "...######",
            ".....####");

    private final String[] rows;

    Glyphs(String... rows) {
        this.rows = rows;
    }

    /** Desenha o ícone com o canto de cima à esquerda em (x, y); cada pixel vira um quadrado de {@code pixel}. */
    public void draw(GuiGraphics g, int x, int y, int pixel, int color) {
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            int col = 0;
            while (col < line.length()) {
                if (line.charAt(col) != '#') {
                    col++;
                    continue;
                }
                int start = col;
                while (col < line.length() && line.charAt(col) == '#') {
                    col++;
                }
                g.fill(x + start * pixel, y + row * pixel, x + col * pixel, y + (row + 1) * pixel, color);
            }
        }
    }

    public int size(int pixel) {
        return 9 * pixel;
    }
}
