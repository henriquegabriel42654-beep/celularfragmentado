package com.henriquegabriel.celular.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Um app do celular. A área de conteúdo é o retângulo (x, y, w, h), já abaixo da barra de título. */
public interface PhoneApp {
    String title();

    /** Chamado logo depois de criar o app, antes de {@link #open()}. */
    default void attach(PhoneHost host) {
    }

    /** Chamado quando o app abre. */
    void open();

    /** Chamado quando o app fecha (voltou para a tela inicial). */
    default void close() {
    }

    /** Voltar (seta ou Esc). Devolve true se o app tratou; false = sair para a tela inicial. */
    default boolean back() {
        return false;
    }

    /** Enter na caixa de texto. */
    default void submit() {
    }

    void tick();

    void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY);

    boolean click(int x, int y, int w, int h, double mouseX, double mouseY);

    boolean scroll(double amount);
}
