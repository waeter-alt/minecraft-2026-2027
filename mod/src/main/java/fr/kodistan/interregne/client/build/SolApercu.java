package fr.kodistan.interregne.client.build;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.terrain.RegleSol;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.SondeSol;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The ground under the ghost of a building placed from the catalogue: the height it is set at and the plan of the ground the
 * server will prepare (terrain/Sol), worked out as the server works it out — same footprint at the maximum level
 * ({@link PlacementCheck#maxBox}), same rule of what may not be touched ({@link RegleSol}), with the buildings the client sees.
 * The columns read are kept {@link #VIE_MS}: the ghost does not jump while the mouse moves, and a changed world shows soon.
 */
public final class SolApercu
{
    private static final long VIE_MS = 600;
    private static final float[] MUR = {0.55f, 0.55f, 0.58f};

    /** Columns read, without the caller's « intouchable » (it depends on the spot): only the world's ground. */
    private static final Map<Long, Sol.Colonne> LUES = new HashMap<>();
    private static long luesA;
    private static WeakReference<Level> monde = new WeakReference<>(null);

    private static String cleHauteur = "";
    private static int hauteurRetenue;
    private static String clePlan = "";
    private static long planA;
    @Nullable
    private static Sol.Plan plan;
    @Nullable
    private static Sol.Carte carte;
    private static Map<Long, Sol.Cible> modifiees = Map.of();

    private SolApercu()
    {
    }

    /** What the spot gives the core: the footprint at the maximum level, the untouchable columns, the neighbours' grounds. */
    private record Contexte(Sol.Emprise emprise, SondeSol.Intouchable intouchable, int[] plateaux)
    {
    }

    /**
     * The height P (the plan's ground layer) for the ghost at {@code ancre}, moved by the player's {@code decalage}: the
     * advised height (the median, or a neighbour's ground within {@link Sol#AIMANT}) plus the offset, kept within
     * {@code TERRA_DECALAGE} of the median too, so that the server, whichever of the two it holds to, accepts it.
     *
     * @return {@link Sol#SANS_HAUTEUR} when the footprint has no free column read: the caller keeps the aimed height
     */
    static int hauteurConseillee(final Level level, final BoundingBox emprisePlan, final PlacementCheck.Plan planRef, final BlockPos ancre,
      final String buildingId, final int decalage)
    {
        frais(level);
        final String cle = emprisePlan.minX() + "," + emprisePlan.minZ() + "," + emprisePlan.maxX() + "," + emprisePlan.maxZ() + "|" + planRef + "|"
                             + buildingId + "|" + decalage;
        if (cle.equals(cleHauteur))
        {
            return hauteurRetenue;
        }
        final Contexte ctx = contexte(level, emprisePlan, planRef, ancre, buildingId);
        final Sol.Carte lue = carte(level, ctx);
        final int mediane = Sol.hauteurConseillee(lue, ctx.emprise(), null);
        final int conseillee = Sol.hauteurConseillee(lue, ctx.emprise(), ctx.plateaux());
        final int retenue;
        if (mediane == Sol.SANS_HAUTEUR)
        {
            retenue = Sol.SANS_HAUTEUR;
        }
        else
        {
            final int borne = Config.TERRA_DECALAGE.get();
            retenue = Mth.clamp(conseillee + decalage, mediane - borne, mediane + borne);
        }
        cleHauteur = cle;
        hauteurRetenue = retenue;
        return retenue;
    }

    /**
     * Works the ground's plan out again for the ghost where it stands ({@code ancre}, {@code ancreHauteur} blocks over its
     * ground layer), when it moved or the columns read grew old.
     */
    static void actualiser(final Level level, final BoundingBox emprisePlan, final PlacementCheck.Plan planRef, final BlockPos ancre, final int ancreHauteur,
      final String buildingId)
    {
        frais(level);
        final String cle = emprisePlan + "|" + planRef + "|" + buildingId + "|" + ancre;
        final long maintenant = net.minecraft.Util.getMillis();
        if (cle.equals(clePlan) && plan != null && maintenant - planA <= VIE_MS)
        {
            return;
        }
        planA = maintenant;
        final Contexte ctx = contexte(level, emprisePlan, planRef, ancre, buildingId);
        final Sol.Carte lue = carte(level, ctx);
        final Sol.Plan nouveau = Sol.plan(lue, ctx.emprise(), ancre.getY() - ancreHauteur, Sol.Reglages.config());
        final Map<Long, Sol.Cible> parColonne = new HashMap<>();
        for (final Sol.Cible cible : nouveau.cibles())
        {
            parColonne.put(BlockPos.asLong(cible.x(), 0, cible.z()), cible);
        }
        clePlan = cle;
        plan = nouveau;
        carte = lue;
        modifiees = parColonne;
    }

    /** The plan of the ghost's ground, or null when no building from the catalogue is being placed. */
    @Nullable
    static Sol.Plan plan()
    {
        return plan;
    }

    /** Whether the plan changes this column (its ground, a tree on it, or its face). */
    static boolean modifiee(final int x, final int z)
    {
        return modifiees.containsKey(BlockPos.asLong(x, 0, z));
    }

    /** Nothing is being placed that the ground follows: the camp, a decoration, a path, the end of the mode. */
    static void vider()
    {
        plan = null;
        carte = null;
        modifiees = Map.of();
        clePlan = "";
        cleHauteur = "";
    }

    /**
     * Drops the columns read when they are older than {@link #VIE_MS} or of another world.
     */
    private static void frais(final Level level)
    {
        final long maintenant = net.minecraft.Util.getMillis();
        if (monde.get() != level || maintenant - luesA > VIE_MS)
        {
            LUES.clear();
            luesA = maintenant;
            monde = new WeakReference<>(level);
            cleHauteur = "";
        }
    }

    private static Contexte contexte(final Level level, final BoundingBox emprisePlan, final PlacementCheck.Plan planRef, final BlockPos ancre,
      final String buildingId)
    {
        final BoundingBox placed = PlacementCheck.maxBox(level, emprisePlan, ancre, planRef);
        final Sol.Emprise emprise = RegleSol.emprise(placed);
        final IColonyManager villes = IColonyManager.getInstance();
        final IColonyView proche = villes.getClosestColonyView(level, ancre);
        final boolean hotelDeVille = "townhall".equals(buildingId);
        final IColonyView ville = hotelDeVille && (proche == null || !proche.isCoordInColony(level, ancre)) ? null : proche;
        if (ville == null)
        {
            if (!hotelDeVille)
            {
                // Out of any town: the spot is refused anyway (« Hors de ta ville »), nothing of the ground may be written
                return new Contexte(emprise, RegleSol.intouchable(p -> false, List.of()), new int[0]);
            }
            // The town hall founds the town, which does not exist yet: only another town's land is untouchable (arbitrage, 3)
            final Predicate<BlockPos> libre = p -> villes.getColonyView(level, p) == null;
            return new Contexte(emprise, RegleSol.intouchable(libre, List.of()), new int[0]);
        }
        final List<BoundingBox> boites = new ArrayList<>();
        final List<Integer> plateaux = new ArrayList<>();
        for (final PlacementCheck.Voisin voisin : PlacementCheck.voisins(level, ville, placed, ancre))
        {
            boites.add(voisin.existing());
            final BoundingBox b = voisin.existing();
            if (b.maxX() >= emprise.minX() - Sol.MARGE && b.minX() <= emprise.maxX() + Sol.MARGE && b.maxZ() >= emprise.minZ() - Sol.MARGE
                  && b.minZ() <= emprise.maxZ() + Sol.MARGE)
            {
                final int p = plateau(level, voisin);
                if (p != Sol.SANS_HAUTEUR)
                {
                    plateaux.add(p);
                }
            }
        }
        return new Contexte(emprise, RegleSol.intouchable(p -> ville.isCoordInColony(level, p), boites),
          plateaux.stream().mapToInt(Integer::intValue).toArray());
    }

    /** A neighbour's ground layer: its hut block less the anchor height of its plan. */
    private static int plateau(final Level level, final PlacementCheck.Voisin voisin)
    {
        final var building = voisin.building();
        if (building.getStructurePack() == null || building.getStructurePath() == null)
        {
            return Sol.SANS_HAUTEUR;
        }
        final Blueprint plan = PlacementCheck.lire(level, building.getStructurePack(), building.getStructurePath());
        return plan == null ? Sol.SANS_HAUTEUR : building.getPosition().getY() - BlueprintTagUtils.getGroundAnchorOffset(plan, 1);
    }

    /** The map the core needs (footprint, margin and one more), from the columns read, with this spot's untouchable ones. */
    private static Sol.Carte carte(final Level level, final Contexte ctx)
    {
        final Sol.Emprise e = ctx.emprise();
        final int bord = Sol.MARGE + 1;
        final int minX = e.minX() - bord;
        final int minZ = e.minZ() - bord;
        final int maxX = e.maxX() + bord;
        final int maxZ = e.maxZ() + bord;
        final int largeur = maxX - minX + 1;
        final Sol.Colonne[] colonnes = new Sol.Colonne[largeur * (maxZ - minZ + 1)];
        for (int z = minZ; z <= maxZ; z++)
        {
            for (int x = minX; x <= maxX; x++)
            {
                Sol.Colonne c = LUES.get(BlockPos.asLong(x, 0, z));
                if (c == null)
                {
                    c = SondeSol.lire(level, x, z, x, z, (a, b) -> false, null).en(x, z);
                    if (!c.a(Sol.INCONNU))
                    {
                        LUES.put(BlockPos.asLong(x, 0, z), c);
                    }
                }
                if (!c.a(Sol.INCONNU) && !c.a(Sol.INTOUCHABLE) && ctx.intouchable().test(x, z))
                {
                    c = new Sol.Colonne(c.sol(), c.lit(), c.drapeaux() | Sol.INTOUCHABLE);
                }
                colonnes[(x - minX) + largeur * (z - minZ)] = c;
            }
        }
        return new Sol.Carte(minX, minZ, largeur, maxZ - minZ + 1, colonnes);
    }

    // --- Drawing ---

    /**
     * The ghost's new ground, in the colour of its checks: stronger once the ghost is set down.
     */
    static void dessiner(final RenderLevelStageEvent event, final boolean pose)
    {
        final Sol.Plan p = plan;
        final Sol.Carte c = carte;
        if (p == null || p.cibles().isEmpty())
        {
            return;
        }
        dessiner(event, p.cibles(), BuildMode.couleur(), pose ? 0.45f : 0.3f, c);
    }

    /**
     * Draws a ground to be: each changed column at its future height when it rises (the new ground floats over the old), on
     * the present ground and darker when it is dug, and grey faces where a retaining wall will stand. Columns not changed are
     * not drawn. For the build mode and the terraforming tool.
     */
    public static void dessiner(final RenderLevelStageEvent event, final List<Sol.Cible> cibles, final float[] rgb)
    {
        dessiner(event, cibles, rgb, 0.4f, null);
    }

    private static void dessiner(final RenderLevelStageEvent event, final List<Sol.Cible> cibles, final float[] rgb, final float alpha,
      @Nullable final Sol.Carte lue)
    {
        if (cibles.isEmpty())
        {
            return;
        }
        final Map<Long, Sol.Cible> par = new HashMap<>();
        for (final Sol.Cible cible : cibles)
        {
            par.put(BlockPos.asLong(cible.x(), 0, cible.z()), cible);
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final Matrix4f matrix = pose.last().pose();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        for (final Sol.Cible cible : cibles)
        {
            final int x = cible.x();
            final int z = cible.z();
            final boolean creuse = cible.cible() < cible.sol();
            final float k = creuse ? 0.55f : 1f;
            final float y = Math.max(cible.cible(), cible.sol()) + 1.04f;
            final float r = rgb[0] * k;
            final float g = rgb[1] * k;
            final float b = rgb[2] * k;
            out.addVertex(matrix, x, y, z).setColor(r, g, b, alpha);
            out.addVertex(matrix, x, y, z + 1).setColor(r, g, b, alpha);
            out.addVertex(matrix, x + 1, y, z + 1).setColor(r, g, b, alpha);
            out.addVertex(matrix, x + 1, y, z).setColor(r, g, b, alpha);
            if (cible.nature() == Sol.Nature.SOUTENEMENT)
            {
                mur(out, matrix, cible, par, lue, 1, 0);
                mur(out, matrix, cible, par, lue, -1, 0);
                mur(out, matrix, cible, par, lue, 0, 1);
                mur(out, matrix, cible, par, lue, 0, -1);
            }
        }
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    /**
     * The grey face of a retaining wall column on one side, where the neighbour's ground ends 2 blocks or more lower.
     */
    private static void mur(final VertexConsumer out, final Matrix4f matrix, final Sol.Cible cible, final Map<Long, Sol.Cible> par,
      @Nullable final Sol.Carte lue, final int dx, final int dz)
    {
        final int nx = cible.x() + dx;
        final int nz = cible.z() + dz;
        final Sol.Cible voisine = par.get(BlockPos.asLong(nx, 0, nz));
        final int bas;
        if (voisine != null)
        {
            bas = voisine.cible();
        }
        else if (lue != null && lue.contient(nx, nz) && !lue.en(nx, nz).a(Sol.INCONNU))
        {
            bas = lue.en(nx, nz).sol();
        }
        else
        {
            return;
        }
        if (cible.cible() - bas < 2)
        {
            return;
        }
        final float y0 = bas + 1;
        final float y1 = cible.cible() + 1;
        // The face on the side of the neighbour, as two corners along it
        final float ax;
        final float az;
        final float bx;
        final float bz;
        if (dx != 0)
        {
            ax = bx = dx > 0 ? cible.x() + 1 : cible.x();
            az = cible.z();
            bz = cible.z() + 1;
        }
        else
        {
            az = bz = dz > 0 ? cible.z() + 1 : cible.z();
            ax = cible.x();
            bx = cible.x() + 1;
        }
        final float a = 0.6f;
        // Both faces: the camera may be on either side
        out.addVertex(matrix, ax, y0, az).setColor(MUR[0], MUR[1], MUR[2], a);
        out.addVertex(matrix, ax, y1, az).setColor(MUR[0], MUR[1], MUR[2], a);
        out.addVertex(matrix, bx, y1, bz).setColor(MUR[0], MUR[1], MUR[2], a);
        out.addVertex(matrix, bx, y0, bz).setColor(MUR[0], MUR[1], MUR[2], a);
        out.addVertex(matrix, bx, y0, bz).setColor(MUR[0], MUR[1], MUR[2], a);
        out.addVertex(matrix, bx, y1, bz).setColor(MUR[0], MUR[1], MUR[2], a);
        out.addVertex(matrix, ax, y1, az).setColor(MUR[0], MUR[1], MUR[2], a);
        out.addVertex(matrix, ax, y0, az).setColor(MUR[0], MUR[1], MUR[2], a);
    }
}
