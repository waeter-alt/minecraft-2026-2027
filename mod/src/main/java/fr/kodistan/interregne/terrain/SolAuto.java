package fr.kodistan.interregne.terrain;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.colony.PlacementOverlap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Le sol automatique côté serveur (conception A6, arbitrage 3, 10 à 13, 19, 20) : la même carte que l'aperçu du client
 * (même emprise au niveau max, même règle d'intouchable par {@link RegleSol}, lecture au travers de la hutte), lue après
 * chargement des chunks.
 * <ul>
 *   <li>Sans ville (hôtel de ville pas encore fondé) : seules les colonnes dans le territoire d'une AUTRE ville sont
 *   intouchables.</li>
 *   <li>Plan fait pour l'eau (une eau du plan à P ou dessous) : ni terrassement, ni refus pour l'eau.</li>
 *   <li>Refus : la raison de {@link Sol#plan}, ou {@link #TROP_HAUT_BAS} quand P s'écarte de plus de
 *   {@code TERRA_DECALAGE} de la hauteur conseillée (calée sur les mêmes plateaux voisins que le client).</li>
 * </ul>
 */
public final class SolAuto
{
    public static final String TROP_HAUT_BAS = "Trop haut ou trop bas par rapport au sol";

    private SolAuto()
    {
    }

    /** Ce qu'il faut pour décider : la carte lue, l'emprise, P et les plateaux voisins. */
    public record Etude(Sol.Carte carte, Sol.Emprise emprise, int hauteur, int[] plateaux, boolean pourLEau)
    {
        public Sol.Plan plan()
        {
            return pourLEau ? new Sol.Plan(Sol.Verdict.OK, "", hauteur, 0, 0, List.of()) : Sol.plan(carte, emprise, hauteur, Sol.Reglages.config());
        }

        public int conseillee()
        {
            return Sol.hauteurConseillee(carte, emprise, plateaux);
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

    /** La raison en rouge, ou null si le sol se fera. */
    @Nullable
    public static Component refus(final ServerLevel level, @Nullable final IColony colony, final Blueprint blueprint, final String pack, final String path,
      final BlockPos pos, final RotationMirror rotMir)
    {
        final Etude etude = etudier(level, colony, blueprint, pack, path, pos, rotMir);
        if (etude.pourLEau())
        {
            return null;
        }
        final int conseillee = etude.conseillee();
        if (conseillee != Sol.SANS_HAUTEUR && Math.abs(etude.hauteur() - conseillee) > Config.TERRA_DECALAGE.get())
        {
            return Component.literal(TROP_HAUT_BAS).withStyle(ChatFormatting.RED);
        }
        final Sol.Plan plan = etude.plan();
        return plan.refus() ? Component.literal(plan.raison()).withStyle(ChatFormatting.RED) : null;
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
        final int minX = emprise.minX() - Sol.MARGE - 1;
        final int minZ = emprise.minZ() - Sol.MARGE - 1;
        final int maxX = emprise.maxX() + Sol.MARGE + 1;
        final int maxZ = emprise.maxZ() + Sol.MARGE + 1;
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++)
        {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++)
            {
                level.getChunk(cx, cz);
            }
        }
        final List<BoundingBox> voisines = boites(level, colony, pos, max);
        final Sol.Carte carte = SondeSol.lire(level, minX, minZ, maxX, maxZ, RegleSol.intouchable(dansLaVille(level, colony), voisines), pos);
        return new Etude(carte, emprise, hauteur, plateaux(level, colony, pos, max), pourLEau(blueprint, hauteur, pos));
    }

    @Nullable
    private static Predicate<BlockPos> dansLaVille(final Level level, @Nullable final IColony colony)
    {
        if (colony == null)
        {
            return p -> IColonyManager.getInstance().getColonyByPosFromWorld(level, p) == null;
        }
        return p -> colony.isCoordInColony(level, p);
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
            final int plateau = PlacementOverlap.plateau(b.getPosition(), b.getStructurePack(), b.getBlueprintPath(), PlacementOverlap.chargeur(level));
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

    /** Un plan qui contient de l'eau au niveau de son sol ou dessous (ferme d'algues, pêcherie…) : fait pour l'eau. */
    static boolean pourLEau(final Blueprint blueprint, final int hauteur, final BlockPos pos)
    {
        final BlockState[] palette = blueprint.getPalette();
        final short[][][] structure = blueprint.getStructure();
        // Couche du plan posée à P : l'ancre est à la couche primaryOffset.y, P est sous l'ancre de son décalage
        final int coucheP = blueprint.getPrimaryBlockOffset().getY() - (pos.getY() - hauteur);
        for (int y = 0; y <= Math.min(coucheP, structure.length - 1); y++)
        {
            for (final short[] rang : structure[y])
            {
                for (final short id : rang)
                {
                    if (palette[id].getFluidState().is(FluidTags.WATER))
                    {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
