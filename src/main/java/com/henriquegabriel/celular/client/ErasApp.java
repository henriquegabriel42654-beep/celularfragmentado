package com.henriquegabriel.celular.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** App Eras: linha do tempo do pack. Lê o History Stages (era_1 ... era_7) pelo cliente. */
public class ErasApp implements PhoneApp {
    /** @param id id da era no History Stages (null = era 0, sempre aberta) */
    record Era(String id, String numeral, String name, String boss, String opens) {
    }

    static final List<Era> ERAS = List.of(
            new Era(null, "0", "O Despertar", "",
                    "Superfície, ferro, cobre e prata, Create, Mekanism básico e Ars Nouveau noviço."),
            new Era("era_1", "I", "Fragmento de Ferro", "Ferrous Wroughtnaut",
                    "Floresta do Crepúsculo, diamante, Prudentium e o circuito avançado."),
            new Era("era_2", "II", "Fragmento do Crepúsculo", "Lich do Crepúsculo",
                    "Nether, osso de dragão, Tertium, aeronaves e jetpacks."),
            new Era("era_3", "III", "Fragmento das Chamas", "Netherite Monstrosity",
                    "Aether, netherite, arquimago, Imperium e o circuito de elite."),
            new Era("era_4", "IV", "Fragmento Celeste", "Espírito do Sol",
                    "O Fim, armas rúnicas, Supremium e o circuito final."),
            new Era("era_5", "V", "Fragmento do Vazio", "Dragão do Fim",
                    "Aço de dragão, Fracture Atlas, tinta lendária e teletransporte."),
            new Era("era_6", "VI", "Fragmento Abissal", "Ignis e The Harbinger",
                    "MekaSuit, Meka-Tool, QIO, Prisão Congelada e Acrópole."),
            new Era("era_7", "VII", "O Colapso", "Scylla e Maledictus",
                    "Armas fundidas do Cataclysm, antimatéria e Insanium."));

    private static final int BASE_H = 32;
    private static final int SUMMARY_H = 22;

    private double scroll;
    /** -2 = abrir a próxima era sozinha, -1 = nenhuma, 0.. = a era escolhida. */
    private int selected = -2;

    @Override
    public String title() {
        return "Eras";
    }

    @Override
    public void open() {
        scroll = 0;
        selected = -2;
    }

    @Override
    public void tick() {
    }

    private static int[] states() {
        int[] st = new int[ERAS.size()];
        for (int i = 0; i < st.length; i++) {
            String id = ERAS.get(i).id();
            st[i] = id == null ? StagesBridge.UNLOCKED : StagesBridge.state(id);
        }
        return st;
    }

    private static int nextEra(int[] st) {
        for (int i = 0; i < st.length; i++) {
            if (st[i] == StagesBridge.LOCKED) {
                return i;
            }
        }
        return -1;
    }

    private int expanded(int[] st) {
        return selected == -2 ? nextEra(st) : selected;
    }

    private static List<FormattedCharSequence> opensLines(Font font, Era era, int w) {
        return font.split(Component.literal("Abre: " + era.opens()), (int) ((w - 26) / 0.75f));
    }

    private int rowHeight(Font font, int i, int w, int expanded) {
        if (i != expanded) {
            return BASE_H;
        }
        return BASE_H + opensLines(font, ERAS.get(i), w).size() * 7 + 3;
    }

    @Override
    public void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        int[] st = states();
        boolean known = StagesBridge.available();
        int open = 0;
        for (int s : st) {
            if (s == StagesBridge.UNLOCKED) {
                open++;
            }
        }
        int next = nextEra(st);
        int expanded = expanded(st);

        // Resumo fixo no topo.
        String summary = known ? open + " de " + ERAS.size() + " eras abertas" : "Sem dados de progressão";
        Ui.text(g, font, summary, x + 2, y + 1, 0.85f, 0xFFE6E9F2);
        Ui.rrect(g, x + 2, y + 13, w - 4, 4, 2, 0xFF2A3045);
        if (known) {
            int fill = Math.round((w - 4) * (open / (float) ERAS.size()));
            Ui.rrectGradient(g, x + 2, y + 13, Math.max(4, fill), 4, 2, 0xFF6EE7B7, 0xFF10B981);
        }

        int listY = y + SUMMARY_H;
        int listH = h - SUMMARY_H;
        int total = 0;
        for (int i = 0; i < ERAS.size(); i++) {
            total += rowHeight(font, i, w, expanded);
        }
        double maxScroll = Math.max(0, total - listH);
        scroll = Mth.clamp(scroll, 0, maxScroll);

        g.enableScissor(x, listY, x + w, listY + listH);
        int cy = listY - (int) scroll;
        for (int i = 0; i < ERAS.size(); i++) {
            int rh = rowHeight(font, i, w, expanded);
            if (cy + rh >= listY && cy <= listY + listH) {
                drawRow(g, font, i, st[i], i == next, i == expanded, x, cy, w, rh, i == ERAS.size() - 1);
            }
            cy += rh;
        }
        g.disableScissor();

        if (maxScroll > 0) {
            int thumbH = Math.max(12, (int) (listH * (listH / (double) total)));
            int thumbY = listY + (int) ((listH - thumbH) * (scroll / maxScroll));
            Ui.rrect(g, x + w - 2, thumbY, 2, thumbH, 1, 0x66FFFFFF);
        }
    }

    private static void drawRow(GuiGraphics g, Font font, int i, int state, boolean isNext, boolean isExpanded,
            int x, int y, int w, int rh, boolean last) {
        Era era = ERAS.get(i);
        boolean open = state == StagesBridge.UNLOCKED;

        // Linha que liga as eras.
        if (!last) {
            g.fill(x + 8, y + 16, x + 9, y + rh + 4, open ? 0xFF2F8F6B : 0xFF343A4E);
        }
        // Bolinha de estado.
        int nodeColor;
        if (open) {
            nodeColor = 0xFF34D399;
        } else if (isNext) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 300.0);
            nodeColor = Ui.lerp(0xFF7C3AED, 0xFFC4B5FD, pulse);
        } else {
            nodeColor = 0xFF4B5268;
        }
        Ui.rrect(g, x + 4, y + 6, 9, 9, 4, nodeColor);
        if (open) {
            g.fill(x + 6, y + 10, x + 7, y + 11, 0xFF0B3B2A);
            g.fill(x + 7, y + 11, x + 8, y + 12, 0xFF0B3B2A);
            g.fill(x + 8, y + 10, x + 9, y + 11, 0xFF0B3B2A);
            g.fill(x + 9, y + 9, x + 10, y + 10, 0xFF0B3B2A);
            g.fill(x + 10, y + 8, x + 11, y + 9, 0xFF0B3B2A);
        }

        int titleColor = open ? 0xFFFFFFFF : (isNext ? 0xFFE9DDFF : 0xFF8A93A8);
        float room = w - 24;
        Ui.text(g, font, "ERA " + era.numeral(), x + 19, y + 3, 0.65f, open ? 0xFF6EE7B7 : 0xFF6B7288);
        Ui.text(g, font, Ui.fit(font, era.name(), room, 0.85f), x + 19, y + 11, 0.85f, titleColor);

        String status;
        int statusColor;
        if (era.id() == null) {
            status = "Ponto de partida";
            statusColor = 0xFF6EE7B7;
        } else if (state == StagesBridge.UNKNOWN) {
            status = "Sem dados";
            statusColor = 0xFF6B7288;
        } else if (open) {
            status = era.boss() + " derrotado";
            statusColor = 0xFF6EE7B7;
        } else if (isNext) {
            status = "Derrote " + era.boss();
            statusColor = 0xFFC4B5FD;
        } else {
            status = "Bloqueada";
            statusColor = 0xFF6B7288;
        }
        Ui.text(g, font, Ui.fit(font, status, room, 0.72f), x + 19, y + 21, 0.72f, statusColor);

        if (isExpanded) {
            int ty = y + BASE_H - 1;
            for (FormattedCharSequence line : opensLines(font, era, w)) {
                Ui.text(g, font, line, x + 19, ty, 0.75f, 0xFFA7AFC4);
                ty += 7;
            }
        }
    }

    @Override
    public boolean click(int x, int y, int w, int h, double mouseX, double mouseY) {
        int listY = y + SUMMARY_H;
        if (mouseX < x || mouseX >= x + w || mouseY < listY || mouseY >= y + h) {
            return false;
        }
        Font font = Minecraft.getInstance().font;
        int[] st = states();
        int expanded = expanded(st);
        double cy = listY - scroll;
        for (int i = 0; i < ERAS.size(); i++) {
            int rh = rowHeight(font, i, w, expanded);
            if (mouseY >= cy && mouseY < cy + rh) {
                selected = (i == expanded) ? -1 : i;
                return true;
            }
            cy += rh;
        }
        return false;
    }

    @Override
    public boolean scroll(double amount) {
        scroll -= amount * 18;
        return true;
    }
}
