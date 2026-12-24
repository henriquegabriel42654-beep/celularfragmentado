package com.henriquegabriel.celular.client;

import com.henriquegabriel.celular.CelularMod;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Entrada do mod só no cliente: liga o modo câmera. */
@Mod(value = CelularMod.MODID, dist = Dist.CLIENT)
public class CelularClient {
    public CelularClient(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(CelularMod.MODID, "camera"), CameraMode::renderOverlay));
        NeoForge.EVENT_BUS.addListener(CameraMode::onInteraction);
        NeoForge.EVENT_BUS.addListener(CameraMode::onClientTick);
        NeoForge.EVENT_BUS.addListener(CameraMode::onScreenOpening);
        NeoForge.EVENT_BUS.addListener(CameraMode::onKey);
        NeoForge.EVENT_BUS.addListener(CameraMode::onRenderFramePost);
        NeoForge.EVENT_BUS.addListener(CallClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(CallClient::onRenderLevel);
    }
}
