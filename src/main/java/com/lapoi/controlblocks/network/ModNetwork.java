package com.lapoi.controlblocks.network;

import com.lapoi.controlblocks.ControlBlocksMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public class ModNetwork
{
    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ControlBlocksMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int packetId = 0;

    public static void register()
    {
        CHANNEL.registerMessage(packetId++,
                SaveScriptPacket.class,
                SaveScriptPacket::encode,
                SaveScriptPacket::new,
                SaveScriptPacket::handle);

        CHANNEL.registerMessage(packetId++,
                SaveModePacket.class,
                SaveModePacket::encode,
                SaveModePacket::new,
                SaveModePacket::handle);

        //add more packets here as needed
    }
}