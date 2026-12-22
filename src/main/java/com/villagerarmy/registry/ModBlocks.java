package com.villagerarmy.registry;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.block.ArmoryBlock;
import com.villagerarmy.block.ArmoryBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registers the mod's blocks and their block entities. */
public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, VillagerArmy.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, VillagerArmy.MODID);

    /** Where an army keeps its weapons and armor. */
    public static final RegistryObject<ArmoryBlock> ARMORY = BLOCKS.register("armory",
            () -> new ArmoryBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F, 6.0F).sound(SoundType.WOOD)));

    public static final RegistryObject<BlockEntityType<ArmoryBlockEntity>> ARMORY_ENTITY = BLOCK_ENTITIES.register("armory",
            () -> BlockEntityType.Builder.of(ArmoryBlockEntity::new, ARMORY.get()).build(null));

    private ModBlocks() {}
}
