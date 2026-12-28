package fr.kodistan.interregne.war;

import fr.kodistan.interregne.network.CampsPayload;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
    /** The side of everyone named since the assaults began: the lists drop the dead at once, and the body still has to fall. */
    private static final Int2ObjectMap<Camps.Vue> CONNUS = new Int2ObjectOpenHashMap<>();

    private CampsVus()
    {
    }

    public static void recevoir(final CampsPayload payload)
    {
        if (recu.vide() && !payload.vide())
        {
            CONNUS.clear();
        }
        recu = payload.vide() ? CampsPayload.VIDE : payload;
        for (final int id : recu.allies())
        {
            CONNUS.put(id, Camps.Vue.ALLIE);
        }
        for (final int id : recu.ennemis())
        {
            CONNUS.put(id, Camps.Vue.ENNEMI);
        }
    }

    public static void vider()
    {
        recu = CampsPayload.VIDE;
        joueursEnVue = new IntOpenHashSet();
        CONNUS.clear();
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
        if (CONNUS.isEmpty() || !entity.level().isClientSide)
        {
            return Camps.Vue.RIEN;
        }
        return vue(entity.getId(), entity instanceof LivingEntity living && living.isDeadOrDying());
    }

    /** The side of this entity; one that is falling keeps its last one, even when its death ended the assault. */
    static Camps.Vue vue(final int id, final boolean tombe)
    {
        if (recu.ennemis().contains(id))
        {
            return Camps.Vue.ENNEMI;
        }
        if (recu.allies().contains(id))
        {
            return Camps.Vue.ALLIE;
        }
        return tombe ? CONNUS.getOrDefault(id, Camps.Vue.RIEN) : Camps.Vue.RIEN;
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
