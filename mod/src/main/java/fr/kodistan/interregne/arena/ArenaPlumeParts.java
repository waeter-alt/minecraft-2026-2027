package fr.kodistan.interregne.arena;

import com.mojang.serialization.MapCodec;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Registers the arena's plume particle on its own, so that no shared list of parts has to be edited. */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class ArenaPlumeParts
{
    public static final ParticleType<ArenaPlumeOptions> PLUME = new ParticleType<>(true)
    {
        @Override
        public MapCodec<ArenaPlumeOptions> codec()
        {
            return ArenaPlumeOptions.CODEC;
        }

        @Override
        public StreamCodec<? super RegistryFriendlyByteBuf, ArenaPlumeOptions> streamCodec()
        {
            return ArenaPlumeOptions.STREAM_CODEC;
        }
    };

    private ArenaPlumeParts()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterEvent event)
    {
        event.register(Registries.PARTICLE_TYPE,
          helper -> helper.register(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_plume"), PLUME));
    }
}
