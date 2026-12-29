package fr.kodistan.interregne.deplacement;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.colony.FarmChoice;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.MineCollect;
import fr.kodistan.interregne.garrison.TourelleTirs;
import fr.kodistan.interregne.mines.MinesData;
import fr.kodistan.interregne.production.ArtisanRecipes;
import fr.kodistan.interregne.production.FarmFieldsData;
import fr.kodistan.interregne.production.Farms;
import fr.kodistan.interregne.production.ServiceHuts;
import fr.kodistan.interregne.production.Workshops;
import fr.kodistan.interregne.region.DepotCollect;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.warehouse.MagicNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Ce que le mod range par position de hutte suit le bâtiment. Tout se transfère, rien ne s'oublie : la plupart de ces tables ne
 * sont pas enregistrées, leur perte ne se verrait dans aucun contrôle de la sauvegarde.
 */
public final class RemappageMod
{
    /**
     * Un quart de tour peut mettre une tour de garde à l'ancienne place d'une autre : tout passe d'abord par une place
     * provisoire, très au-dessus du monde, pour que l'une n'écrase pas l'autre.
     */
    private static final int ETAGE_PROVISOIRE = 1000;

    private interface Transfert
    {
        void appliquer(ServerLevel level, IColony colony, BlockPos avant, BlockPos apres, UnaryOperator<BlockPos> cellules);
    }

    /** Les données gardées sur le disque, un fichier chacune : après une coupure, chacun peut en être à un déplacement différent. */
    public enum Fichier
    {
        FERMES("interregne_farms", false, (l, c, avant, apres, cellules) -> Farms.transferer(l.getServer(), c.getID(), avant, apres)),
        CHAMPS("interregne_farm_fields", true, (l, c, avant, apres, cellules) -> FarmFieldsData.get(l).transferer(avant, apres, cellules)),
        MINES("interregne_mines", false, (l, c, avant, apres, cellules) -> MinesData.transferer(l.getServer(), c.getID(), avant, apres)),
        BANQUE("interregne_regional_treasury", false, (l, c, avant, apres, cellules) -> transfererBanque(l.getServer(), c, avant, apres)),
        COMPTOIR("interregne_regions", false, (l, c, avant, apres, cellules) -> transfererComptoir(l.getServer(), c, avant, apres));

        final String nom;
        private final boolean parDimension;
        private final Transfert transfert;

        Fichier(final String nom, final boolean parDimension, final Transfert transfert)
        {
            this.nom = nom;
            this.parDimension = parDimension;
            this.transfert = transfert;
        }

        ResourceKey<Level> dimension(final ResourceKey<Level> ville)
        {
            return parDimension ? ville : Level.OVERWORLD;
        }

        /** Ce fichier seul. Ne pas rappeler sur des données déjà déplacées : elles seraient prises pour un reste. */
        void appliquer(final ServerLevel level, final IColony colony, final Transformation t, final Collection<BlockPos> huttes)
        {
            deuxTemps(t, huttes, (avant, apres, cellules) -> transfert.appliquer(level, colony, avant, apres, cellules));
        }
    }

    private interface Passage
    {
        void transferer(BlockPos avant, BlockPos apres, UnaryOperator<BlockPos> cellules);
    }

    private RemappageMod()
    {
    }

    /** Tous ces fichiers se réécriront au prochain enregistrement : le journal les attend. */
    static void salir(final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        Farms.salir(server);
        FarmFieldsData.get(level).setDirty();
        MinesData.of(server).setDirty();
        RegionalTreasury.get(server).setDirty();
        RegionData.get(server).setDirty();
    }

    /**
     * @param huttes anciennes positions des huttes déplacées, rendues par {@link RemappageColonie#appliquer}
     */
    public static void appliquer(final ServerLevel level, final IColony colony, final Transformation t, final Collection<BlockPos> huttes)
    {
        for (final Fichier f : Fichier.values())
        {
            f.appliquer(level, colony, t, huttes);
        }
        deuxTemps(t, huttes, (avant, apres, cellules) -> transfererMemoire(level, colony, avant, apres));
        salir(level);
    }

    /** Le même chemin pour une hutte qui n'existe pas : rien ne change, mais tout est chargé. */
    static void parcourirABlanc(final ServerLevel level, final IColony colony, final Transformation t)
    {
        final List<BlockPos> aucune = List.of(t.ancienneAncre().above(4 * ETAGE_PROVISOIRE));
        for (final Fichier f : Fichier.values())
        {
            Tranches.souffler();
            f.appliquer(level, colony, t, aucune);
        }
        Tranches.souffler();
        deuxTemps(t, aucune, (avant, apres, cellules) -> transfererMemoire(level, colony, avant, apres));
        RegionalTreasury.get(level.getServer());
        RegionData.get(level.getServer());
        MinesData.of(level.getServer());
    }

    private static void deuxTemps(final Transformation t, final Collection<BlockPos> huttes, final Passage passage)
    {
        for (final BlockPos hutte : huttes)
        {
            passage.transferer(hutte, hutte.above(ETAGE_PROVISOIRE), cellule -> cellule.above(ETAGE_PROVISOIRE));
        }
        for (final BlockPos hutte : huttes)
        {
            passage.transferer(hutte.above(ETAGE_PROVISOIRE), t.deplacer(hutte), cellule -> t.appliquer(cellule.below(ETAGE_PROVISOIRE)));
        }
    }

    /** Ce que le disque ne garde pas. */
    private static void transfererMemoire(final ServerLevel level, final IColony colony, final BlockPos avant, final BlockPos apres)
    {
        final int id = colony.getID();
        ServiceHuts.transferer(id, avant, apres);
        Workshops.transferer(level, id, avant, apres);
        FarmChoice.transferer(id, avant, apres);
        ArtisanRecipes.transferer(id, avant, apres);
        TourelleTirs.transferer(avant, apres);
        MineCollect.transferer(avant, apres);
        DepotCollect.transferer(avant, apres);
        transfererReseau(colony, avant, apres);
    }

    /**
     * Passe la valeur d'une clé à une autre. Ce qui traînait à l'arrivée, laissé par une hutte disparue, s'en va dans tous les
     * cas.
     *
     * @return vrai si la table a changé
     */
    public static <K, V> boolean transferer(final Map<K, V> table, final K avant, final K apres)
    {
        final V valeur = table.remove(avant);
        final V reste = valeur == null ? table.remove(apres) : table.put(apres, valeur);
        return valeur != null || reste != null;
    }

    private static void transfererBanque(final MinecraftServer server, final IColony colony, final BlockPos avant, final BlockPos apres)
    {
        final RegionalTreasury tresor = RegionalTreasury.get(server);
        if (Objects.equals(tresor.bank(colony), avant))
        {
            tresor.setBank(colony, apres);
        }
    }

    private static void transfererComptoir(final MinecraftServer server, final IColony colony, final BlockPos avant, final BlockPos apres)
    {
        final RegionData regions = RegionData.get(server);
        final RegionData.Comptoir comptoir = regions.existingComptoir(colony);
        if (comptoir != null && Objects.equals(comptoir.pos, avant))
        {
            comptoir.pos = apres.immutable();
            regions.setDirty();
        }
    }

    /**
     * Les livraisons en route gardent la position de leur entrepôt : fausse, elles échoueraient à l'arrivée et leur chargement
     * pourrait se perdre. Les cercles, simple affichage, se retraceront d'eux-mêmes.
     */
    private static void transfererReseau(final IColony colony, final BlockPos avant, final BlockPos apres)
    {
        try
        {
            final Field file = MagicNetwork.class.getDeclaredField("QUEUE");
            file.setAccessible(true);
            for (final Object livraison : (List<?>) file.get(null))
            {
                final Field ville = livraison.getClass().getDeclaredField("colony");
                final Field entrepot = livraison.getClass().getDeclaredField("warehouse");
                ville.setAccessible(true);
                entrepot.setAccessible(true);
                if (((IColony) ville.get(livraison)).getID() == colony.getID() && avant.equals(entrepot.get(livraison)))
                {
                    entrepot.set(livraison, apres.immutable());
                }
            }
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Livraisons en route illisibles", e);
        }
    }
}
