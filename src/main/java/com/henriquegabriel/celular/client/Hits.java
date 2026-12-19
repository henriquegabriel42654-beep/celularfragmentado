package com.henriquegabriel.celular.client;

import java.util.ArrayList;
import java.util.List;

/** Áreas clicáveis registradas durante o desenho; o clique procura a de cima para baixo. */
public final class Hits {
    private record Hit(int x, int y, int w, int h, int cx, int cy, int cw, int ch, Runnable action) {
    }

    private final List<Hit> hits = new ArrayList<>();
    private int cx = Integer.MIN_VALUE / 2;
    private int cy = Integer.MIN_VALUE / 2;
    private int cw = Integer.MAX_VALUE;
    private int ch = Integer.MAX_VALUE;

    public void clear() {
        hits.clear();
        cx = Integer.MIN_VALUE / 2;
        cy = Integer.MIN_VALUE / 2;
        cw = Integer.MAX_VALUE;
        ch = Integer.MAX_VALUE;
    }

    /** Só vale clicar dentro deste retângulo (a área visível de uma lista rolável). */
    public void clip(int x, int y, int w, int h) {
        cx = x;
        cy = y;
        cw = w;
        ch = h;
    }

    public void unclip() {
        cx = Integer.MIN_VALUE / 2;
        cy = Integer.MIN_VALUE / 2;
        cw = Integer.MAX_VALUE;
        ch = Integer.MAX_VALUE;
    }

    public void add(int x, int y, int w, int h, Runnable action) {
        hits.add(new Hit(x, y, w, h, cx, cy, cw, ch, action));
    }

    public boolean click(double mx, double my) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h
                    && mx >= h.cx && mx < (long) h.cx + h.cw && my >= h.cy && my < (long) h.cy + h.ch) {
                h.action.run();
                return true;
            }
        }
        return false;
    }

    public boolean over(double mx, double my) {
        for (Hit h : hits) {
            if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h
                    && mx >= h.cx && mx < (long) h.cx + h.cw && my >= h.cy && my < (long) h.cy + h.ch) {
                return true;
            }
        }
        return false;
    }
}
