package com.lapoi.controlblocks.blockentity;

import com.lapoi.controlblocks.ControlBlocksMod;
import com.lapoi.controlblocks.block.ControlBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlockEntities
{
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ControlBlocksMod.MODID);

    public static final RegistryObject<BlockEntityType<ControlBlockEntity>> CONTROL_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("control_block_entity", () ->
                    BlockEntityType.Builder.of(ControlBlockEntity::new,
                            ControlBlocksMod.CONTROL_BLOCK.get()).build(null));
}