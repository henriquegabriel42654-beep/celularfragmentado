package com.henriquegabriel.celular.net;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.henriquegabriel.celular.CelularMod;
import com.henriquegabriel.celular.net.RiftListPayload.RiftInfo;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Lado do servidor do app Fendas. Procura as entidades {@code fendasdocolapso:fenda} carregadas na dimensão
 * do jogador. Usa reflexão para ler o tipo, então não depende do mod Fendas do Colapso na compilação.
 */
public final class RiftRadar {
    private static final ResourceLocation RIFT_ID = ResourceLocation.fromNamespaceAndPath("fendasdocolapso", "fenda");
    private static final int MAX_RIFTS = 32;
    private static final int DEFAULT_COLOR = 0xB07CFF;

    /** Um pedido por jogador a cada segundo, para o celular aberto não pesar no servidor. */
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();

    private static boolean reflectionResolved;
    private static Method getRiftType;
    private static Method isTerritory;

    private RiftRadar() {
    }

    public static void handle(RequestRiftsPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        Long last = LAST_REQUEST.get(player.getUUID());
        if (last != null && now >= last && now - last < 20) {
            return;
        }
        LAST_REQUEST.put(player.getUUID(), now);
        context.reply(find(player));
    }

    private static RiftListPayload find(ServerPlayer player) {
        Optional<EntityType<?>> type = BuiltInRegistries.ENTITY_TYPE.getOptional(RIFT_ID);
        if (type.isEmpty()) {
            return new RiftListPayload(false, List.of());
        }
        ServerLevel level = player.serverLevel();
        List<Entity> found = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity.getType() == type.get() && entity.isAlive()) {
                found.add(entity);
            }
        }
        found.sort(Comparator.comparingDouble(e -> player.distanceToSqr(e)));

        List<RiftInfo> out = new ArrayList<>();
        for (Entity entity : found) {
            if (out.size() >= MAX_RIFTS) {
                break;
            }
            out.add(describe(entity));
        }
        return new RiftListPayload(true, out);
    }

    private static RiftInfo describe(Entity entity) {
        String name = "Fenda";
        int color = DEFAULT_COLOR;
        boolean territory = false;
        resolve(entity.getClass());
        try {
            if (getRiftType != null) {
                Object riftType = getRiftType.invoke(entity);
                if (riftType != null) {
                    Class<?> typeClass = riftType.getClass();
                    Object display = readField(typeClass, riftType, "displayName");
                    if (display instanceof String s && !s.isEmpty()) {
                        name = s;
                    }
                    Object code = readField(typeClass, riftType, "color");
                    if (code instanceof String s && s.length() >= 2) {
                        ChatFormatting formatting = ChatFormatting.getByCode(s.charAt(1));
                        if (formatting != null && formatting.getColor() != null) {
                            color = formatting.getColor();
                        }
                    }
                }
            }
            if (isTerritory != null) {
                Object result = isTerritory.invoke(entity);
                territory = result instanceof Boolean b && b;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            CelularMod.LOGGER.debug("Não consegui ler os dados da fenda por reflexão", e);
        }
        return new RiftInfo(entity.getBlockX(), entity.getBlockY(), entity.getBlockZ(), name, color, territory);
    }

    private static Object readField(Class<?> clazz, Object target, String field) throws ReflectiveOperationException {
        Field f = clazz.getField(field);
        return f.get(target);
    }

    private static void resolve(Class<?> entityClass) {
        if (reflectionResolved) {
            return;
        }
        reflectionResolved = true;
        try {
            getRiftType = entityClass.getMethod("getRiftType");
            isTerritory = entityClass.getMethod("isTerritory");
        } catch (NoSuchMethodException e) {
            CelularMod.LOGGER.warn("A fenda não tem getRiftType/isTerritory; o app Fendas vai mostrar só o básico.");
        }
    }
}
