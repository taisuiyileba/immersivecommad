package com.immersivecommad;

import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(Immersivecommad.MODID)
public class Immersivecommad {

    public static final String MODID = "immersivecommad";
    private static final Logger LOGGER = LogUtils.getLogger();

    public Immersivecommad() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        AddMineralCommand.register(event.getDispatcher());
        AddReservoirCommand.register(event.getDispatcher());
        LOGGER.info("ImmersiveCommad commands registered");
    }
}
