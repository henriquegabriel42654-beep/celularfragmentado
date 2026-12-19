package com.henriquegabriel.celular;

import org.slf4j.Logger;

import com.henriquegabriel.celular.net.Net;
import com.henriquegabriel.celular.server.CelularCommand;
import com.henriquegabriel.celular.server.ServerEvents;
import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(CelularMod.MODID)
public class CelularMod {
    public static final String MODID = "celularfragmentado";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final DeferredItem<PhoneItem> PHONE =
            ITEMS.registerItem("celular", PhoneItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("celular",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + MODID))
                    .icon(() -> PHONE.get().getDefaultInstance())
                    .displayItems((parameters, output) -> output.accept(PHONE.get()))
                    .build());

    public CelularMod(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        TABS.register(modBus);
        modBus.addListener(Net::register);
        container.registerConfig(ModConfig.Type.COMMON, CelularConfig.SPEC);

        NeoForge.EVENT_BUS.addListener(ServerEvents::onStarted);
        NeoForge.EVENT_BUS.addListener(ServerEvents::onStopping);
        NeoForge.EVENT_BUS.addListener(ServerEvents::onTick);
        NeoForge.EVENT_BUS.addListener(ServerEvents::onLogin);
        NeoForge.EVENT_BUS.addListener(ServerEvents::onLogout);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> CelularCommand.register(event.getDispatcher()));
    }
}
