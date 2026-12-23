package fr.kodistan.interregne.terrain;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.colony.PlacementOverlap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Le sol automatique côté serveur (conception v2, 2.2 et 2.3) : la même carte que l'aperçu du client (même emprise au
 * niveau max, même règle d'intouchable par {@link RegleSol}, lecture au travers de la hutte, mêmes paliers de
 * {@link SondeSol#lireParPaliers}), lue après chargement des chunks de chaque palier.
 * <ul>
 *   <li>Sans ville (hôtel de ville pas encore fondé) : seules les colonnes dans le territoire d'une AUTRE ville sont
 *   intouchables.</li>
 *   <li>Plan fait pour l'eau ({@link RegleSol#pourLEau}) : ni terrassement, ni refus pour l'eau.</li>
 *   <li>Mode : {@link Sol.Mode#ENTRETIEN} quand un bâtiment de niveau 1 ou plus existe déjà à cette position
 *   (amélioration, reconstruction), {@link Sol.Mode#POSE} sinon.</li>
 *   <li>Refus : seulement ceux de {@link Sol#plan} (eau profonde, lave, faille). Plus aucun refus pour le relief, ni pour
 *   la hauteur P choisie à la baguette : sur un serveur dédié, la hauteur conseillée du serveur peut différer de celle du
 *   client (chunks lus, Distant Horizons), ce qui refusait la fondation montrée en vert (audit V1, B0).</li>
 *   <li>Une seule lecture par pose : l'étude faite pour le refus de la baguette est gardée {@link #GARDE} ticks et reprise
 *   par le chantier ({@link #reprise}).</li>
 * </ul>
 */
public final class SolAuto
{
    /** Ticks pendant lesquels l'étude du refus reste bonne pour le chantier qui démarre derrière. */
    public static final int GARDE = 100;
    private static final int GARDEES_MAX = 16;

    private record Cle(ResourceKey<Level> monde, BlockPos pos, String pack, String plan, RotationMirror rotation)
    {
    }

    private record Gardee(Etude etude, long tick, int ville)
    {
    }

    private static final Map<Cle, Gardee> GARDEES = new LinkedHashMap<>(GARDEES_MAX, 0.75F, false)
    {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<Cle, Gardee> eldest)
        {
            return size() > GARDEES_MAX;
        }
    };

    private SolAuto()
    {
    }

    /**
     * Ce qu'il faut pour décider : la carte lue, l'emprise, P, les plateaux voisins et le mode. Le plan est fait une fois : le
     * refus de la baguette le fait, le chantier qui reprend l'étude dans le même tick s'en sert (13 ms de moins sur un creux
     * de 24 boisé).
     */
    public static final class Etude
    {
        private final Sol.Carte carte;
        private final Sol.Emprise emprise;
        private final int hauteur;
        private final int[] plateaux;
        private final boolean pourLEau;
        private final Sol.Mode mode;
        private final Sol.Bords bords;
        @Nullable
        private Sol.Plan plan;

        Etude(final Sol.Carte carte, final Sol.Emprise emprise, final int hauteur, final int[] plateaux, final boolean pourLEau, final Sol.Mode mode,
          final Sol.Bords bords)
        {
            this.bords = bords;
            this.carte = carte;
            this.emprise = emprise;
            this.hauteur = hauteur;
            this.plateaux = plateaux;
            this.pourLEau = pourLEau;
            this.mode = mode;
        }

        public Sol.Plan plan()
        {
            if (plan == null)
            {
                plan = pourLEau ? new Sol.Plan(Sol.Verdict.OK, "", hauteur, 0, 0, List.of()) : Sol.plan(carte, emprise, hauteur, Sol.Reglages.config(), mode, bords);
            }
            return plan;
        }

        public int conseillee()
        {
            return Sol.hauteurConseillee(carte, emprise, plateaux);
        }

        public Sol.Carte carte()
        {
            return carte;
        }

        public Sol.Emprise emprise()
        {
            return emprise;
        }

        public int hauteur()
        {
            return hauteur;
        }

        public int[] plateaux()
        {
            return plateaux;
        }

        public boolean pourLEau()
        {
            return pourLEau;
        }

        public Sol.Mode mode()
        {
            return mode;
        }
    }

    public static Sol.Emprise emprise(final Level level, final Blueprint blueprint, final String pack, final String path, final BlockPos pos,
      final RotationMirror rotMir)
    {
        return RegleSol.emprise(PlacementOverlap.maxLevelBox(level, blueprint, pack, path, pos, rotMir));
    }

    /**
     * @param colony la ville, ou null (hôtel de ville pas encore fondé) : seul le territoire d'une autre ville est interdit
     * @param sauf   la position de la hutte posée (ce bâtiment-là n'est pas un voisin)
     */
    public static SondeSol.Intouchable intouchable(final Level level, @Nullable final IColony colony, final BlockPos sauf, final Sol.Emprise emprise)
    {
        return RegleSol.intouchable(dansLaVille(level, colony), boites(level, colony, sauf, boite(emprise, sauf)));
    }

    public static Sol.Plan plan(final ServerLevel level, @Nullable final IColony colony, final Blueprint blueprint, final String pack, final String path,
      final BlockPos pos, final RotationMirror rotMir)
    {
        return etudier(level, colony, blueprint, pack, path, pos, rotMir).plan();
    }

    /**
     * La raison en rouge, ou null si le sol se fera. L'étude est gardée pour le chantier qui suivra ({@link #reprise}).
     */
    @Nullable
    public static Component refus(final ServerLevel level, @Nullable final IColony colony, final Blueprint blueprint, final String pack, final String path,
      final BlockPos pos, final RotationMirror rotMir)
    {
        final Etude etude = etudier(level, colony, blueprint, pack, path, pos, rotMir);
        final Component refus = refus(etude);
        if (refus == null)
        {
            GARDEES.put(new Cle(level.dimension(), pos.immutable(), pack, cheminCourt(path), rotMir), new Gardee(etude, level.getGameTime(), id(colony)));
        }
        return refus;
    }

    /** La raison du refus de cette étude, ou null. */
    @Nullable
    public static Component refus(final Etude etude)
    {
        if (etude.pourLEau())
        {
            return null;
        }
        final Sol.Plan plan = etude.plan();
        return plan.refus() ? Component.literal(plan.raison()).withStyle(ChatFormatting.RED) : null;
    }

    /**
     * L'étude que la baguette vient de faire pour ce plan à cette place (refus passé, il y a {@link #GARDE} ticks au plus,
     * même ville ou pas encore de ville, même mode), ou null : le chantier fait alors une étude neuve. Une étude gardée ne
     * sert qu'une fois.
     */
    @Nullable
    public static Etude reprise(final ServerLevel level, @Nullable final IColony colony, final String pack, final String path, final BlockPos pos,
      final RotationMirror rotMir)
    {
        final Gardee g = GARDEES.remove(new Cle(level.dimension(), pos.immutable(), pack, cheminCourt(path), rotMir));
        return g != null && level.getGameTime() - g.tick() <= GARDE && (g.ville() == -1 || g.ville() == id(colony)) && g.etude().mode() == mode(colony, pos)
                 ? g.etude() : null;
    }

    /** La hauteur P que la baguette donne à ce plan posé en (x, z) (pour les scénarios qui posent comme le client). */
    public static int hauteurConseillee(final ServerLevel level, @Nullable final IColony colony, final Blueprint blueprint, final String pack,
      final String path, final BlockPos pos, final RotationMirror rotMir)
    {
        return etudier(level, colony, blueprint, pack, path, pos, rotMir).conseillee();
    }

    public static Etude etudier(final ServerLevel level, @Nullable final IColony colony, final Blueprint blueprint, final String pack, final String path,
      final BlockPos pos, final RotationMirror rotMir)
    {
        final int hauteur = pos.getY() - BlueprintTagUtils.getGroundAnchorOffset(blueprint, 1);
        final BoundingBox max = PlacementOverlap.maxLevelBox(level, blueprint, pack, path, pos, rotMir);
        final Sol.Emprise emprise = RegleSol.emprise(max);
        final List<BoundingBox> voisines = boites(level, colony, pos, max);
        final SondeSol.Intouchable intouchable = RegleSol.intouchable(dansLaVille(level, colony), voisines);
        final Sol.Mode mode = mode(colony, pos);
        final Sol.Reglages reglages = Sol.Reglages.config();
        // Le relief que le plan monte lui-même (butte de La Comté), lu comme le client le lit (SolApercu)
        final Sol.Bords bords = RegleSol.bords(blueprint, pos, rotMir);
        // Les paliers du client (SondeSol.lireParPaliers), chaque palier chargé avant d'être lu : une pose sur du plat ne
        // charge et ne lit que l'emprise + 7
        charger(level, emprise, Sol.PALIER);
        Sol.Carte carte = SondeSol.lire(level, emprise, Sol.PALIER, intouchable, pos);
        if (mode == Sol.Mode.POSE)
        {
            for (int marge = Sol.margeALire(carte, emprise, hauteur, reglages, bords); marge > 0;
                 marge = Sol.margeALire(carte, emprise, hauteur, reglages, bords))
            {
                charger(level, emprise, marge);
                carte = SondeSol.etendre(level, carte, emprise, marge, intouchable, pos);
            }
        }
        return new Etude(carte, emprise, hauteur, plateaux(level, colony, pos, max), pourLEau(blueprint, hauteur, pos), mode, bords);
    }

    /** {@link Sol.Mode#ENTRETIEN} si un bâtiment de niveau 1 ou plus est déjà à cette position. */
    public static Sol.Mode mode(@Nullable final IColony colony, final BlockPos pos)
    {
        if (colony == null)
        {
            return Sol.Mode.POSE;
        }
        final IBuilding b = colony.getBuildingManager().getBuilding(pos);
        return b != null && b.getBuildingLevel() >= 1 ? Sol.Mode.ENTRETIEN : Sol.Mode.POSE;
    }

    private static void charger(final ServerLevel level, final Sol.Emprise emprise, final int marge)
    {
        final int bord = marge + 1;
        for (int cx = (emprise.minX() - bord) >> 4; cx <= (emprise.maxX() + bord) >> 4; cx++)
        {
            for (int cz = (emprise.minZ() - bord) >> 4; cz <= (emprise.maxZ() + bord) >> 4; cz++)
            {
                level.getChunk(cx, cz);
            }
        }
    }

    /** Le même plan s'appelle avec ou sans son extension selon l'appelant (baguette, ordre de travail). */
    private static String cheminCourt(final String path)
    {
        return path == null ? "" : path.replace(".blueprint", "");
    }

    private static int id(@Nullable final IColony colony)
    {
        return colony == null ? -1 : colony.getID();
    }

    /** Le territoire se compte par chunk : une réponse par chunk, pas par colonne (le talus de 24 en lit des milliers). */
    @Nullable
    private static Predicate<BlockPos> dansLaVille(final Level level, @Nullable final IColony colony)
    {
        final Map<Long, Boolean> parChunk = new java.util.HashMap<>();
        if (colony == null)
        {
            return p -> parChunk.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(p.getX() >> 4, p.getZ() >> 4),
              k -> IColonyManager.getInstance().getColonyByPosFromWorld(level, p) == null);
        }
        return p -> parChunk.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(p.getX() >> 4, p.getZ() >> 4), k -> colony.isCoordInColony(level, p));
    }

    private static List<BoundingBox> boites(final Level level, @Nullable final IColony colony, final BlockPos sauf, final BoundingBox pres)
    {
        final List<BoundingBox> boites = new ArrayList<>();
        if (colony != null)
        {
            for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
            {
                if (!b.getPosition().equals(sauf))
                {
                    boites.add(PlacementOverlap.existingBox(level, b, pres));
                }
            }
        }
        return boites;
    }

    /** Les plateaux P des bâtiments voisins ({@link PlacementOverlap#voisin}), comme le client les calcule. */
    private static int[] plateaux(final Level level, @Nullable final IColony colony, final BlockPos sauf, final BoundingBox emprise)
    {
        if (colony == null)
        {
            return new int[0];
        }
        final List<Integer> p = new ArrayList<>();
        for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
        {
            if (b.getPosition().equals(sauf) || b.getStructurePack() == null || b.getBlueprintPath() == null
                  || !PlacementOverlap.voisin(PlacementOverlap.existingBox(level, b, emprise), emprise))
            {
                continue;
            }
            final int plateau = PlacementOverlap.plateau(level, b.getPosition(), b.getStructurePack(), b.getBlueprintPath());
            if (plateau != Integer.MIN_VALUE)
            {
                p.add(plateau);
            }
        }
        return p.stream().mapToInt(Integer::intValue).toArray();
    }

    private static BoundingBox boite(final Sol.Emprise e, final BlockPos pos)
    {
        return new BoundingBox(e.minX(), pos.getY() - 64, e.minZ(), e.maxX(), pos.getY() + 64, e.maxZ());
    }

    /** Voir {@link RegleSol#pourLEau}. */
    static boolean pourLEau(final Blueprint blueprint, final int hauteur, final BlockPos pos)
    {
        return RegleSol.pourLEau(blueprint, blueprint.getPrimaryBlockOffset().getY() - (pos.getY() - hauteur));
    }
}
