package com.henriquegabriel.celular.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Um app do celular. A área de conteúdo é o retângulo (x, y, w, h), já abaixo da barra de título. */
public interface PhoneApp {
    String title();

    /** Chamado quando o app abre. */
    void open();

    void tick();

    void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY);

    boolean click(int x, int y, int w, int h, double mouseX, double mouseY);

    boolean scroll(double amount);
}
