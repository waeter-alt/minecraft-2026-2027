package fr.kodistan.interregne.client.colony;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.colony.FondationPayload;
import fr.kodistan.interregne.colony.StructuresPayload;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The founding rules as this client knows them (colony/Fondation sends them): the build mode's red line for a town hall,
 * and the tutorial's way out of the city. Without the server's word (an older server, before the login packet) no rule holds:
 * the server still refuses on its own.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ClientFondation
{
    private static FondationLimites.Limites limites = FondationLimites.Limites.AUCUNE;
    private static List<FondationLimites.Centre> villes = List.of();
    private static List<int[]> structures = List.of();

    private ClientFondation()
    {
    }

    public static void set(final FondationPayload payload)
    {
        limites = payload.limites();
        villes = payload.villes();
    }

    public static void structures(final StructuresPayload payload)
    {
        structures = payload.emprises();
    }

    /** Whether this column of the overworld lies in a structure the world came with (a village, a fort), as far as the server told. */
    public static boolean dansUneStructure(final int x, final int z)
    {
        for (final int[] each : structures)
        {
            if (x >= each[0] && z >= each[1] && x <= each[2] && z <= each[3])
            {
                return true;
            }
        }
        return false;
    }

    public static FondationLimites.Limites limites()
    {
        return limites;
    }

    /**
     * Why a town hall may not stand at (x, z) in this level, or null.
     */
    @Nullable
    public static FondationLimites.Refus refus(final Level level, final int x, final int z)
    {
        return FondationLimites.refus(ClientMusic.cityZone(), level.dimension().location().toString(), x, z, villes, limites);
    }

    /**
     * How many blocks the player at (x, z) still has to walk away from the city before founding is allowed, 0 if none.
     */
    public static int resteAvantCite(final Level level, final double x, final double z)
    {
        return FondationLimites.resteAvantCite(ClientMusic.cityZone(), level.dimension().location().toString(), x, z, limites);
    }

    /** How far beyond the Empire's limit this spot lies (FondationLimites.horsEmpire). */
    public static double horsEmpire(final Level level, final double x, final double z)
    {
        return FondationLimites.horsEmpire(ClientMusic.cityZone(), level.dimension().location().toString(), x, z, limites);
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        limites = FondationLimites.Limites.AUCUNE;
        villes = List.of();
        structures = List.of();
    }
}
