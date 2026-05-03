package com.lapoi.controlblocks.network;

import com.lapoi.controlblocks.ControlBlocksMod;
import com.lapoi.controlblocks.blockentity.ControlBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SaveScriptPacket
{
    private final BlockPos pos;
    private final String script;
    private final String blockName;

    public SaveScriptPacket(BlockPos pos, String script, String blockName)
    {
        this.pos       = pos;
        this.script    = script;
        this.blockName = blockName;
    }

    public SaveScriptPacket(FriendlyByteBuf buf)
    {
        this.pos       = buf.readBlockPos();
        this.script    = buf.readUtf(ControlBlocksMod.MAX_SCRIPT_LENGTH);
        this.blockName = buf.readUtf(64);
    }

    public void encode(FriendlyByteBuf buf)
    {
        buf.writeBlockPos(pos);
        buf.writeUtf(script, ControlBlocksMod.MAX_SCRIPT_LENGTH);
        buf.writeUtf(blockName, 64);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx)
    {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() ->
        {
            ServerPlayer player = context.getSender();
            if (player == null) return;

            BlockEntity be = player.level().getBlockEntity(pos);
            if (be instanceof ControlBlockEntity cbe)
            {
                cbe.setScript(script);
                cbe.setBlockName(blockName);
            }
        });
        context.setPacketHandled(true);
    }
}