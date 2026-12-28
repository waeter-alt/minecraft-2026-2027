package fr.kodistan.interregne.war;

import fr.kodistan.interregne.network.CampsPayload;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Client side: the sides the server last told this player about ({@link CampsPayload}). Lives here, without any client import,
 * because common mixins read it on a dedicated server too; and answers nothing for a server-side entity, since the integrated
 * server shares these fields with the player's client.
 */
public final class CampsVus
{
    private static CampsPayload recu = CampsPayload.VIDE;
    /** Enemy players in plain sight, refreshed every few ticks (client.war.CampsClient). */
    private static IntSet joueursEnVue = new IntOpenHashSet();

    private CampsVus()
    {
    }

    public static void recevoir(final CampsPayload payload)
    {
        recu = payload.vide() ? CampsPayload.VIDE : payload;
    }

    public static void vider()
    {
        recu = CampsPayload.VIDE;
        joueursEnVue = new IntOpenHashSet();
    }

    public static boolean vide()
    {
        return recu.vide();
    }

    public static void voir(final IntSet ennemisEnVue)
    {
        joueursEnVue = ennemisEnVue;
    }

    public static Camps.Vue de(final Entity entity)
    {
        if (recu == CampsPayload.VIDE || !entity.level().isClientSide)
        {
            return Camps.Vue.RIEN;
        }
        return recu.ennemis().contains(entity.getId()) ? Camps.Vue.ENNEMI : recu.allies().contains(entity.getId()) ? Camps.Vue.ALLIE : Camps.Vue.RIEN;
    }

    /** The outline's colour, or null when the entity is on neither side. */
    @Nullable
    public static Integer contour(final Entity entity)
    {
        return switch (de(entity))
        {
            case RIEN -> null;
            case ALLIE -> Camps.ALLIE;
            case ENNEMI -> Camps.ENNEMI;
        };
    }

    /** The colour of the name over its head, or null. */
    @Nullable
    public static Integer nom(final Entity entity)
    {
        return switch (de(entity))
        {
            case RIEN -> null;
            case ALLIE -> Camps.NOM_ALLIE;
            case ENNEMI -> Camps.NOM_ENNEMI;
        };
    }

    /** Whether it has an outline. An enemy player only in plain sight: no seeing each other through walls. */
    public static boolean entoure(final Entity entity)
    {
        return switch (de(entity))
        {
            case RIEN -> false;
            case ALLIE -> true;
            case ENNEMI -> !(entity instanceof Player) || joueursEnVue.contains(entity.getId());
        };
    }

    /** What the banner planted before this town is to the player, or null when he has no side in that assault. */
    @Nullable
    public static Camps.Etendard etendard(final int defenseur)
    {
        return recu.etendards().get(defenseur);
    }
}
