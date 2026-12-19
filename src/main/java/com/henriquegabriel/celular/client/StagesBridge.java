package com.henriquegabriel.celular.client;

import java.lang.reflect.Method;

import com.henriquegabriel.celular.CelularMod;

import net.neoforged.fml.ModList;

/**
 * Ponte para o History Stages, por reflexão, para o celular compilar e funcionar sem ele.
 * Usa {@code ClientStages.isUnlockedGlobal(String)}, que responde com o que o servidor sincronizou.
 */
public final class StagesBridge {
    public static final int UNKNOWN = -1;
    public static final int LOCKED = 0;
    public static final int UNLOCKED = 1;

    private static boolean resolved;
    private static Method isUnlockedGlobal;

    private StagesBridge() {
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!ModList.get().isLoaded("historystages")) {
            return;
        }
        try {
            Class<?> clazz = Class.forName("net.bananemdnsa.historystages.api.client.ClientStages", false,
                    StagesBridge.class.getClassLoader());
            isUnlockedGlobal = clazz.getMethod("isUnlockedGlobal", String.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            CelularMod.LOGGER.warn("Não achei a API do History Stages; o app Eras vai ficar sem dados.", e);
        }
    }

    public static boolean available() {
        resolve();
        return isUnlockedGlobal != null;
    }

    /** {@link #UNLOCKED}, {@link #LOCKED} ou {@link #UNKNOWN} se o History Stages não responde. */
    public static int state(String stageId) {
        resolve();
        if (isUnlockedGlobal == null) {
            return UNKNOWN;
        }
        try {
            Object result = isUnlockedGlobal.invoke(null, stageId);
            return result instanceof Boolean b && b ? UNLOCKED : LOCKED;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return UNKNOWN;
        }
    }
}
