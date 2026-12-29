package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.terrain.AncreSol;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.terrain.RegleSol;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.SondeSol;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Predicate;

/**
 * The ground under the ghost of a building placed from the catalogue: the height it is set at and the plan of the ground the
 * server will prepare (terrain/Sol), worked out as the server works it out — same footprint at the maximum level
 * ({@link PlacementCheck#maxBox}), same rule of what may not be touched ({@link RegleSol}), with the buildings the client sees.
 * The columns read are kept and read again a few at a time, each about every {@link #VIE_MS}: the ghost does not jump while the
 * mouse moves, and a changed world shows soon.
 */
public final class SolApercu
{
    private static final long VIE_MS = 600;
    private static final float[] MUR = {0.55f, 0.55f, 0.58f};

    /**
     * The ground's plan is worked out on this thread, never on the one that draws: on a slope it takes 5 to 30 ms, and it was
     * worked out again at every block the ghost moved (a fifth of the frame time, in jolts). {@link Sol} is a pure core: it only
     * sees the columns and settings handed to it. The world itself is only read by the drawing thread ({@link #avancer}).
     */
    private static final ExecutorService FIL = Executors.newSingleThreadExecutor(tache -> {
        final Thread fil = new Thread(tache, "Interregne-sol-apercu");
        fil.setDaemon(true);
        fil.setPriority(Thread.NORM_PRIORITY - 1);
        return fil;
    });
    /** Time given each frame to the columns a new spot needs, then to reading again those already shown. */
    private static final long LECTURE_NS = 1_500_000;
    private static final long RELECTURE_NS = 250_000;
    /** A column read longer ago than this is read again before it serves a new plan; those shown are read again all the time. */
    private static final long AGE_MAX_MS = 3000;
    /** Past this many columns kept, the oldest go (a long slide over the town). */
    private static final int LUES_MAX = 60_000;

    /** A column of the world as read, without the caller's « intouchable » (it depends on the spot), and when. */
    private static final class Lue
    {
        private Sol.Colonne colonne;
        private long quand;
    }

    private static final Long2ObjectOpenHashMap<Lue> LUES = new Long2ObjectOpenHashMap<>();
    private static WeakReference<Level> monde = new WeakReference<>(null);

    private record CleHauteur(int minX, int minZ, int maxX, int maxZ, PlacementCheck.Plan plan, String batiment, int decalage)
    {
    }

    /** What the plan of a spot depends on, the world aside. */
    private record Cle(BoundingBox emprise, PlacementCheck.Plan plan, String batiment, BlockPos ancre, int ancreHauteur)
    {
    }

    /**
     * The building in hand while it is being moved: gone from its old place by the time the ground is prepared, so neither a
     * neighbour nor something built there; the ground given back is taken as level with its own.
     */
    private record Partant(BlockPos hutte, BoundingBox emprise, int sol)
    {
        boolean contient(final int x, final int z)
        {
            return emprise.intersects(x, z, x, z);
        }
    }

    @Nullable
    private static Partant partant;

    @Nullable
    private static CleHauteur cleHauteur;
    private static int hauteurRetenue;
    /** The spot the published plan is of. */
    @Nullable
    private static Cle clePlan;
    /** The columns or the neighbours changed since the published plan: it is worked out again. */
    private static boolean perime;
    private static long contexteA;
    /** Counts the published plans: whoever shows one knows when to look again ({@link #version}). */
    private static int version;
    private static boolean hauteurProvisoire;
    @Nullable
    private static Sol.Plan plan;
    @Nullable
    private static Sol.Carte carte;
    @Nullable
    private static Contexte contexteDuPlan;
    private static Map<Long, Sol.Cible> modifiees = Map.of();
    /** The ghost's own box (its present level): the dig under it is drawn in the ghost's colour, not in earth's. */
    @Nullable
    private static BoundingBox fantome;
    /** The plan being worked out, or null. One at a time, carried through even if the ghost moves on: else a ghost kept moving would never have one. */
    @Nullable
    private static Travail travail;
    /** Where the reading again of the shown columns stands. */
    private static int relu;

    private SolApercu()
    {
    }

    /**
     * What the spot gives the core: the footprint at the maximum level, the untouchable columns, the neighbours' grounds.
     * {@code boites} and {@code ville} tell whether two readings of the same spot differ.
     */
    private record Contexte(Sol.Emprise emprise, SondeSol.Intouchable intouchable, List<Sol.Voisin> voisins, List<BoundingBox> boites, int ville,
                            @Nullable Partant partant)
    {
        boolean pareil(final Contexte autre)
        {
            return java.util.Objects.equals(partant, autre.partant) && emprise.equals(autre.emprise) && ville == autre.ville && boites.equals(autre.boites) && voisins.equals(autre.voisins);
        }
    }

    /** What the thread answers: a wider margin to read, or the plan. */
    private record Reponse(int marge, @Nullable Sol.Plan plan, Map<Long, Sol.Cible> parColonne)
    {
    }

    /** A plan on its way: columns read (drawing thread, within {@link #LECTURE_NS} a frame), then the core (its own thread), by steps. */
    private static final class Travail
    {
        private final Cle cle;
        private final Contexte ctx;
        private final int p;
        private final Sol.Reglages reglages;
        private final Sol.Bords bords;
        private final boolean pourLEau;
        private int tours;
        @Nullable
        private Lecture lecture;
        @Nullable
        private Sol.Carte lue;
        @Nullable
        private Future<Reponse> calcul;

        private Travail(final Level level, final Cle cle)
        {
            this.cle = cle;
            ctx = contexte(level, cle.emprise(), cle.plan(), cle.ancre(), cle.batiment());
            p = cle.ancre().getY() - cle.ancreHauteur();
            reglages = Sol.Reglages.config();
            bords = bords(level, cle.plan(), cle.ancre());
            pourLEau = pourLEau(level, cle.plan(), cle.ancreHauteur());
            lecture = new Lecture(ctx, Sol.PALIER);
        }

        /**
         * Goes on as far as it can now.
         *
         * @param jusquAuBout whether to wait for the core and read without limit (the order is about to leave)
         * @return the answer once the plan is ready, else null
         */
        @Nullable
        private Reponse avancer(final Level level, final boolean jusquAuBout)
        {
            while (true)
            {
                if (lecture != null)
                {
                    if (!lecture.avancer(level, jusquAuBout ? Long.MAX_VALUE : LECTURE_NS))
                    {
                        return null;
                    }
                    lue = lecture.carte();
                    lecture = null;
                    final Sol.Carte c = lue;
                    final boolean dernier = tours >= Sol.MARGE_MAX / Sol.PALIER;
                    calcul = FIL.submit(() -> calculer(c, dernier));
                }
                if (calcul == null || !jusquAuBout && !calcul.isDone())
                {
                    return null;
                }
                final Reponse reponse;
                try
                {
                    reponse = calcul.get();
                }
                catch (final InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                    return null;
                }
                catch (final ExecutionException e)
                {
                    throw new IllegalStateException("aperçu du sol", e.getCause());
                }
                calcul = null;
                if (reponse.plan() != null)
                {
                    return reponse;
                }
                tours++;
                lecture = new Lecture(ctx, reponse.marge());
            }
        }

        /** On {@link #FIL}: by steps, as the server reads ({@link SondeSol#lireParPaliers}), a spot on flat ground needs only the first. */
        private Reponse calculer(final Sol.Carte c, final boolean dernier)
        {
            if (!dernier)
            {
                final int marge = Sol.margeALire(c, ctx.emprise(), p, reglages, bords);
                if (marge > 0)
                {
                    return new Reponse(marge, null, Map.of());
                }
            }
            final Sol.Plan nouveau = pourLEau ? new Sol.Plan(Sol.Verdict.OK, "", p, 0, 0, List.of())
              : Sol.plan(c, ctx.emprise(), p, reglages, Sol.Mode.POSE, bords);
            final Map<Long, Sol.Cible> parColonne = new HashMap<>(nouveau.cibles().size() * 2);
            for (final Sol.Cible cible : nouveau.cibles())
            {
                parColonne.put(BlockPos.asLong(cible.x(), 0, cible.z()), cible);
            }
            return new Reponse(0, nouveau, parColonne);
        }
    }

    /** The map of the footprint and {@code marge} + 1 columns around, filled a slice at a time. */
    private static final class Lecture
    {
        private final Contexte ctx;
        private final int minX;
        private final int minZ;
        private final int largeur;
        private final int profondeur;
        private final Sol.Colonne[] colonnes;
        private int i;

        private Lecture(final Contexte ctx, final int marge)
        {
            this.ctx = ctx;
            final Sol.Emprise e = ctx.emprise();
            final int bord = marge + 1;
            minX = e.minX() - bord;
            minZ = e.minZ() - bord;
            largeur = e.maxX() + bord - minX + 1;
            profondeur = e.maxZ() + bord - minZ + 1;
            colonnes = new Sol.Colonne[largeur * profondeur];
        }

        /** @return whether the whole map is read */
        private boolean avancer(final Level level, final long budget)
        {
            final long debut = System.nanoTime();
            final long maintenant = net.minecraft.Util.getMillis();
            for (; i < colonnes.length; i++)
            {
                if ((i & 63) == 63 && System.nanoTime() - debut > budget)
                {
                    return false;
                }
                final int x = minX + i % largeur;
                final int z = minZ + i / largeur;
                Sol.Colonne c = ctx.partant() != null && ctx.partant().contient(x, z) ? new Sol.Colonne(ctx.partant().sol(), ctx.partant().sol(), 0)
                  : colonne(level, x, z, maintenant);
                if (!c.a(Sol.INCONNU) && !c.a(Sol.INTOUCHABLE) && ctx.intouchable().test(x, z))
                {
                    c = new Sol.Colonne(c.sol(), c.lit(), c.drapeaux() | Sol.INTOUCHABLE);
                }
                colonnes[i] = c;
            }
            return true;
        }

        private Sol.Carte carte()
        {
            return new Sol.Carte(minX, minZ, largeur, profondeur, colonnes);
        }
    }

    /** A column of the world, from those read less than {@link #AGE_MAX_MS} ago, or read now. */
    private static Sol.Colonne colonne(final Level level, final int x, final int z, final long maintenant)
    {
        final Lue gardee = LUES.get(BlockPos.asLong(x, 0, z));
        return gardee != null && maintenant - gardee.quand <= AGE_MAX_MS ? gardee.colonne : relire(level, x, z, gardee, maintenant);
    }

    private static Sol.Colonne relire(final Level level, final int x, final int z, @Nullable final Lue gardee, final long maintenant)
    {
        final Sol.Colonne c = SondeSol.lire(level, x, z, x, z, (a, b) -> false, null).en(x, z);
        if (c.a(Sol.INCONNU))
        {
            return gardee == null ? c : gardee.colonne;
        }
        if (gardee == null)
        {
            final Lue nouvelle = new Lue();
            nouvelle.colonne = c;
            nouvelle.quand = maintenant;
            LUES.put(BlockPos.asLong(x, 0, z), nouvelle);
            return c;
        }
        if (!c.equals(gardee.colonne))
        {
            // The world changed under a ghost that does not move: its height and its plan are worked out again
            cleHauteur = null;
            perime = true;
            gardee.colonne = c;
        }
        gardee.quand = maintenant;
        return gardee.colonne;
    }

    /**
     * The height P (the plan's ground layer) for the ghost at {@code ancre}, moved by the player's {@code decalage}: the
     * advised height (the median, a neighbour's ground within {@link Sol#AIMANT}, or what a close neighbour allows) plus the offset, kept
     * within {@code TERRA_DECALAGE} of the span from the median to it.
     *
     * @return {@link Sol#SANS_HAUTEUR} when the footprint has no free column read: the caller keeps the aimed height
     */
    static int hauteurConseillee(final Level level, final BoundingBox emprisePlan, final PlacementCheck.Plan planRef, final BlockPos ancre,
      final String buildingId, final int decalage, final boolean jusquAuBout)
    {
        frais(level);
        final CleHauteur cle = new CleHauteur(emprisePlan.minX(), emprisePlan.minZ(), emprisePlan.maxX(), emprisePlan.maxZ(), planRef, buildingId, decalage);
        if (cle.equals(cleHauteur))
        {
            return hauteurRetenue;
        }
        final Contexte[] lu = new Contexte[1];
        final boolean complet = PlacementCheck.complet(jusquAuBout, () -> lu[0] = contexte(level, emprisePlan, planRef, ancre, buildingId));
        final Contexte ctx = lu[0];
        final Lecture lecture = new Lecture(ctx, 0);
        lecture.avancer(level, Long.MAX_VALUE);
        final Sol.Carte lue = lecture.carte();
        final int mediane = Sol.hauteurConseillee(lue, ctx.emprise(), List.of());
        final int conseillee = Sol.hauteurConseillee(lue, ctx.emprise(), ctx.voisins());
        final int retenue;
        if (mediane == Sol.SANS_HAUTEUR)
        {
            retenue = Sol.SANS_HAUTEUR;
        }
        else
        {
            final int borne = Config.TERRA_DECALAGE.get();
            retenue = Mth.clamp(conseillee + decalage, Math.min(mediane, conseillee) - borne, Math.max(mediane, conseillee) + borne);
        }
        // A neighbour's plan is still being read: its ground may draw the height, asked again at the next frame
        cleHauteur = complet ? cle : null;
        hauteurProvisoire = !complet;
        hauteurRetenue = retenue;
        return retenue;
    }

    /**
     * To call each frame while a building from the catalogue is being placed: takes the plan in when it is ready, and has the
     * ghost's ground worked out where it stands ({@code ancre}, {@code ancreHauteur} blocks over its ground layer) when it
     * moved or the world changed under it.
     */
    static void actualiser(final Level level, final BoundingBox emprisePlan, final PlacementCheck.Plan planRef, final BlockPos ancre, final int ancreHauteur,
      final String buildingId)
    {
        frais(level);
        avancer(level, new Cle(emprisePlan, planRef, buildingId, ancre, ancreHauteur), false);
    }

    /**
     * The plan of this very spot, waited for: the order is about to leave, the verdict and the ground shown must be its own.
     */
    static void terminer(final Level level, final BoundingBox emprisePlan, final PlacementCheck.Plan planRef, final BlockPos ancre, final int ancreHauteur,
      final String buildingId)
    {
        frais(level);
        final Cle cle = new Cle(emprisePlan, planRef, buildingId, ancre, ancreHauteur);
        for (int i = 0; i < 3 && (!cle.equals(clePlan) || perime); i++)
        {
            avancer(level, cle, true);
        }
    }

    private static void avancer(final Level level, final Cle cle, final boolean jusquAuBout)
    {
        final long maintenant = net.minecraft.Util.getMillis();
        if (travail != null)
        {
            final Travail t = travail;
            final Reponse reponse = t.avancer(level, jusquAuBout);
            if (reponse == null)
            {
                return;
            }
            travail = null;
            clePlan = t.cle;
            plan = reponse.plan();
            carte = t.lue;
            contexteDuPlan = t.ctx;
            contexteA = maintenant;
            modifiees = reponse.parColonne();
            fantome = t.cle.emprise();
            version++;
        }
        if (cle.equals(clePlan) && !perime)
        {
            entretenir(level, cle, maintenant);
        }
        if (!cle.equals(clePlan) || perime)
        {
            final Travail[] nouveau = new Travail[1];
            if (!PlacementCheck.complet(jusquAuBout, () -> nouveau[0] = new Travail(level, cle)))
            {
                return;
            }
            perime = false;
            travail = nouveau[0];
            final Reponse vide = jusquAuBout ? null : travail.avancer(level, false);
            if (vide != null)
            {
                // Ready within the frame: taken in at the next one, by the way above
                travail.calcul = java.util.concurrent.CompletableFuture.completedFuture(vide);
            }
        }
    }

    /**
     * The ghost stands still: the shown columns are read again a few at a time, the neighbours and the town now and then. Only a
     * real change has the plan worked out again.
     */
    private static void entretenir(final Level level, final Cle cle, final long maintenant)
    {
        final Sol.Carte c = carte;
        if (c == null)
        {
            return;
        }
        final long debut = System.nanoTime();
        for (int k = 0; k < c.colonnes().length; k++)
        {
            if ((k & 15) == 15 && System.nanoTime() - debut > RELECTURE_NS)
            {
                break;
            }
            relu = (relu + 1) % c.colonnes().length;
            final int x = c.minX() + relu % c.largeur();
            final int z = c.minZ() + relu / c.largeur();
            final Lue gardee = LUES.get(BlockPos.asLong(x, 0, z));
            if (gardee != null && maintenant - gardee.quand < VIE_MS)
            {
                continue;
            }
            relire(level, x, z, gardee, maintenant);
            if (gardee == null && LUES.containsKey(BlockPos.asLong(x, 0, z)))
            {
                // Its chunk has come in
                perime = true;
            }
        }
        if (maintenant - contexteA > VIE_MS)
        {
            contexteA = maintenant;
            final Contexte[] lu = new Contexte[1];
            if (!PlacementCheck.complet(false, () -> lu[0] = contexte(level, cle.emprise(), cle.plan(), cle.ancre(), cle.batiment())))
            {
                return;
            }
            final Contexte ctx = lu[0];
            if (contexteDuPlan == null || !ctx.pareil(contexteDuPlan))
            {
                cleHauteur = null;
                perime = true;
            }
        }
    }

    /** Whether the last height advised lacked a neighbour's plan, still being read. */
    static boolean hauteurProvisoire()
    {
        return hauteurProvisoire;
    }

    static int version()
    {
        return version;
    }

    private record PlanLu(PlacementCheck.Plan plan, int ancreHauteur)
    {
    }

    /** What is read in the plan's file, block by block: once per plan, not at every move. Emptied with the world ({@link #frais}). */
    private static final Map<PlanLu, Boolean> POUR_L_EAU = new HashMap<>();
    /** The banks of a plan whose anchor would be at the origin. */
    private static final Map<PlacementCheck.Plan, Sol.Bords> BORDS = new HashMap<>();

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
        final PlanLu cle = new PlanLu(planRef, ancreHauteur);
        final Boolean su = POUR_L_EAU.get(cle);
        if (su != null)
        {
            return su;
        }
        final Blueprint blueprint = PlacementCheck.lire(level, planRef.pack(), planRef.path());
        final boolean eau = blueprint != null && RegleSol.pourLEau(blueprint, blueprint.getPrimaryBlockOffset().getY() - ancreHauteur);
        if (blueprint != null)
        {
            POUR_L_EAU.put(cle, eau);
        }
        return eau;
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
        Sol.Bords origine = BORDS.get(planRef);
        if (origine == null)
        {
            final Blueprint blueprint = PlacementCheck.lire(level, planRef.pack(), planRef.path());
            if (blueprint == null)
            {
                return Sol.Bords.AUCUN;
            }
            origine = RegleSol.bords(blueprint, BlockPos.ZERO, planRef.rotation());
            BORDS.put(planRef, origine);
        }
        if (origine.haut().length == 0)
        {
            return Sol.Bords.AUCUN;
        }
        final int[] haut = origine.haut().clone();
        for (int i = 0; i < haut.length; i++)
        {
            if (haut[i] != Sol.SANS_HAUTEUR)
            {
                haut[i] += ancre.getY();
            }
        }
        return new Sol.Bords(origine.minX() + ancre.getX(), origine.minZ() + ancre.getZ(), origine.largeur(), origine.profondeur(), haut);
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

    /** @param sol the ground its lowest layer stands on; {@code hutte} null when nothing is being moved any more */
    static void partant(@Nullable final BlockPos hutte, @Nullable final BoundingBox emprise, final int sol)
    {
        final Partant nouveau = hutte == null || emprise == null ? null : new Partant(hutte, emprise, sol);
        if (!java.util.Objects.equals(partant, nouveau))
        {
            vider();
            partant = nouveau;
        }
    }

    /** Nothing is being placed that the ground follows: the camp, a decoration, a path, the end of the mode. */
    static void vider()
    {
        if (plan == null && travail == null && cleHauteur == null)
        {
            return;
        }
        plan = null;
        carte = null;
        contexteDuPlan = null;
        fantome = null;
        modifiees = Map.of();
        clePlan = null;
        cleHauteur = null;
        perime = false;
        travail = null;
        version++;
    }

    /**
     * Drops the columns read of another world, and all of them past {@link #LUES_MAX}.
     */
    private static void frais(final Level level)
    {
        if (monde.get() != level)
        {
            monde = new WeakReference<>(level);
            LUES.clear();
            POUR_L_EAU.clear();
            BORDS.clear();
            cleHauteur = null;
            clePlan = null;
            travail = null;
        }
        else if (LUES.size() > LUES_MAX)
        {
            LUES.clear();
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
                return new Contexte(emprise, RegleSol.intouchable(p -> false, List.of()), List.of(), List.of(), -1, null);
            }
            // The town hall founds the town, which does not exist yet: only another town's land is untouchable (arbitrage, 3)
            final Predicate<BlockPos> libre = p -> villes.getColonyView(level, p) == null;
            return new Contexte(emprise, RegleSol.intouchable(parChunk(libre), List.of()), List.of(), List.of(), -2, null);
        }
        final List<BoundingBox> boites = new ArrayList<>();
        final List<Sol.Voisin> voisins = new ArrayList<>();
        for (final PlacementCheck.Voisin voisin : PlacementCheck.voisins(level, ville, placed, ancre))
        {
            if (partant != null && (partant.hutte().equals(voisin.building().getPosition()) || partant.hutte().equals(voisin.building().getParent())))
            {
                continue;
            }
            final BoundingBox b = voisin.existing();
            // One block more than the margin: a neighbour's box is untouchable one block around it
            if (b.maxX() + 1 >= emprise.minX() - Sol.MARGE_MAX - 1 && b.minX() - 1 <= emprise.maxX() + Sol.MARGE_MAX + 1
                  && b.maxZ() + 1 >= emprise.minZ() - Sol.MARGE_MAX - 1 && b.minZ() - 1 <= emprise.maxZ() + Sol.MARGE_MAX + 1)
            {
                boites.add(b);
            }
            if (b.maxX() >= emprise.minX() - Sol.MARGE_MAX && b.minX() <= emprise.maxX() + Sol.MARGE_MAX && b.maxZ() >= emprise.minZ() - Sol.MARGE_MAX
                  && b.minZ() <= emprise.maxZ() + Sol.MARGE_MAX)
            {
                final int p = plateau(level, voisin);
                if (p != Sol.SANS_HAUTEUR)
                {
                    voisins.add(new Sol.Voisin(RegleSol.emprise(b), p));
                }
            }
        }
        return new Contexte(emprise, RegleSol.intouchable(parChunk(p -> ville.isCoordInColony(level, p)), boites),
          voisins, boites, ville.getID(), partant);
    }

    /** A town's land goes by whole chunks: asked once per chunk of the spot, not once per column. */
    private static Predicate<BlockPos> parChunk(final Predicate<BlockPos> dansLaVille)
    {
        final Long2BooleanOpenHashMap chunks = new Long2BooleanOpenHashMap();
        return p -> {
            final long chunk = net.minecraft.world.level.ChunkPos.asLong(p);
            if (chunks.containsKey(chunk))
            {
                return chunks.get(chunk);
            }
            final boolean oui = dansLaVille.test(p);
            chunks.put(chunk, oui);
            return oui;
        };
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
        return plan == null ? Sol.SANS_HAUTEUR : building.getPosition().getY() - AncreSol.decalage(plan);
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
     * The ghost shows whole in a forest: over its footprint, what the screen holds in front of its volume (crowns, the ground's
     * own surface) is pushed back in depth to the far side of that volume, so that the ghost Structurize draws next covers it.
     * Nothing changes colour here, and the world stays as it is around the ghost.
     *
     * @param sol the ground block the building stands on
     */
    static void percer(final RenderLevelStageEvent event, final BoundingBox boite, final int sol)
    {
        final Vec3 camera = event.getCamera().getPosition();
        // Just under the top of the ground: the plan's own ground layer wins over the real one, what lies below stays hidden
        final float y0 = (float) (sol + 0.9 - camera.y);
        final float y1 = (float) (boite.maxY() + 1 - camera.y);
        final float x0 = (float) (boite.minX() - camera.x);
        final float x1 = (float) (boite.maxX() + 1 - camera.x);
        final float z0 = (float) (boite.minZ() - camera.z);
        final float z1 = (float) (boite.maxZ() + 1 - camera.z);
        if (y0 >= 0 || y1 <= y0)
        {
            return;
        }
        final Matrix4f m = event.getPoseStack().last().pose();
        final RenderType type = Types.percee();
        final com.mojang.blaze3d.vertex.BufferBuilder out = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(type.mode(), type.format());
        // Only the faces turned away from the camera: one at most per pixel
        quad(out, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        if (x0 < 0)
        {
            quad(out, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        }
        if (x1 > 0)
        {
            quad(out, m, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
        }
        if (z0 < 0)
        {
            quad(out, m, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
        }
        if (z1 > 0)
        {
            quad(out, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        }
        type.draw(out.buildOrThrow());
    }

    private static void quad(final com.mojang.blaze3d.vertex.BufferBuilder out, final Matrix4f m, final float... p)
    {
        for (int i = 0; i < 12; i += 3)
        {
            out.addVertex(m, p[i], p[i + 1], p[i + 2]).setColor(0xFFFFFFFF);
        }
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
        if (creux == Creux.FOSSE && TRAVERS.n > 0)
        {
            journal();
            sonder("fosse_avant");
            // Depth first, whatever is in front (the last face drawn wins), then the faces again where they are the nearest of
            // the pit: the pit replaces the ground, near faces over far ones. Drawn now, not through the frame's buffers: those
            // were drawn later in the frame, after Structurize's ghost and in another order (the depth of the pit showed only
            // at the translucent blocks, its colour never: raide16, T6), so the ground still covered the ghost
            TRAVERS.dessiner(Types.fosseProfondeur(), matrix, true);
            sonder("fosse_profondeur");
            TRAVERS.dessiner(Types.fosse(), matrix, true);
            sonder("fosse_couleur");
        }
        else if (creux == Creux.TRAVERS)
        {
            TRAVERS.dessiner(Types.travers(), matrix, false);
        }
        if (plein)
        {
            VISIBLE.dessiner(Types.visible(), matrix, false);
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

    /** The columns that cause a refusal, red over their present ground. */
    private static void dessinerFautives(final RenderLevelStageEvent event, final Sol.Plan p)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final Sol.Carte c = carte;
        if (p.fautives().isEmpty() || minecraft.level == null)
        {
            return;
        }
        if (p != rougePour)
        {
            rougePour = p;
            maillerFautives(minecraft.level, p, c);
        }
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        ROUGES.dessiner(Types.visible(), pose.last().pose(), false);
        pose.popPose();
    }

    private static final Maillage ROUGES = new Maillage();
    /** The refusal {@link #ROUGES} is of. */
    @Nullable
    private static Sol.Plan rougePour;

    private static void maillerFautives(final Level level, final Sol.Plan p, @Nullable final Sol.Carte c)
    {
        ROUGES.vider();
        final Map<Long, Integer> solsLus = new HashMap<>();
        for (final Sol.Point point : p.fautives())
        {
            final int x = point.x();
            final int z = point.z();
            final int sol = solLu(level, c, solsLus, x, z);
            if (sol == Sol.SANS_HAUTEUR)
            {
                continue;
            }
            final float y = sol + 1.05f;
            ROUGES.quad(x, y, z, x, y, z + 1, x + 1, y, z + 1, x + 1, y, z, ROUGE, 0.55f);
        }
    }

    /**
     * One pass over the columns: each one's new ground, and its faces toward the four neighbours. In the ghost's footprint no
     * fill is laid (no veil over the building, retour 1); the v1 diagnosis puts back the v1 colours.
     */
    private static void mailler(final Level level, final List<Sol.Cible> cibles, final float[] teinte, @Nullable final Sol.Carte lue,
      @Nullable final BoundingBox boite, final boolean v1)
    {
        VISIBLE.vider();
        TRAVERS.vider();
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
        final Sol.Colonne c = carte != null && carte.contient(x, z) ? carte.en(x, z)
          : level.hasChunk(x >> 4, z >> 4) ? colonne(level, x, z, net.minecraft.Util.getMillis()) : null;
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

    /** Quads sent to the graphics card once, when they change, then only drawn: a slope is thousands of them at every frame. */
    private static final class Maillage
    {
        private float[] v = new float[7 * 4 * 256];
        private int n;
        /** With each vertex's own alpha, and with all of them opaque (the pit); null until drawn that way. */
        @Nullable
        private VertexBuffer voile;
        @Nullable
        private VertexBuffer opaque;
        private boolean voileEnvoye;
        private boolean opaqueEnvoye;

        void vider()
        {
            n = 0;
            voileEnvoye = false;
            opaqueEnvoye = false;
        }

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

        void dessiner(final RenderType type, final Matrix4f matrix, final boolean plein)
        {
            if (n == 0)
            {
                return;
            }
            final VertexBuffer buffer;
            if (plein)
            {
                opaque = opaque == null ? new VertexBuffer(VertexBuffer.Usage.DYNAMIC) : opaque;
                buffer = opaque;
            }
            else
            {
                voile = voile == null ? new VertexBuffer(VertexBuffer.Usage.DYNAMIC) : voile;
                buffer = voile;
            }
            type.setupRenderState();
            buffer.bind();
            if (!(plein ? opaqueEnvoye : voileEnvoye))
            {
                buffer.upload(mesh(type, plein));
                opaqueEnvoye |= plein;
                voileEnvoye |= !plein;
            }
            // From the first vertex, so that the card's plain floats keep the hundredth of a block far from the world's centre
            final Matrix4f vue = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(matrix).translate(v[0], v[1], v[2]);
            buffer.drawWithShader(vue, RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            VertexBuffer.unbind();
            type.clearRenderState();
        }

        /** Lowest quads first: from above, the far ones before the near ones they show through. */
        private com.mojang.blaze3d.vertex.MeshData mesh(final RenderType type, final boolean plein)
        {
            final Integer[] ordre = new Integer[n / 28];
            java.util.Arrays.setAll(ordre, q -> q);
            java.util.Arrays.sort(ordre, java.util.Comparator.comparingDouble(q -> v[q * 28 + 1] + v[q * 28 + 8] + v[q * 28 + 15] + v[q * 28 + 22]));
            final com.mojang.blaze3d.vertex.BufferBuilder out = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(type.mode(), type.format());
            for (final int q : ordre)
            {
                for (int i = q * 28; i < q * 28 + 28; i += 7)
                {
                    out.addVertex(v[i] - v[0], v[i + 1] - v[1], v[i + 2] - v[2]).setColor(v[i + 3], v[i + 4], v[i + 5], plein ? 1f : v[i + 6]);
                }
            }
            return out.buildOrThrow();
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
        @Nullable
        private static RenderType percee;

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

        /** Depth only, and only further away than what the screen holds ({@link SolApercu#percer}). */
        static RenderType percee()
        {
            if (percee == null)
            {
                percee = create("interregne_sol_apercu_percee", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
                  com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 1024, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setCullState(NO_CULL)
                    .setDepthTestState(GREATER_DEPTH_TEST)
                    .setWriteMaskState(DEPTH_WRITE)
                    .createCompositeState(false));
            }
            return percee;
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
