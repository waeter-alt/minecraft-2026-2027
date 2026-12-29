package fr.kodistan.interregne.deplacement;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.claim.IChunkClaimData;
import com.minecolonies.api.configuration.ServerConfiguration;
import com.minecolonies.core.MineColonies;
import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.TerresRoutes;
import fr.kodistan.interregne.routes.plan.Footprint;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Les terres de la ville une fois le bâtiment déplacé, calculées avant (conception, § 5.1). Mêmes règles que MineColonies
 * ({@code ChunkDataHelper}) : le bâtiment prend les chunks de son rayon et de son emprise qui ne sont à personne, jamais au-delà
 * de {@code maxColonySize} du centre ni sur les terres de la cité, puis lâche les anciens. Un chunk commun aux deux places
 * reste donc à la ville ({@link RemappageColonie} fait dans le même ordre).
 */
public final class TerresFutures
{
    /** Au-delà de la route et de ses accotements, plus rien d'elle n'est touché. */
    private static final int PORTEE_ROUTE = Footprint.REACH;

    /**
     * Ce qu'un bâtiment tient ou tiendra.
     *
     * @param rayon en chunks autour du sien
     */
    public record Prise(BlockPos position, int rayon, BoundingBox emprise)
    {
    }

    private final ServerLevel level;
    private final IColony ville;
    private final Set<ChunkPos> gagnes = new HashSet<>();
    private final Set<ChunkPos> perdus = new HashSet<>();
    private final TerresRoutes.Terres avant;
    /** Les seuls chunks dont le propriétaire change. */
    private final Map<ChunkPos, Integer> changes = new HashMap<>();

    private TerresFutures(final ServerLevel level, final IColony ville)
    {
        this.level = level;
        this.ville = ville;
        this.avant = TerresRoutes.terres(level);
    }

    /** @param famille le bâtiment et ses annexes, encore à leur place */
    public static TerresFutures de(final ServerLevel level, final IColony ville, final Collection<IBuilding> famille, final Transformation transformation)
    {
        final Set<BlockPos> lachent = new HashSet<>();
        final List<Prise> prennent = new ArrayList<>();
        for (final IBuilding batiment : famille)
        {
            lachent.add(batiment.getPosition());
            // Une annexe ne revendique rien : MineColonies ne compte que le plan parent
            if (!batiment.hasParent())
            {
                prennent.add(new Prise(transformation.deplacer(batiment.getPosition()), batiment.getClaimRadius(batiment.getBuildingLevel()),
                  transformation.deplacer(emprise(batiment))));
            }
        }
        return de(level, ville, lachent, prennent);
    }

    /** @param lachent les positions qui ne tiennent plus rien */
    public static TerresFutures de(final ServerLevel level, final IColony ville, final Set<BlockPos> lachent, final Collection<Prise> prennent)
    {
        final TerresFutures out = new TerresFutures(level, ville);
        final Set<ChunkPos> voulus = new HashSet<>();
        prennent.forEach(prise -> voulus.addAll(chunks(ville, prise)));
        voulus.removeIf(chunk -> CiteGarde.chunkProtege(level, chunk.x, chunk.z));
        IColonyManager.getInstance().getClaimData(level.dimension()).forEach((chunk, tenu) -> {
            final Set<BlockPos> batiments = tenu.getAllClaimingBuildings().get(ville.getID());
            if (batiments != null && lachent.containsAll(batiments) && !voulus.contains(chunk) && tenu.getOwningColony() == ville.getID()
                  && !tenu.getStaticClaimColonies().contains(ville.getID()))
            {
                out.changes.put(chunk, heritier(level, tenu, ville.getID()));
            }
        });
        for (final ChunkPos chunk : voulus)
        {
            if (out.avant.de(chunk.getMinBlockX(), chunk.getMinBlockZ()) == 0)
            {
                out.changes.put(chunk, ville.getID());
            }
        }
        out.changes.forEach((chunk, id) -> {
            final int ancien = out.avant.de(chunk.getMinBlockX(), chunk.getMinBlockZ());
            if (id == ville.getID() && ancien != id)
            {
                out.gagnes.add(chunk);
            }
            else if (id != ville.getID() && ancien == ville.getID())
            {
                out.perdus.add(chunk);
            }
        });
        return out;
    }

    static BoundingBox emprise(final IBuilding batiment)
    {
        final Tuple<BlockPos, BlockPos> coins = batiment.getCorners();
        return BoundingBox.fromCorners(coins.getA(), coins.getB());
    }

    /** Les chunks que MineColonies essaierait de donner à la ville, trop loin exclus. */
    private static Set<ChunkPos> chunks(final IColony ville, final Prise prise)
    {
        final Set<ChunkPos> out = new HashSet<>();
        final ChunkPos centre = new ChunkPos(prise.position());
        ChunkPos.rangeClosed(centre, prise.rayon()).forEach(out::add);
        final BoundingBox b = prise.emprise();
        ChunkPos.rangeClosed(new ChunkPos(b.minX() >> 4, b.minZ() >> 4), new ChunkPos(b.maxX() >> 4, b.maxZ() >> 4)).forEach(out::add);
        final int max = tailleMax();
        final BlockPos hotel = new BlockPos(ville.getCenter().getX(), 0, ville.getCenter().getZ());
        out.removeIf(chunk -> max != 0 && chunk.getWorldPosition().distSqr(hotel) > Math.pow(max * 16.0, 2));
        return out;
    }

    static int tailleMax()
    {
        return ((ServerConfiguration) MineColonies.getConfig().getServer()).maxColonySize.get();
    }

    /** À qui va un chunk que la ville lâche : une autre ville qui y a un bâtiment, sinon une qui l'a pris à sa fondation. */
    private static int heritier(final ServerLevel level, final IChunkClaimData tenu, final int ville)
    {
        for (final Map.Entry<Integer, Set<BlockPos>> autre : tenu.getAllClaimingBuildings().entrySet())
        {
            final IColony colonie = autre.getKey() == ville ? null : IColonyManager.getInstance().getColonyByDimension(autre.getKey(), level.dimension());
            if (colonie != null && autre.getValue().stream().anyMatch(pos -> colonie.getBuildingManager().getBuilding(pos) != null))
            {
                return autre.getKey();
            }
        }
        return tenu.getStaticClaimColonies().stream().filter(id -> id != ville).findFirst().orElse(0);
    }

    private int proprietaire(final ChunkPos chunk)
    {
        final Integer change = changes.get(chunk);
        return change != null ? change : avant.de(chunk.getMinBlockX(), chunk.getMinBlockZ());
    }

    public Set<ChunkPos> gagnes()
    {
        return Set.copyOf(gagnes);
    }

    public Set<ChunkPos> perdus()
    {
        return Set.copyOf(perdus);
    }

    public TerresRoutes.Terres avant()
    {
        return avant;
    }

    public TerresRoutes.Terres apres()
    {
        return (x, z) -> proprietaire(new ChunkPos(x >> 4, z >> 4));
    }

    /** Toute l'emprise est encore à la ville, une fois le bâtiment là. */
    public boolean tient(final BoundingBox emprise)
    {
        return ChunkPos.rangeClosed(new ChunkPos(emprise.minX() >> 4, emprise.minZ() >> 4), new ChunkPos(emprise.maxX() >> 4, emprise.maxZ() >> 4))
                 .allMatch(chunk -> proprietaire(chunk) == ville.getID());
    }

    // --- Ce que la ville perdrait ---

    /**
     * Ce qui resterait hors de la ville, ou null.
     *
     * @param partent les positions des bâtiments qui se déplacent
     */
    @Nullable
    public String perte(final Set<BlockPos> partent, final Transformation transformation)
    {
        if (perdus.isEmpty())
        {
            return null;
        }
        for (final IBuilding batiment : ville.getBuildingManager().getBuildings().values())
        {
            if (!partent.contains(batiment.getPosition()) && (perdu(batiment.getPosition()) || touche(emprise(batiment))))
            {
                return "Un bâtiment se retrouverait hors de ta ville.";
            }
        }
        if (!ville.getBuildingManager().getBuildingExtensions(champ -> perdu(champ.getPosition()) && !transformation.contient(champ.getPosition())).isEmpty())
        {
            return "Un champ se retrouverait hors de ta ville.";
        }
        final WallRegistry murs = WallRegistry.get(level.getServer());
        final WallRegistry.Wall mur = murs.of(ville);
        if (mur != null && mur.gates().stream().anyMatch(porte -> perdu(new BlockPos(porte.x(), 0, porte.z())))
              || RouteRegistry.get(level.getServer()).hooks(ville.getID()).stream().anyMatch(bout -> bout.gate() >= 0 && perdu(bout.at())))
        {
            return "Une porte se retrouverait hors de ta ville.";
        }
        for (final ChunkPos chunk : perdus)
        {
            if (mur != null && WallTrace.touche(mur.points(), mur.closed(), chunk.getMinBlockX(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), chunk.getMaxBlockZ()))
            {
                return "Ta muraille se retrouverait hors de ta ville.";
            }
        }
        return null;
    }

    private boolean perdu(final BlockPos pos)
    {
        return perdus.contains(new ChunkPos(pos));
    }

    private boolean touche(final BoundingBox emprise)
    {
        return ChunkPos.rangeClosed(new ChunkPos(emprise.minX() >> 4, emprise.minZ() >> 4), new ChunkPos(emprise.maxX() >> 4, emprise.maxZ() >> 4)).anyMatch(perdus::contains);
    }

    // --- Routes ---

    /**
     * Une route qui se retrouverait contre la règle des terres ({@link TerresRoutes}) : la veille des routes la reculerait, la
     * détournerait ou la fermerait.
     */
    public boolean routeGenee()
    {
        if (gagnes.isEmpty() && perdus.isEmpty())
        {
            return false;
        }
        final RouteRegistry routes = RouteRegistry.get(level.getServer());
        for (int route = 0; route < routes.roadCount(); route++)
        {
            if (routes.standing(route) && approche(routes.cells(route)) && genee(routes, route))
            {
                return true;
            }
        }
        return false;
    }

    /** Un chunk qui change de main est à portée de la route. Le plan entier est long à relire. */
    private boolean approche(final int[][] cellules)
    {
        for (int i = 0; i < cellules[0].length; i++)
        {
            for (int coin = 0; coin < 4; coin++)
            {
                final ChunkPos chunk = new ChunkPos(cellules[0][i] + ((coin & 1) == 0 ? -PORTEE_ROUTE : PORTEE_ROUTE) >> 4,
                  cellules[1][i] + ((coin & 2) == 0 ? -PORTEE_ROUTE : PORTEE_ROUTE) >> 4);
                if (gagnes.contains(chunk) || perdus.contains(chunk))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean genee(final RouteRegistry routes, final int route)
    {
        final RoutePlan plan = routes.plan(route);
        final int[] x = plan == null ? routes.cells(route)[0] : plan.x;
        final int[] z = plan == null ? routes.cells(route)[1] : plan.z;
        // Nature des cellules inconnue : toutes comptées au sol, mieux vaut un refus de trop
        final byte[] mode = plan == null ? new byte[x.length] : plan.mode;
        if (plan == null)
        {
            Arrays.fill(mode, RoutePlan.SURFACE);
        }
        final TerresRoutes.Bout a = bout(routes, route, true);
        final TerresRoutes.Bout b = bout(routes, route, false);
        final TerresRoutes.Terres apres = apres();
        final boolean[] fautesAvant = TerresRoutes.interdites(x, z, mode, avant, a, b);
        final boolean[] fautesApres = TerresRoutes.interdites(x, z, mode, apres, a, b);
        final int[] permis = TerresRoutes.permis(x, z, apres, a, b);
        for (int i = 0; i < x.length; i++)
        {
            if (fautesApres[i] && !fautesAvant[i])
            {
                return true;
            }
            // Sous terre : trois cellules de tunnel de suite, comme la veille ; l'entrée d'un tunnel est au jour
            final boolean sousTerre = i > 0 && i + 1 < x.length && mode[i - 1] == RoutePlan.TUNNEL && mode[i] == RoutePlan.TUNNEL && mode[i + 1] == RoutePlan.TUNNEL;
            if (!sousTerre && accotementGagne(plan, x[i], z[i], i, permis[i], a, b))
            {
                return true;
            }
        }
        return false;
    }

    /** Un accotement de cette cellule tombe sur un chunk gagné où il n'a pas le droit d'être : la veille le retirerait. */
    private boolean accotementGagne(@Nullable final RoutePlan plan, final int x, final int z, final int cellule, final int permis, final TerresRoutes.Bout a,
      final TerresRoutes.Bout b)
    {
        for (int cx = x - PORTEE_ROUTE >> 4; cx <= x + PORTEE_ROUTE >> 4; cx++)
        {
            for (int cz = z - PORTEE_ROUTE >> 4; cz <= z + PORTEE_ROUTE >> 4; cz++)
            {
                if (!gagnes.contains(new ChunkPos(cx, cz)))
                {
                    continue;
                }
                for (int px = Math.max(cx << 4, x - PORTEE_ROUTE); px <= Math.min((cx << 4) + 15, x + PORTEE_ROUTE); px++)
                {
                    for (int pz = Math.max(cz << 4, z - PORTEE_ROUTE); pz <= Math.min((cz << 4) + 15, z + PORTEE_ROUTE); pz++)
                    {
                        final boolean sienne = plan == null ? (px - x) * (px - x) + (pz - z) * (pz - z) <= PORTEE_ROUTE * PORTEE_ROUTE
                                                 : plan.footprint.owner(px, pz) == cellule;
                        if (sienne && (permis != ville.getID() || dansEnceinte(a, px, pz) || dansEnceinte(b, px, pz)))
                        {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private boolean dansEnceinte(final TerresRoutes.Bout bout, final int x, final int z)
    {
        return bout.ville() == ville.getID() && bout.enceinte().contient(x, z);
    }

    private TerresRoutes.Bout bout(final RouteRegistry routes, final int route, final boolean premier)
    {
        final int chez = routes.colonies(route)[premier ? 0 : 1];
        return chez <= 0 ? TerresRoutes.Bout.LIBRE : routes.hooks(chez).stream().filter(bout -> bout.road() == route && bout.first() == premier).findFirst()
                                                       .map(bout -> TerresRoutes.bout(level, chez, bout.gate())).orElse(TerresRoutes.Bout.LIBRE);
    }
}
