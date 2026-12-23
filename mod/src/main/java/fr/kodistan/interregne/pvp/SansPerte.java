package fr.kodistan.interregne.pvp;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Where a death costs nothing (arenas, dungeons): the dimensions whose type is in the tag
 * data/interregne/tags/dimension_type/sans_perte.json, the only place to declare it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class SansPerte
{
    public static final TagKey<DimensionType> TYPES =
      TagKey.create(Registries.DIMENSION_TYPE, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "sans_perte"));

    private SansPerte()
    {
    }

    public static boolean est(final Level level)
    {
        return level.dimensionTypeRegistration().is(TYPES);
    }

    @SubscribeEvent
    public static void onStarted(final ServerStartedEvent event)
    {
        checkDungeons(event.getServer());
    }

    /** Without a player: after a /reload. */
    @SubscribeEvent
    public static void onReload(final OnDatapackSyncEvent event)
    {
        if (event.getPlayer() == null)
        {
            checkDungeons(event.getPlayerList().getServer());
        }
    }

    /** A dungeon opened without its line in the tag would cost its players their gold and backpacks. */
    private static void checkDungeons(final MinecraftServer server)
    {
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            final PortalConfig.Destination d = def.dungeon() ? PortalConfig.destination(def) : null;
            final ServerLevel level = d == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, d.dimension()));
            if (level != null && !est(level))
            {
                InterregneMod.LOGGER.warn("Cité : {} mène à {}, où l'on perd son or et ses sacs en mourant : ajoute son type de dimension ({}) à "
                  + "data/interregne/tags/dimension_type/sans_perte.json", def.id(), d.dimension(), level.dimensionTypeRegistration().getRegisteredName());
            }
        }
    }
}
