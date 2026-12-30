package fr.kodistan.interregne.deplacement;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.core.colony.buildings.modules.QuarryModule;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.entity.ai.workers.util.MineNode;
import com.minecolonies.core.entity.ai.workers.util.MinerLevel;
import com.minecolonies.core.tileentities.TileEntityColonyBuilding;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Le trou sous une mine ou une carrière, qui n'est pas dans le plan du bâtiment et doit suivre.
 *
 * <ul>
 *   <li><b>Carrière</b> : la fosse du second plan (« shaft »), jusqu'à la couche atteinte, à la même profondeur sous la hutte.</li>
 *   <li><b>Mine</b> : la colonne du puits, échelle et parois comprises, à la même altitude absolue : c'est elle qui fait le
 *   minerai. Les galeries ne suivent pas ; leurs ouvertures dans l'ancienne colonne sont comblées avec elle.</li>
 * </ul>
 *
 * Même ordre que {@link CaptureBatiment} : lire avant tout, retirer, combler ({@link SolAncien#rendre}), poser.
 */
public final class SousSol
{
    /** Du centre du puits à ses murs : MineColonies creuse 7 × 7. */
    private static final int MUR = 4;
    /** Une galerie : 7 blocs d'un nœud à l'autre. */
    private static final int NOEUD = 4;
    /** Part de ses cases vides qu'une couche de fosse doit avoir perdue pour compter comme creusée. */
    private static final double CREUSEE = 0.5;

    private final Transformation t;
    private final List<CaptureBatiment.Cellule> cellules = new ArrayList<>();
    /** Cases d'arrivée qui doivent être pleines : parois, et ce que l'ouvrier n'a pas encore creusé. */
    private final Set<BlockPos> parois = new HashSet<>();
    private final Set<BlockPos> prises = new HashSet<>();
    /** Ce qui se trouve sur une partie de la colonne qui disparaît, le puits étant raccourci par le haut. */
    private final List<BlockPos> perdues = new ArrayList<>();
    /** Colonnes de mine, à l'ancienne place. */
    private final List<BoundingBox> puits = new ArrayList<>();
    private final List<BoundingBox> fosses = new ArrayList<>();
    private final List<BoundingBox> galeries = new ArrayList<>();

    private SousSol(final Transformation t)
    {
        this.t = t;
    }

    /**
     * @param batiment les cases que le bâtiment emporte déjà ({@link CaptureBatiment#prises})
     */
    public static SousSol lire(final ServerLevel level, final List<IBuilding> ensemble, final Transformation t, final Set<BlockPos> batiment)
    {
        final SousSol s = new SousSol(t);
        for (final IBuilding b : ensemble)
        {
            if (b instanceof BuildingMiner mine)
            {
                s.lireMine(level, mine, batiment);
            }
            else if (b.hasModule(QuarryModule.class))
            {
                s.lireCarriere(level, b, batiment);
            }
        }
        return s;
    }

    public boolean vide()
    {
        return cellules.isEmpty() && prises.isEmpty();
    }

    /** Les cases à combler à l'ancienne place. */
    public Set<BlockPos> prises()
    {
        return Collections.unmodifiableSet(prises);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Mine

    /** La colonne d'un puits : murs compris, de l'échelle la plus basse au bas du bâtiment. Null si rien n'est creusé. */
    @Nullable
    private static BoundingBox colonne(final ServerLevel level, final BuildingMiner mine, final int haut)
    {
        final BlockPos echelle = mine.getLadderLocation();
        final BlockPos mur = mine.getCobbleLocation();
        if (echelle == null || mur == null)
        {
            return null;
        }
        BlockPos p = echelle;
        while (level.getBlockState(p).isLadder(level, p, null))
        {
            p = p.below();
        }
        final int bas = p.getY();
        if (bas >= haut)
        {
            return null;
        }
        final BlockPos centre = echelle.offset(echelle.subtract(mur).multiply(3));
        return new BoundingBox(centre.getX() - MUR, bas, centre.getZ() - MUR, centre.getX() + MUR, haut, centre.getZ() + MUR);
    }

    private static int basDuBatiment(final ServerLevel level, final BuildingMiner mine)
    {
        try
        {
            return CaptureBatiment.emprise(level, List.of(mine)).minY();
        }
        catch (final CaptureBatiment.PlanIntrouvable e)
        {
            return mine.getPosition().getY() - 1;
        }
    }

    private void lireMine(final ServerLevel level, final BuildingMiner mine, final Set<BlockPos> batiment)
    {
        final int haut = t.emprise().minY() - 1;
        final BoundingBox colonne = colonne(level, mine, haut);
        galeries.addAll(galeries(mine));
        if (colonne == null)
        {
            return;
        }
        puits.add(colonne);
        final int dy = t.nouvelleAncre().getY() - t.ancienneAncre().getY();
        final RotationMirror tour = RotationMirror.of(t.rotation(), Mirror.NONE);
        for (final BlockPos m : BlockPos.betweenClosed(colonne.minX(), colonne.minY(), colonne.minZ(), colonne.maxX(), colonne.maxY(), colonne.maxZ()))
        {
            Tranches.souffler();
            if (batiment.contains(m))
            {
                continue;
            }
            final BlockPos de = m.immutable();
            final BlockPos vers = versPuits(de);
            final BlockState s = level.getBlockState(de);
            final boolean plein = plein(level, de, s);
            final boolean mur = de.getX() == colonne.minX() || de.getX() == colonne.maxX() || de.getZ() == colonne.minZ() || de.getZ() == colonne.maxZ()
                                  || de.getY() == colonne.minY();
            if (!plein)
            {
                prises.add(de);
            }
            if (de.getY() > haut + dy)
            {
                if (level.getBlockEntity(de) != null)
                {
                    perdues.add(de);
                }
                // Retirée sans être reposée : le bâtiment descend et prend sa place
                continue;
            }
            prendre(level, de, vers, s, plein, mur, tour);
        }
        // Le bâtiment monte : le puits s'allonge par le haut
        for (int y = haut + 1; y <= haut + dy; y++)
        {
            for (int x = colonne.minX(); x <= colonne.maxX(); x++)
            {
                for (int z = colonne.minZ(); z <= colonne.maxZ(); z++)
                {
                    final BlockPos modele = new BlockPos(x, haut, z);
                    final BlockPos vers = versPuits(modele).atY(y);
                    final boolean mur = x == colonne.minX() || x == colonne.maxX() || z == colonne.minZ() || z == colonne.maxZ();
                    final boolean echelle = x == mine.getLadderLocation().getX() && z == mine.getLadderLocation().getZ();
                    if (mur)
                    {
                        parois.add(vers);
                    }
                    else
                    {
                        cellules.add(new CaptureBatiment.Cellule(modele, vers,
                          echelle ? tour.applyToBlockState(level.getBlockState(modele)) : Blocks.AIR.defaultBlockState(), null, false));
                    }
                }
            }
        }
    }

    private void prendre(final ServerLevel level, final BlockPos de, final BlockPos vers, final BlockState s, final boolean plein, final boolean mur,
      final RotationMirror tour)
    {
        if (plein || mur && (s.isAir() || !s.getFluidState().isEmpty() && s.canBeReplaced()))
        {
            parois.add(vers);
        }
        else if (!s.getFluidState().isEmpty() && s.canBeReplaced())
        {
            // L'eau qui a envahi le trou ne voyage pas
            cellules.add(new CaptureBatiment.Cellule(de, vers, Blocks.AIR.defaultBlockState(), null, false));
        }
        else
        {
            cellules.add(CaptureBatiment.saisir(level, de, vers, tour, t, Set.of()));
        }
    }

    private BlockPos versPuits(final BlockPos pos)
    {
        return t.deplacer(pos).atY(pos.getY());
    }

    /** Les galeries d'une mine : elles restent, sans plus d'accès, donc personne ne doit y rester. */
    private static List<BoundingBox> galeries(final BuildingMiner mine)
    {
        final List<BoundingBox> galeries = new ArrayList<>();
        final MinerLevelManagementModule module = mine.getFirstModuleOccurance(MinerLevelManagementModule.class);
        if (module != null)
        {
            for (final MinerLevel niveau : module.getLevels())
            {
                for (final MineNode n : niveau.getNodes().values())
                {
                    galeries.add(new BoundingBox(n.getX() - NOEUD, niveau.getDepth() - 2, n.getZ() - NOEUD, n.getX() + NOEUD, niveau.getDepth() + 7,
                      n.getZ() + NOEUD));
                }
            }
        }
        return galeries;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Carrière

    private void lireCarriere(final ServerLevel level, final IBuilding carriere, final Set<BlockPos> batiment)
    {
        final Blueprint plan = planDeFosse(level, carriere);
        if (plan == null)
        {
            throw new CaptureBatiment.PlanIntrouvable(carriere);
        }
        final BlockPos origine = carriere.getPosition().below(2).subtract(plan.getPrimaryBlockOffset());
        final boolean finie = carriere.getFirstModuleOccurance(QuarryModule.class).isFinished();
        final RotationMirror tour = RotationMirror.of(t.rotation(), Mirror.NONE);
        int bas = Integer.MAX_VALUE;
        for (int y = plan.getSizeY() - 1; y >= 0; y--)
        {
            final double part = creusee(level, plan, origine, y, batiment);
            if (part == 0 && !finie)
            {
                break;
            }
            bas = origine.getY() + y;
            for (int z = 0; z < plan.getSizeZ(); z++)
            {
                Tranches.souffler();
                for (int x = 0; x < plan.getSizeX(); x++)
                {
                    final BlockPos de = origine.offset(x, y, z);
                    final BlockState prevu = plan.getBlockState(new BlockPos(x, y, z));
                    if (batiment.contains(de) || prevu.is(ModBlocks.blockSubstitution.get()))
                    {
                        continue;
                    }
                    final BlockState s = level.getBlockState(de);
                    final boolean plein = plein(level, de, s);
                    if (!plein)
                    {
                        prises.add(de);
                    }
                    prendre(level, de, t.deplacer(de), s, plein, prevu.is(ModBlocks.blockSolidSubstitution.get()), tour);
                }
            }
            if (part < CREUSEE && !finie)
            {
                break;
            }
        }
        if (bas != Integer.MAX_VALUE)
        {
            fosses.add(new BoundingBox(origine.getX(), bas, origine.getZ(), origine.getX() + plan.getSizeX() - 1, origine.getY() + plan.getSizeY() - 1,
              origine.getZ() + plan.getSizeZ() - 1));
        }
    }

    /** Part des cases vides du plan qui le sont dans le monde, sur cette couche ; 1 si le plan n'y creuse rien. */
    private static double creusee(final ServerLevel level, final Blueprint plan, final BlockPos origine, final int y, final Set<BlockPos> batiment)
    {
        int vides = 0;
        int faites = 0;
        for (int z = 0; z < plan.getSizeZ(); z++)
        {
            Tranches.souffler();
            for (int x = 0; x < plan.getSizeX(); x++)
            {
                final BlockPos p = origine.offset(x, y, z);
                if (plan.getBlockState(new BlockPos(x, y, z)).isAir() && !batiment.contains(p))
                {
                    vides++;
                    faites += plein(level, p, level.getBlockState(p)) ? 0 : 1;
                }
            }
        }
        // Le fond n'est qu'un plancher : il ne prouve pas que la couche du dessus ait été atteinte
        return vides == 0 ? y == 0 ? 0 : 1 : (double) faites / vides;
    }

    /** Le plan de la fosse, par la même règle que l'ouvrier de MineColonies ({@code EntityAIQuarrier.getShaftPath}). */
    @Nullable
    private static Blueprint planDeFosse(final ServerLevel level, final IBuilding carriere)
    {
        String chemin = carriere.getBlueprintPath().replace('\\', '/').replace("1.blueprint", "shaft1.blueprint");
        if (!chemin.endsWith("shaft1.blueprint"))
        {
            chemin = chemin.replace(".blueprint", "shaft.blueprint");
        }
        if (level.getBlockEntity(carriere.getPosition()) instanceof TileEntityColonyBuilding hutte)
        {
            final List<String> etiquettes = hutte.getPositionedTags().getOrDefault(BlockPos.ZERO, List.of());
            if (!etiquettes.isEmpty() && etiquettes.getFirst().startsWith("shaft="))
            {
                final String nom = etiquettes.getFirst().substring("shaft=".length());
                chemin = nom.contains("/") ? nom : chemin.substring(0, chemin.lastIndexOf('/') + 1) + nom;
            }
        }
        if (!chemin.endsWith(".blueprint"))
        {
            chemin += ".blueprint";
        }
        final RotationMirror sens = CaptureBatiment.sens(carriere);
        final Blueprint plan = PlansLus.lire(level, carriere.getStructurePack(), chemin, sens);
        return plan != null ? plan : PlansLus.lire(level, "Minecolonies Original", chemin, sens);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Occupation

    /**
     * Vrai si le trou ne peut pas aller là-bas : bâtiment, puits ou galerie d'une autre mine, tunnel de route, bloc posé par
     * quelqu'un, fond du monde. À demander avant de rien changer ; le bâtiment lui-même ne compte pas.
     *
     * @param batiment les cases que le bâtiment libère ({@link CaptureBatiment#prises})
     */
    public boolean occupe(final ServerLevel level, final IColony colony, final List<IBuilding> ensemble, final Set<BlockPos> batiment)
    {
        if (!perdues.isEmpty())
        {
            return true;
        }
        final Set<BlockPos> arrivee = new HashSet<>(parois);
        cellules.forEach(c -> arrivee.add(c.vers()));
        if (arrivee.isEmpty())
        {
            return false;
        }
        final RouteRegistry routes = RouteRegistry.get(level.getServer());
        BoundingBox boite = null;
        for (final BlockPos p : arrivee)
        {
            Tranches.souffler();
            boite = boite == null ? new BoundingBox(p) : CaptureBatiment.union(boite, new BoundingBox(p));
            if (p.getY() <= level.getMinBuildHeight() || !level.isLoaded(p))
            {
                return true;
            }
            if (batiment.contains(p) || prises.contains(p))
            {
                continue;
            }
            final BlockState s = level.getBlockState(p);
            if (s.is(Blocks.BEDROCK) || !Terrain.natural(s) && !Terrain.clearable(level, p, s) || routes.roadBlock(p, s))
            {
                return true;
            }
        }
        for (final IBuilding autre : colony.getBuildingManager().getBuildings().values())
        {
            if (!ensemble.contains(autre) && croise(level, autre, boite))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean croise(final ServerLevel level, final IBuilding autre, final BoundingBox boite)
    {
        final BoundingBox murs = BoundingBox.fromCorners(autre.getCorners().getA(), autre.getCorners().getB());
        if (murs.intersects(boite))
        {
            return true;
        }
        if (autre instanceof BuildingMiner mine)
        {
            final BoundingBox colonne = colonne(level, mine, basDuBatiment(level, mine) - 1);
            return colonne != null && colonne.intersects(boite) || galeries(mine).stream().anyMatch(boite::intersects);
        }
        if (autre.hasModule(QuarryModule.class))
        {
            // Toute la fosse, même pas encore creusée : l'ouvrier y arrivera
            final Blueprint plan = planDeFosse(level, autre);
            if (plan != null)
            {
                final BlockPos origine = autre.getPosition().below(2).subtract(plan.getPrimaryBlockOffset());
                return BoundingBox.fromCorners(origine, origine.offset(plan.getSizeX() - 1, plan.getSizeY() - 1, plan.getSizeZ() - 1)).intersects(boite);
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Retirer, poser

    /** Une case du trou qui a changé depuis la lecture, ou null si elle ne voyage pas. */
    @Nullable
    CaptureBatiment.Cellule relire(final ServerLevel level, final BlockPos de)
    {
        for (final CaptureBatiment.Cellule c : cellules)
        {
            if (c.de().equals(de) && prises.contains(de))
            {
                return CaptureBatiment.saisir(level, de, c.vers(), RotationMirror.of(t.rotation(), Mirror.NONE), t, Set.of());
            }
        }
        return null;
    }

    public void retirer(final ServerLevel level)
    {
        CaptureBatiment.effacer(level, prises);
    }

    /**
     * Creuse et pose le trou à la nouvelle place, sans donner un seul bloc à personne, puis vérifie.
     *
     * @throws IllegalStateException s'il manque quelque chose
     */
    public void poser(final ServerLevel level)
    {
        final Set<BlockPos> creuses = new HashSet<>();
        cellules.forEach(c -> creuses.add(c.vers()));
        for (final BlockPos p : parois)
        {
            Tranches.souffler();
            if (!plein(level, p, level.getBlockState(p)))
            {
                murer(level, p);
            }
        }
        // L'eau et la lave du lieu ne doivent pas se déverser dans le trou
        for (final BlockPos p : creuses)
        {
            Tranches.souffler();
            for (final Direction d : Direction.values())
            {
                final BlockPos q = p.relative(d);
                final BlockState s = level.getBlockState(q);
                if (!creuses.contains(q) && !s.getFluidState().isEmpty() && (Terrain.natural(s) || Terrain.clearable(level, q, s)))
                {
                    murer(level, q);
                }
            }
        }
        CaptureBatiment.ecrire(level, cellules);
        final List<String> manques = CaptureBatiment.verifier(level, cellules);
        if (!manques.isEmpty())
        {
            throw new IllegalStateException("sous-sol mal reposé : " + manques.size() + " écarts, " + manques.subList(0, Math.min(8, manques.size())));
        }
    }

    private static void murer(final ServerLevel level, final BlockPos p)
    {
        level.removeBlockEntity(p);
        level.setBlock(p, roche(level, p), CaptureBatiment.DRAPEAUX);
    }

    static BlockState roche(final ServerLevel level, final BlockPos p)
    {
        final Block roche = level.dimensionType().ultraWarm() ? Blocks.NETHERRACK : p.getY() < 0 ? Blocks.DEEPSLATE : Blocks.STONE;
        return roche.defaultBlockState();
    }

    /** De la roche ou de la terre en place : ni un trou, ni un ouvrage. */
    static boolean plein(final ServerLevel level, final BlockPos pos, final BlockState s)
    {
        return Terrain.natural(s) && s.getFluidState().isEmpty() && s.isCollisionShapeFullBlock(level, pos);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Pour les autres

    /**
     * Où va une position du sous-sol (panneau d'un niveau de mine, personne dans le puits), ou null si elle n'y est pas, ou si
     * sa place a disparu.
     */
    @Nullable
    public BlockPos versArrivee(final BlockPos pos)
    {
        if (puits.stream().anyMatch(b -> b.isInside(pos)))
        {
            return pos.getY() < t.empriseArrivee().minY() ? versPuits(pos) : null;
        }
        return fosses.stream().anyMatch(b -> b.isInside(pos)) ? t.deplacer(pos) : null;
    }

    /** Ce qui devient inaccessible ou plein à l'ancienne place : colonne, fosse, galeries. */
    List<BoundingBox> anciennes()
    {
        final List<BoundingBox> boites = new ArrayList<>(puits);
        boites.addAll(fosses);
        boites.addAll(galeries);
        return boites;
    }

    /** Vrai si cette personne est dans l'ancien trou ou dans une galerie qui va perdre son accès. */
    boolean contient(final Entity e)
    {
        final BlockPos p = e.blockPosition();
        return puits.stream().anyMatch(b -> b.isInside(p)) || fosses.stream().anyMatch(b -> b.isInside(p)) || galeries.stream().anyMatch(b -> b.isInside(p));
    }

    /** La place de cette personne dans le nouveau trou, ou null (galerie, place disparue) : à remonter à la surface. */
    @Nullable
    Vec3 versArrivee(final Vec3 pos)
    {
        final BlockPos vers = versArrivee(BlockPos.containing(pos));
        if (vers == null)
        {
            return null;
        }
        final Vec3 v = t.deplacer(pos);
        return puits.stream().anyMatch(b -> b.isInside(BlockPos.containing(pos))) ? new Vec3(v.x, pos.y, v.z) : v;
    }

    /** Les boîtes creusées à la nouvelle place : personne ne doit y rester coincé. */
    List<BoundingBox> arrivees()
    {
        final List<BlockPos> toutes = new ArrayList<>(parois);
        cellules.forEach(c -> toutes.add(c.vers()));
        return BoundingBox.encapsulatingPositions(toutes).stream().toList();
    }
}
