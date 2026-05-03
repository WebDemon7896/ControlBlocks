package com.lapoi.controlblocks.block;

import com.lapoi.controlblocks.blockentity.ControlBlockEntity;
import com.lapoi.controlblocks.screen.ControlBlockScreen;
import com.lapoi.controlblocks.script.ExecutionMode;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import com.lapoi.controlblocks.blockentity.ModBlockEntities;
import net.minecraft.world.level.block.entity.BlockEntityType;

// This script defines the block.

public class ControlBlock extends BaseEntityBlock
{
    public ControlBlock()
    {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.STONE) // Color on map: Stone
                .strength(-1.0f, 3600000.0f) // Durability
                .requiresCorrectToolForDrops()); // Error if removed.
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state)
    {
        return new ControlBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; } //Renders a block model

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type)
    {
        if (level.isClientSide) return null;
        return createTickerHelper(type, ModBlockEntities.CONTROL_BLOCK_ENTITY.get(),
                (lvl, pos, blockState, be) -> be.tick());
    }

    @Override
    public boolean isSignalSource(BlockState state) { return true; }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction)
    {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof ControlBlockEntity cbe) return cbe.getPowerOutput();
        return 0;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction)
    {
        return getSignal(state, level, pos, direction);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos,
                                net.minecraft.world.level.block.Block block,
                                BlockPos fromPos, boolean isMoving)
    {
        if (level.isClientSide) return;

        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof ControlBlockEntity cbe)) return;

        boolean powered = level.hasNeighborSignal(pos);
        ExecutionMode mode = cbe.getExecutionMode();

        // pulse mode: only fires on rising edge
        if (mode == ExecutionMode.PULSE)
        {
            if (powered && !cbe.wasPowered()) cbe.runScript();
            cbe.setWasPowered(powered);
        }
        else if (mode == ExecutionMode.REDSTONE)
        {
            cbe.setWasPowered(powered);
        }

    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
                                 Player player, InteractionHand hand, BlockHitResult hit)
    {
        if (level.isClientSide)
        {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ControlBlockEntity cbe)
                openScreen(pos, cbe.getScript(), cbe.getExecutionMode(), cbe.getRepeatInterval(), cbe.getBlockName());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @OnlyIn(Dist.CLIENT)
    private void openScreen(BlockPos pos, String script, ExecutionMode mode, int interval, String name)
    {
        Minecraft.getInstance().setScreen(new ControlBlockScreen(pos, script, mode, interval, name));
    }
}