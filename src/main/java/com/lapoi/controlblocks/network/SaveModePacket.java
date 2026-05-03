package com.lapoi.controlblocks.network;

import com.lapoi.controlblocks.blockentity.ControlBlockEntity;
import com.lapoi.controlblocks.script.ExecutionMode;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SaveModePacket
{
    private final BlockPos pos;
    private final ExecutionMode mode;
    private final int interval;

    public SaveModePacket(BlockPos pos, ExecutionMode mode, int interval)
    {
        this.pos      = pos;
        this.mode     = mode;
        this.interval = interval;
    }

    public SaveModePacket(FriendlyByteBuf buf)
    {
        this.pos      = buf.readBlockPos();
        this.mode     = ExecutionMode.valueOf(buf.readUtf(20));
        this.interval = buf.readInt();
    }

    public void encode(FriendlyByteBuf buf)
    {
        buf.writeBlockPos(pos);
        buf.writeUtf(mode.name(), 20);
        buf.writeInt(interval);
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
                cbe.setExecutionMode(mode);
                cbe.setRepeatInterval(interval);
            }
        });
        context.setPacketHandled(true);
    }
}