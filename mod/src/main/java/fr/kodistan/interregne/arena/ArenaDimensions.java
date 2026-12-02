package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * One dimension per arena, named interregne:arene_&lt;id&gt; (data/interregne/dimension/).
 */
public final class ArenaDimensions
{
    private static final String PREFIX = "arene_";

    private ArenaDimensions()
    {
    }

    public static boolean isArena(final ResourceKey<Level> dimension)
    {
        final ResourceLocation location = dimension.location();
        return InterregneMod.MODID.equals(location.getNamespace()) && location.getPath().startsWith(PREFIX);
    }

    public static boolean isArena(final LevelAccessor level)
    {
        return level instanceof Level real && isArena(real.dimension());
    }

    public static ResourceKey<Level> key(final ResourceLocation dimension)
    {
        return ResourceKey.create(Registries.DIMENSION, dimension);
    }
}
