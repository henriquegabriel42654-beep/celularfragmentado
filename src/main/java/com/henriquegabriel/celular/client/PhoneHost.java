package com.henriquegabriel.celular.client;

import net.minecraft.client.gui.components.EditBox;

/** O que a tela do celular oferece aos apps. */
public interface PhoneHost {
    /** A caixa de texto compartilhada. O app a posiciona e a mostra com {@link SocialUi#input}. */
    EditBox input();

    void toast(String message);
}
