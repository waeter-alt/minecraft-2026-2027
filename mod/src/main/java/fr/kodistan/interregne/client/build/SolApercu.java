package fr.kodistan.interregne.client.build;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.systems.RenderSystem;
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
import org.lwjgl.opengl.GL11;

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
    /** The ghost's own box (its present level): the dig under it is drawn in the ghost's colour, not in earth's. */
    @Nullable
    private static BoundingBox fantome;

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
        final Sol.Carte lue = carte(level, ctx, Sol.PALIER);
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
        final int p = ancre.getY() - ancreHauteur;
        final Sol.Reglages reglages = Sol.Reglages.config();
        final Sol.Bords bords = bords(level, planRef, ancre);
        final Sol.Carte lue = parPaliers(level, ctx, p, reglages, bords);
        final Sol.Plan nouveau = pourLEau(level, planRef, ancreHauteur)
          ? new Sol.Plan(Sol.Verdict.OK, "", p, 0, 0, java.util.List.of())
          : Sol.plan(lue, ctx.emprise(), p, reglages, Sol.Mode.POSE, bords);
        final Map<Long, Sol.Cible> parColonne = new HashMap<>();
        for (final Sol.Cible cible : nouveau.cibles())
        {
            parColonne.put(BlockPos.asLong(cible.x(), 0, cible.z()), cible);
        }
        clePlan = cle;
        plan = nouveau;
        carte = lue;
        modifiees = parColonne;
        fantome = emprisePlan;
    }

    /**
     * A plan made for water ({@link RegleSol#pourLEau}, the server's own rule): no ground is prepared, the button says
     * « Construire ».
     */
    private static boolean pourLEau(final Level level, final PlacementCheck.Plan planRef, final int ancreHauteur)
    {
        if (planRef.pack() == null || planRef.path() == null)
        {
            return false;
        }
        final Blueprint blueprint = PlacementCheck.lire(level, planRef.pack(), planRef.path());
        return blueprint != null && RegleSol.pourLEau(blueprint, blueprint.getPrimaryBlockOffset().getY() - ancreHauteur);
    }

    /**
     * The relief the plan raises itself (a Shire mound), read as the server reads it ({@link RegleSol#bords}) from the plan's
     * file and the ghost's rotation: the banks start from its top, not from P.
     */
    private static Sol.Bords bords(final Level level, final PlacementCheck.Plan planRef, final BlockPos ancre)
    {
        if (planRef.pack() == null || planRef.path() == null)
        {
            return Sol.Bords.AUCUN;
        }
        final Blueprint blueprint = PlacementCheck.lire(level, planRef.pack(), planRef.path());
        return blueprint == null ? Sol.Bords.AUCUN : RegleSol.bords(blueprint, ancre, planRef.rotation());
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
        fantome = null;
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
            if (b.maxX() >= emprise.minX() - Sol.MARGE_MAX && b.minX() <= emprise.maxX() + Sol.MARGE_MAX && b.maxZ() >= emprise.minZ() - Sol.MARGE_MAX
                  && b.minZ() <= emprise.maxZ() + Sol.MARGE_MAX)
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

    /**
     * The map read by steps, as the server reads it ({@link SondeSol#lireParPaliers}): the footprint and {@link Sol#PALIER} + 1
     * first, then the next step as long as the core asks for it. A spot on flat ground reads only the first step.
     */
    private static Sol.Carte parPaliers(final Level level, final Contexte ctx, final int hauteur, final Sol.Reglages reglages, final Sol.Bords bords)
    {
        Sol.Carte lue = carte(level, ctx, Sol.PALIER);
        for (int marge = Sol.margeALire(lue, ctx.emprise(), hauteur, reglages, bords), tours = 0; marge > 0 && tours < Sol.MARGE_MAX / Sol.PALIER;
             marge = Sol.margeALire(lue, ctx.emprise(), hauteur, reglages, bords), tours++)
        {
            lue = carte(level, ctx, marge);
        }
        return lue;
    }

    /** The map of the footprint and {@code marge} + 1 columns around, from the columns read, with this spot's untouchable ones. */
    private static Sol.Carte carte(final Level level, final Contexte ctx, final int marge)
    {
        final Sol.Emprise e = ctx.emprise();
        final int bord = marge + 1;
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
     * Dev switch (system property {@code interregne.apercu}, set at launch by {@code -D} or in game by {@code /apercu_dev}): the
     * layers of the v1 preview put back one by one for the diagnosis of Duncan's screen 1 (conception 1.2), and the front of a
     * plan without a door forced. Tokens, comma separated: {@code v1} (the v1 preview: veil over the whole footprint, dig under
     * the ghost in its colour seen through the ground, no pit), with {@code sansvoile}, {@code sanscreux} or {@code sansterrain}
     * (the real ground over the pit cut: the pit drawn) to cut one layer; {@code sansporte}; {@code journal} (the pit's GL state
     * in the log, with the depth under the pit's floor read at each stage). Empty: the v2 preview.
     */
    static boolean dev(final String jeton)
    {
        final String valeur = System.getProperty("interregne.apercu", "");
        if (valeur.isEmpty())
        {
            return false;
        }
        for (final String part : valeur.split(","))
        {
            if (part.trim().equals(jeton))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * The pit, before Structurize draws the ghost (stage AFTER_ENTITIES): where the real ground stands over the ground to be,
     * the bottom and the walls of the dig are drawn in full faces and replace that ground on the screen, depth included, so
     * that the ghost drawn next shows whole at the height it will be built (retour 1 de Duncan). A tree between the camera and
     * the pit is covered too: accepted. In the v1 diagnosis, the v1 dig seen through the ground instead.
     */
    static void dessinerFosse(final RenderLevelStageEvent event, final boolean pose)
    {
        final Sol.Plan p = plan;
        if (p == null || p.cibles().isEmpty())
        {
            return;
        }
        final boolean v1 = dev("v1");
        if (v1 && dev("sanscreux"))
        {
            return;
        }
        final boolean fosse = !v1 || dev("sansterrain");
        dessiner(event, p.cibles(), BuildMode.couleur(), pose ? 0.45f : 0.3f, carte, fantome, fosse ? Creux.FOSSE : Creux.TRAVERS, false);
    }

    /**
     * The ghost's new ground out of its footprint, in the colour of its checks, stronger once the ghost is set down: the fills
     * and their sides (stage AFTER_TRANSLUCENT_BLOCKS, the pit is drawn before). The columns of a refusal that still exists (deep
     * water, lava, rift) are tinted red.
     */
    static void dessiner(final RenderLevelStageEvent event, final boolean pose)
    {
        final Sol.Plan p = plan;
        if (p == null)
        {
            return;
        }
        if (p.refus())
        {
            dessinerFautives(event, p);
            return;
        }
        if (!p.cibles().isEmpty())
        {
            dessiner(event, p.cibles(), BuildMode.couleur(), pose ? 0.45f : 0.3f, carte, fantome, Creux.AUCUN, true);
        }
    }

    /**
     * Draws a ground to be, as a volume: each changed column's new ground at its future height, and the vertical faces where two
     * neighbouring columns (changed, or changed and not) will end at different heights. A fill floats over the old ground in the
     * given colour, its sides darker; a dig is drawn in earth colour at the bottom of the hole, with its walls, seen through the
     * ground that hides it; grey faces where an escarpment will stand. Columns not changed are not drawn. For the terraforming
     * tool.
     */
    public static void dessiner(final RenderLevelStageEvent event, final List<Sol.Cible> cibles, final float[] rgb)
    {
        dessiner(event, cibles, rgb, 0.4f, null, null, Creux.TRAVERS, true);
    }

    /** Dark earth, hardly saturated: a dig must not read as the amber or red of a warning (naif j1, 020). */
    private static final float[] TERRE = {0.36f, 0.28f, 0.21f};
    /** {@link #TERRE} for the legend of the levelling plate. */
    static final int TERRE_ARGB = 0xFF000000 | (int) (TERRE[0] * 255) << 16 | (int) (TERRE[1] * 255) << 8 | (int) (TERRE[2] * 255);
    private static final float[] PAROI = {0.26f, 0.20f, 0.15f};
    private static final float[] ROUGE = {0.95f, 0.25f, 0.20f};

    /** How the dig is drawn: not at all, through the ground (blended), or as a pit replacing the ground. */
    private enum Creux
    {
        AUCUN, TRAVERS, FOSSE
    }

    /** The faces of the last list drawn: worked out again only when the list, the map or the colour change, not each frame. */
    @Nullable
    private static List<Sol.Cible> maillees;
    @Nullable
    private static Sol.Carte mailleeSur;
    private static float[] mailleeTeinte = new float[4];
    @Nullable
    private static BoundingBox mailleeBoite;
    private static boolean mailleeV1;
    private static final Maillage VISIBLE = new Maillage();
    private static final Maillage TRAVERS = new Maillage();

    private static void dessiner(final RenderLevelStageEvent event, final List<Sol.Cible> cibles, final float[] rgb, final float alpha,
      @Nullable final Sol.Carte lue, @Nullable final BoundingBox boite, final Creux creux, final boolean plein)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (cibles.isEmpty() || minecraft.level == null)
        {
            return;
        }
        final float[] teinte = {rgb[0], rgb[1], rgb[2], alpha};
        final boolean v1 = dev("v1");
        if (cibles != maillees || lue != mailleeSur || !java.util.Arrays.equals(teinte, mailleeTeinte) || !java.util.Objects.equals(boite, mailleeBoite)
              || v1 != mailleeV1)
        {
            mailler(minecraft.level, cibles, teinte, lue, boite, v1);
            maillees = cibles;
            mailleeSur = lue;
            mailleeTeinte = teinte;
            mailleeBoite = boite;
            mailleeV1 = v1;
        }
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final Matrix4f matrix = pose.last().pose();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        if (creux == Creux.FOSSE && TRAVERS.n > 0)
        {
            journal();
            sonder("fosse_avant");
            // Depth first, whatever is in front (the last face drawn wins), then the faces again where they are the nearest of
            // the pit: the pit replaces the ground, near faces over far ones. Drawn now, not through the frame's buffers: those
            // were drawn later in the frame, after Structurize's ghost and in another order (the depth of the pit showed only
            // at the translucent blocks, its colour never: raide16, T6), so the ground still covered the ghost
            maintenant(Types.fosseProfondeur(), matrix);
            sonder("fosse_profondeur");
            maintenant(Types.fosse(), matrix);
            sonder("fosse_couleur");
        }
        else if (creux == Creux.TRAVERS && TRAVERS.n > 0)
        {
            TRAVERS.vers(buffers.getBuffer(Types.travers()), matrix, -1f);
            buffers.endBatch(Types.travers());
        }
        if (plein && VISIBLE.n > 0)
        {
            VISIBLE.vers(buffers.getBuffer(Types.visible()), matrix, -1f);
            buffers.endBatch(Types.visible());
        }
        pose.popPose();
    }

    private static long journalA;

    /**
     * Dev switch {@code journal}: once a second while the pit is drawn, what OpenGL really holds before it (depth test,
     * function, depth writes) and the size of the pit, in the log (diagnosis of raide16, T6).
     */
    private static void journal()
    {
        if (!dev("journal") || net.minecraft.Util.getMillis() - journalA < 1000)
        {
            return;
        }
        journalA = net.minecraft.Util.getMillis();
        final java.nio.ByteBuffer masque = org.lwjgl.BufferUtils.createByteBuffer(16);
        GL11.glGetBooleanv(GL11.GL_DEPTH_WRITEMASK, masque);
        int creusees = 0;
        int dansEmprise = 0;
        final Sol.Plan p = plan;
        final BoundingBox b = fantome;
        if (p != null)
        {
            for (final Sol.Cible c : p.cibles())
            {
                if (c.cible() < c.sol())
                {
                    creusees++;
                    if (b != null && c.x() >= b.minX() && c.x() <= b.maxX() && c.z() >= b.minZ() && c.z() <= b.maxZ())
                    {
                        dansEmprise++;
                    }
                }
            }
        }
        fr.kodistan.interregne.InterregneMod.LOGGER.info("[apercu_dev] fosse : P={} cibles={} creusees={} (emprise {}) faces={} ; GL avant : test={} fonction={} ecriture={}",
          p == null ? "?" : p.hauteur(), p == null ? 0 : p.cibles().size(), creusees, dansEmprise, TRAVERS.n / 28, GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
          GL11.glGetInteger(GL11.GL_DEPTH_FUNC), masque.get(0) != 0);
    }

    /** The probe's frame: a line written once a second, the depth read at each stage. */
    @Nullable
    private static StringBuilder sonde;
    private static long sondeA;
    @Nullable
    private static Vec3 sondePoint;

    /**
     * Dev switch {@code journal}: the depth of the screen where a dug column's new ground shows (the pit's floor), read at each
     * stage of a frame, once a second, against the depth that floor has: tells whether the pit was written and what wiped it.
     */
    static void sonder(final RenderLevelStageEvent event)
    {
        if (!dev("journal"))
        {
            return;
        }
        final RenderLevelStageEvent.Stage etage = event.getStage();
        if (etage == RenderLevelStageEvent.Stage.AFTER_SKY)
        {
            sonde = null;
            final Sol.Plan p = plan;
            final BoundingBox b = fantome;
            if (p == null || b == null || net.minecraft.Util.getMillis() - sondeA < 1000)
            {
                return;
            }
            Sol.Cible choisie = null;
            for (final Sol.Cible c : p.cibles())
            {
                if (c.cible() < c.sol() && c.x() > b.minX() && c.x() < b.maxX() && c.z() > b.minZ() && c.z() < b.maxZ()
                      && (choisie == null || c.sol() - c.cible() > choisie.sol() - choisie.cible()))
                {
                    choisie = c;
                }
            }
            if (choisie == null)
            {
                return;
            }
            sondeA = net.minecraft.Util.getMillis();
            sondePoint = new Vec3(choisie.x() + 0.5, choisie.cible() + 1.04, choisie.z() + 0.5);
            final Vec3 cam = event.getCamera().getPosition();
            final org.joml.Vector4f clip = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix())
              .transform(new org.joml.Vector4f((float) (sondePoint.x - cam.x), (float) (sondePoint.y - cam.y), (float) (sondePoint.z - cam.z), 1));
            sonde = new StringBuilder("[apercu_dev] sonde (" + choisie.x() + " " + choisie.z() + ", sol " + choisie.sol() + " -> " + choisie.cible()
              + ") profondeur du fond " + String.format(java.util.Locale.ROOT, "%.6f", (clip.z() / clip.w() + 1) / 2) + " ;");
            return;
        }
        if (sonde == null)
        {
            return;
        }
        sonde.append(' ').append(etage).append('=').append(lire());
        if (etage == RenderLevelStageEvent.Stage.AFTER_LEVEL)
        {
            fr.kodistan.interregne.InterregneMod.LOGGER.info(sonde.toString());
            sonde = null;
        }
    }

    /** The depth under the probe's point, read from the framebuffer now. */
    private static String lire()
    {
        final Vec3 p = sondePoint;
        final double[] f = p == null ? null : fr.kodistan.interregne.client.camera.AerialCamera.ecran(p);
        if (f == null || f[0] < 0 || f[0] > 1 || f[1] < 0 || f[1] > 1)
        {
            return "hors";
        }
        final com.mojang.blaze3d.pipeline.RenderTarget cible = Minecraft.getInstance().getMainRenderTarget();
        final int x = (int) (f[0] * cible.width);
        final int y = (int) ((1 - f[1]) * cible.height);
        final java.nio.FloatBuffer valeur = org.lwjgl.BufferUtils.createFloatBuffer(1);
        GL11.glReadPixels(x, y, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, valeur);
        return String.format(java.util.Locale.ROOT, "%.6f", valeur.get(0));
    }

    /** A probe inside the pit's drawing, between its passes. */
    private static void sonder(final String moment)
    {
        if (sonde != null)
        {
            sonde.append(' ').append(moment).append('=').append(lire());
        }
    }

    /** The pit's faces drawn at once with this type, out of any buffer the frame flushes later. */
    private static void maintenant(final RenderType type, final Matrix4f matrix)
    {
        final com.mojang.blaze3d.vertex.BufferBuilder builder = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(type.mode(), type.format());
        TRAVERS.vers(builder, matrix, 1f);
        final com.mojang.blaze3d.vertex.MeshData mesh = builder.build();
        if (mesh != null)
        {
            type.draw(mesh);
        }
    }

    /** The columns that cause a refusal, red over their present ground. */
    private static void dessinerFautives(final RenderLevelStageEvent event, final Sol.Plan p)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final Sol.Carte c = carte;
        if (p.fautives().isEmpty() || minecraft.level == null)
        {
            return;
        }
        final Maillage rouge = new Maillage();
        for (final Sol.Point point : p.fautives())
        {
            final int x = point.x();
            final int z = point.z();
            final int sol = solLu(minecraft.level, c, new HashMap<>(), x, z);
            if (sol == Sol.SANS_HAUTEUR)
            {
                continue;
            }
            final float y = sol + 1.05f;
            rouge.quad(x, y, z, x, y, z + 1, x + 1, y, z + 1, x + 1, y, z, ROUGE, 0.55f);
        }
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        rouge.vers(buffers.getBuffer(Types.visible()), pose.last().pose(), -1f);
        buffers.endBatch(Types.visible());
        pose.popPose();
    }

    /**
     * One pass over the columns: each one's new ground, and its faces toward the four neighbours. In the ghost's footprint no
     * fill is laid (no veil over the building, retour 1); the v1 diagnosis puts back the v1 colours.
     */
    private static void mailler(final Level level, final List<Sol.Cible> cibles, final float[] teinte, @Nullable final Sol.Carte lue,
      @Nullable final BoundingBox boite, final boolean v1)
    {
        VISIBLE.n = 0;
        TRAVERS.n = 0;
        final Map<Long, Sol.Cible> par = new HashMap<>();
        for (final Sol.Cible cible : cibles)
        {
            par.put(BlockPos.asLong(cible.x(), 0, cible.z()), cible);
        }
        final Map<Long, Integer> solsLus = new HashMap<>();
        final float a = teinte[3];
        final float aTerre = Math.min(0.6f, a + 0.15f);
        final int[][] cotes = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (final Sol.Cible cible : cibles)
        {
            final int x = cible.x();
            final int z = cible.z();
            final int h = cible.cible();
            final boolean creuse = h < cible.sol();
            final float y = h + 1.04f;
            final boolean sousFantome = boite != null && x >= boite.minX() && x <= boite.maxX() && z >= boite.minZ() && z <= boite.maxZ();
            if (creuse)
            {
                // v1: under the building itself the dig took the ghost's colour, and showed through its roof (screen 1)
                final boolean vert = v1 && sousFantome;
                TRAVERS.quad(x, y, z, x, y, z + 1, x + 1, y, z + 1, x + 1, y, z, vert ? teinte : TERRE, vert ? a : aTerre);
            }
            else if (v1 || !sousFantome)
            {
                VISIBLE.quad(x, y, z, x, y, z + 1, x + 1, y, z + 1, x + 1, y, z, teinte, a);
            }
            for (final int[] cote : cotes)
            {
                final int nx = x + cote[0];
                final int nz = z + cote[1];
                final Sol.Cible voisine = par.get(BlockPos.asLong(nx, 0, nz));
                final int hv;
                if (voisine != null)
                {
                    // Between two changed columns, the higher one draws the face
                    if (voisine.cible() >= h)
                    {
                        continue;
                    }
                    hv = voisine.cible();
                }
                else
                {
                    // An unknown neighbour (not loaded yet) has no face drawn against it, escarpment least of all
                    final int sol = solLu(level, lue, solsLus, nx, nz);
                    if (sol == Sol.SANS_HAUTEUR || sol == h)
                    {
                        continue;
                    }
                    hv = sol;
                }
                final float y0 = Math.min(h, hv) + 1;
                final float y1 = Math.max(h, hv) + 1;
                final float ax;
                final float az;
                final float bx;
                final float bz;
                if (cote[0] != 0)
                {
                    ax = bx = cote[0] > 0 ? x + 1 : x;
                    az = z;
                    bz = z + 1;
                }
                else
                {
                    az = bz = cote[1] > 0 ? z + 1 : z;
                    ax = x;
                    bx = x + 1;
                }
                // The face belongs to the lower side's hole when that side is dug, else to the higher side's fill
                final boolean basCreuse = hv < h ? voisine != null && voisine.cible() < voisine.sol() : creuse;
                if (basCreuse)
                {
                    TRAVERS.quad(ax, y0, az, ax, y1, az, bx, y1, bz, bx, y0, bz, PAROI, aTerre);
                }
                else if (h > hv && cible.nature() == Sol.Nature.SOUTENEMENT && h - hv >= 2)
                {
                    VISIBLE.quad(ax, y0, az, ax, y1, az, bx, y1, bz, bx, y0, bz, MUR, 0.8f);
                }
                else if (h > hv && h > cible.sol())
                {
                    final float[] flanc = {teinte[0] * 0.7f, teinte[1] * 0.7f, teinte[2] * 0.7f};
                    VISIBLE.quad(ax, y0, az, ax, y1, az, bx, y1, bz, bx, y0, bz, flanc, a);
                }
            }
        }
    }

    /**
     * The Y of the ground block a column will have once the ghost is built: the plan's new ground where it changes it, else the
     * present ground (columns read, or the world). Never {@link Sol#SANS_HAUTEUR}: the world's height map as a last resort.
     */
    static int solFutur(final Level level, final int x, final int z)
    {
        final Sol.Plan p = plan;
        if (p != null)
        {
            final Sol.Cible cible = modifiees.get(BlockPos.asLong(x, 0, z));
            if (cible != null)
            {
                return cible.cible();
            }
        }
        Sol.Colonne c = carte != null && carte.contient(x, z) ? carte.en(x, z) : LUES.get(BlockPos.asLong(x, 0, z));
        if (c == null && level.hasChunk(x >> 4, z >> 4))
        {
            c = SondeSol.lire(level, x, z, x, z, (a, b) -> false, null).en(x, z);
            if (!c.a(Sol.INCONNU))
            {
                LUES.put(BlockPos.asLong(x, 0, z), c);
            }
        }
        if (c != null && !c.a(Sol.INCONNU))
        {
            return c.sol();
        }
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
    }

    /** The present ground of a column the plan does not change: from the map read, else from the world, once. */
    private static int solLu(final Level level, @Nullable final Sol.Carte lue, final Map<Long, Integer> solsLus, final int x, final int z)
    {
        if (lue != null && lue.contient(x, z))
        {
            final Sol.Colonne c = lue.en(x, z);
            return c.a(Sol.INCONNU) ? Sol.SANS_HAUTEUR : c.sol();
        }
        return solsLus.computeIfAbsent(BlockPos.asLong(x, 0, z), k -> {
            final Sol.Colonne c = SondeSol.lire(level, x, z, x, z, (a, b) -> false, null).en(x, z);
            return c.a(Sol.INCONNU) ? Sol.SANS_HAUTEUR : c.sol();
        });
    }

    /** Quads kept as plain numbers (position, colour), sent again each frame without being worked out. */
    private static final class Maillage
    {
        private float[] v = new float[7 * 4 * 256];
        private int n;

        void quad(final float x0, final float y0, final float z0, final float x1, final float y1, final float z1, final float x2, final float y2,
          final float z2, final float x3, final float y3, final float z3, final float[] rgb, final float a)
        {
            if (n + 28 > v.length)
            {
                v = java.util.Arrays.copyOf(v, v.length * 2);
            }
            sommet(x0, y0, z0, rgb, a);
            sommet(x1, y1, z1, rgb, a);
            sommet(x2, y2, z2, rgb, a);
            sommet(x3, y3, z3, rgb, a);
        }

        private void sommet(final float x, final float y, final float z, final float[] rgb, final float a)
        {
            v[n++] = x;
            v[n++] = y;
            v[n++] = z;
            v[n++] = rgb[0];
            v[n++] = rgb[1];
            v[n++] = rgb[2];
            v[n++] = a;
        }

        /** @param alpha the alpha of every vertex, or a negative number to keep each one's own */
        void vers(final VertexConsumer out, final Matrix4f matrix, final float alpha)
        {
            for (int i = 0; i < n; i += 7)
            {
                out.addVertex(matrix, v[i], v[i + 1], v[i + 2]).setColor(v[i + 3], v[i + 4], v[i + 5], alpha < 0 ? v[i + 6] : alpha);
            }
        }
    }

    /** Coloured quads seen from both sides: hidden by the world as usual, or drawn through it (the bottom of a hole). */
    private static final class Types extends RenderType
    {
        @Nullable
        private static RenderType visible;
        @Nullable
        private static RenderType travers;
        @Nullable
        private static RenderType fosseProfondeur;
        @Nullable
        private static RenderType fosse;

        private Types()
        {
            super("", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 0, false,
              false, () -> {}, () -> {});
        }

        static RenderType visible()
        {
            if (visible == null)
            {
                visible = type("interregne_sol_apercu", LEQUAL_DEPTH_TEST);
            }
            return visible;
        }

        static RenderType travers()
        {
            if (travers == null)
            {
                travers = type("interregne_sol_apercu_travers", NO_DEPTH_TEST);
            }
            return travers;
        }

        /**
         * The pit's first pass: depth only, written whatever is in front. Vanilla's « always » test turns the depth test off,
         * which also stops depth writes: here it stays on with the function GL_ALWAYS.
         */
        static RenderType fosseProfondeur()
        {
            if (fosseProfondeur == null)
            {
                final DepthTestStateShard toujours = new DepthTestStateShard("always_written", GL11.GL_ALWAYS)
                {
                    @Override
                    public void setupRenderState()
                    {
                        RenderSystem.enableDepthTest();
                        RenderSystem.depthFunc(GL11.GL_ALWAYS);
                    }

                    @Override
                    public void clearRenderState()
                    {
                        RenderSystem.disableDepthTest();
                        RenderSystem.depthFunc(GL11.GL_LEQUAL);
                    }
                };
                fosseProfondeur = create("interregne_sol_apercu_fosse_profondeur", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
                  com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 4096, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setCullState(NO_CULL)
                    .setDepthTestState(toujours)
                    .setWriteMaskState(DEPTH_WRITE)
                    .createCompositeState(false));
            }
            return fosseProfondeur;
        }

        /** The pit's second pass: opaque faces where they are the nearest of the pit. */
        static RenderType fosse()
        {
            if (fosse == null)
            {
                fosse = create("interregne_sol_apercu_fosse", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
                  com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 4096, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .createCompositeState(false));
            }
            return fosse;
        }

        private static RenderType type(final String nom, final DepthTestStateShard profondeur)
        {
            return create(nom, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
              4096, false, true, CompositeState.builder()
                .setShaderState(POSITION_COLOR_SHADER)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setDepthTestState(profondeur)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false));
        }
    }
}
