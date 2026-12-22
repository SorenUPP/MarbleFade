package com.example.marblefadegolem.shared.registry;

import net.minecraft.world.item.ArmorMaterial;
import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.entity.RelicDrop;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The registers every boss files its things in. */
public class ModRegistries {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MarbleFadeGolem.MODID);
    /** A dropped weapon of this mod's, sized and followed as any dropped item is. */
    public static final DeferredHolder<EntityType<?>, EntityType<RelicDrop>> RELIC_DROP = ENTITY_TYPES.register("relic_drop",
            () -> EntityType.Builder.<RelicDrop>of(RelicDrop::new, MobCategory.MISC).sized(0.25F, 0.25F)
                    .clientTrackingRange(6).updateInterval(20).build("relic_drop"));
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, MarbleFadeGolem.MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, MarbleFadeGolem.MODID);
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, MarbleFadeGolem.MODID);
    public static final DeferredRegister<StructureType<?>> STRUCTURES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, MarbleFadeGolem.MODID);
    public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, MarbleFadeGolem.MODID);
    public static final DeferredRegister<StructurePlacementType<?>> STRUCTURE_PLACEMENTS =
            DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, MarbleFadeGolem.MODID);
    public static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, MarbleFadeGolem.MODID);
    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, MarbleFadeGolem.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MarbleFadeGolem.MODID);
}
