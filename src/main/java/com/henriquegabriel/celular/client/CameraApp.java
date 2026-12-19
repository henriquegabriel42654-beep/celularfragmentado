package com.henriquegabriel.celular.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Abrir o app Câmera fecha o celular e liga o modo câmera. */
public class CameraApp implements PhoneApp {
    @Override
    public String title() {
        return "Câmera";
    }

    @Override
    public void open() {
        CameraMode.enter();
    }

    @Override
    public void tick() {
    }

    @Override
    public void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
    }

    @Override
    public boolean click(int x, int y, int w, int h, double mouseX, double mouseY) {
        return false;
    }

    @Override
    public boolean scroll(double amount) {
        return false;
    }
}
