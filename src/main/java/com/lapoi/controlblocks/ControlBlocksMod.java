package com.lapoi.controlblocks;

import com.lapoi.controlblocks.command.ControlBlocksCommand;
import com.lapoi.controlblocks.config.ServerConfig;
import com.lapoi.controlblocks.network.ModNetwork;
import com.lapoi.controlblocks.block.ControlBlock;
import com.lapoi.controlblocks.blockentity.ModBlockEntities;
import com.mojang.logging.LogUtils;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

@Mod(ControlBlocksMod.MODID)
public class ControlBlocksMod
{
    public static final String MODID = "controlblocks";
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    public static final RegistryObject<Block> CONTROL_BLOCK = BLOCKS.register("control_block", ControlBlock::new);
    public static final RegistryObject<Item> CONTROL_BLOCK_ITEM = ITEMS.register("control_block", () -> new BlockItem(CONTROL_BLOCK.get(), new Item.Properties()));

    // SOME VARIABLES HERE
    public static int MAX_ITERATIONS = 10_000; // MAX ITERATIONS, DEFAULT VALUE
    public static int MAX_SCRIPT_LENGTH = 32_000; // DEFAULT MAX SCRIPT LENGTH
    public static boolean DO_COPY_BEFORE_CRASH = true; // When script is bigger than char limit, will it copy code before exiting editor.

    public ControlBlocksMod(FMLJavaModLoadingContext context)
    {
        IEventBus modEventBus = context.getModEventBus();

        modEventBus.addListener(this::commonSetup);

        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);

        // Register server config for kill switch persistence
        ServerConfig.register();

        MinecraftForge.EVENT_BUS.register(this);
    }

    private void commonSetup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(() -> {
            ModNetwork.register();
        });
        LOGGER.info("Control Blocks mod loading!");
    }

    // Register /controlblocks command
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event)
    {
        ControlBlocksCommand.register(event.getDispatcher());
    }
}
