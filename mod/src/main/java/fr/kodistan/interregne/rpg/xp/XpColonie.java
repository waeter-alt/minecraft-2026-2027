package fr.kodistan.interregne.rpg.xp;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.rpg.RpgCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Skill tree (K) XP earned through the colony (docs/rpg-xp.md). The rules here name no Puffish type, so JUnit runs
 * them without the mod; only {@link #gagner} and {@link #siegeGagne} reach Puffish, through {@link XpPuffish}, and do
 * nothing when it is absent.
 */
public final class XpColonie
{
    public enum Source
    {
        /** The town hall reaches a level, from 2 up (level 1 is the founding). */
        HOTEL_DE_VILLE,
        /** Any other building built or upgraded. */
        BATIMENT,
        /** A Relais commercial: its level 1 pays the relais amount instead of the building one, its upgrades count as buildings. */
        RELAIS,
        /** A new alliance or imperial trade road, finished. */
        ROUTE,
        /** A siege won, for the winning side's players present. */
        SIEGE
    }

    /** Where a player stands in a running assault, for the presence sampling. */
    public enum Camp
    {
        /** Not a real member of a side that can win anything. */
        AUCUN,
        /** A real member of the attacker, or of the defender or one of its engaged allies. */
        MEMBRE,
        /** The assault's commander: always counted, wherever he stands. */
        COMMANDANT
    }

    private XpColonie()
    {
    }

    /** The XP one recipient gets for {@code source} at {@code niveau} (the level reached; ignored for roads and sieges). */
    public static int montant(final Source source, final int niveau)
    {
        return switch (source)
        {
            case HOTEL_DE_VILLE -> niveau >= 2 ? Config.XP_COLONIE_HDV_PAR_NIVEAU.get() * niveau : 0;
            case BATIMENT -> niveau >= 1 ? Config.XP_COLONIE_BATIMENT_PAR_NIVEAU.get() * niveau : 0;
            case RELAIS -> niveau == 1 ? Config.XP_COLONIE_RELAIS.get() : montant(Source.BATIMENT, niveau);
            case ROUTE -> Config.XP_COLONIE_ROUTE.get();
            case SIEGE -> Config.XP_COLONIE_SIEGE.get();
        };
    }

    /** Which rule a finished building job falls under: one source per job, so a relais never pays the building XP on top. */
    public static Source sourceChantier(final boolean hotelDeVille, final boolean relais)
    {
        if (hotelDeVille)
        {
            return Source.HOTEL_DE_VILLE;
        }
        return relais ? Source.RELAIS : Source.BATIMENT;
    }

    /**
     * A real member: any rank but hostile and neutral. {@code isColonyMember} is not enough, it is true for every player
     * listed in the permissions, hostile ones included.
     */
    public static boolean membreReel(final boolean estHostile, final boolean estNeutre)
    {
        return !estHostile && !estNeutre;
    }

    public static boolean membreReel(final IColony colonie, final UUID joueur)
    {
        if (colonie == null || joueur == null)
        {
            return false;
        }
        final IPermissions permissions = colonie.getPermissions();
        final Rank rang = permissions.getRank(joueur);
        if (rang == null)
        {
            return false;
        }
        return membreReel(rang.getId() == permissions.getRankHostile().getId(), rang.getId() == permissions.getRankNeutral().getId());
    }

    /**
     * The connected players who are real members of at least one of {@code membre}'s colonies, each once, in connection
     * order. Pure: the membership test is passed in.
     */
    public static <T> List<T> filtrer(final Collection<T> connectes, final Function<T, UUID> id, final Predicate<UUID> membre)
    {
        final Map<UUID, T> uniques = new LinkedHashMap<>();
        for (final T joueur : connectes)
        {
            final UUID uuid = id.apply(joueur);
            if (uuid != null && !uniques.containsKey(uuid) && membre.test(uuid))
            {
                uniques.put(uuid, joueur);
            }
        }
        return new ArrayList<>(uniques.values());
    }

    /** The connected real members of {@code colonie}. */
    public static List<ServerPlayer> destinataires(final IColony colonie, final Collection<ServerPlayer> connectes)
    {
        return destinataires(connectes, colonie);
    }

    /** The connected real members of any of {@code colonies}, each counted once even if he belongs to two. */
    public static List<ServerPlayer> destinataires(final Collection<ServerPlayer> connectes, final IColony... colonies)
    {
        return filtrer(connectes, ServerPlayer::getUUID, uuid -> {
            for (final IColony colonie : colonies)
            {
                if (membreReel(colonie, uuid))
                {
                    return true;
                }
            }
            return false;
        });
    }

    public static Camp camp(final boolean commandant, final boolean membreReel)
    {
        if (commandant)
        {
            return Camp.COMMANDANT;
        }
        return membreReel ? Camp.MEMBRE : Camp.AUCUN;
    }

    /**
     * Whether a player counts as present in an assault at this sample: same dimension as the defending town hall
     * (compared by id: a player in the Nether at nearby coordinates is elsewhere) and within {@code zone} blocks of it.
     * The commander always counts; a player of no side never does.
     */
    public static boolean present(final ResourceLocation dimJoueur, final BlockPos posJoueur, final ResourceLocation dimHdv, final BlockPos posHdv, final int zone,
      final Camp camp)
    {
        if (camp == Camp.COMMANDANT)
        {
            return true;
        }
        if (camp != Camp.MEMBRE || dimJoueur == null || posJoueur == null || posHdv == null || !dimJoueur.equals(dimHdv))
        {
            return false;
        }
        return posJoueur.distSqr(posHdv) <= (double) zone * zone;
    }

    /**
     * A colony action is done: its connected real members earn the XP, in both skill trees. One gain per player even
     * when the action links two of his colonies. Returns how many players earned it; 0 without Puffish.
     */
    public static int gagner(final MinecraftServer server, final Source source, final int niveau, final IColony... colonies)
    {
        if (server == null || !RpgCompat.puffishSkills())
        {
            return 0;
        }
        final int xp = montant(source, niveau);
        if (xp <= 0)
        {
            return 0;
        }
        final List<ServerPlayer> joueurs = destinataires(server.getPlayerList().getPlayers(), colonies);
        final String raison = raison(source, niveau, colonies);
        for (final ServerPlayer joueur : joueurs)
        {
            XpPuffish.donner(joueur, xp, raison);
        }
        return joueurs.size();
    }

    /**
     * A siege is won: each connected player of the winning side's presents earns the siege XP. The set comes from the
     * assault's sampling, already filtered by rank. Returns how many earned it; 0 without Puffish.
     */
    public static int siegeGagne(final MinecraftServer server, final Set<UUID> vainqueurs)
    {
        if (server == null || vainqueurs == null || !RpgCompat.puffishSkills())
        {
            return 0;
        }
        final int xp = montant(Source.SIEGE, 0);
        if (xp <= 0)
        {
            return 0;
        }
        int donnes = 0;
        for (final UUID uuid : vainqueurs)
        {
            final ServerPlayer joueur = server.getPlayerList().getPlayer(uuid);
            if (joueur != null)
            {
                XpPuffish.donner(joueur, xp, "siège gagné");
                donnes++;
            }
        }
        return donnes;
    }

    private static String raison(final Source source, final int niveau, final IColony... colonies)
    {
        final StringBuilder noms = new StringBuilder();
        for (final IColony colonie : colonies)
        {
            if (colonie != null)
            {
                noms.append(noms.isEmpty() ? "" : ", ").append(colonie.getName());
            }
        }
        final String quoi = switch (source)
        {
            case HOTEL_DE_VILLE -> "hôtel de ville niveau " + niveau;
            case BATIMENT -> "bâtiment niveau " + niveau;
            case RELAIS -> "relais commercial niveau " + niveau;
            case ROUTE -> "route commerciale terminée";
            case SIEGE -> "siège gagné";
        };
        return quoi + " (" + noms + ")";
    }
}
