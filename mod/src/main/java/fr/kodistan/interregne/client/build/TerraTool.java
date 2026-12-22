package fr.kodistan.interregne.client.build;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.client.colony.VilleJoueur;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.terrain.Pinceau;
import fr.kodistan.interregne.terrain.RegleSol;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.SondeSol;
import fr.kodistan.interregne.terrain.TerraAnnulerPayload;
import fr.kodistan.interregne.terrain.TerraPayload;
import fr.kodistan.interregne.terrain.Terraformation;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The terraforming tool in the build mode (conception C), on the model of {@link PathTool}: each left click stamps a square
 * of the brush on the ground, the zones together are worked by one gesture of {@link Pinceau}, drawn at their future height,
 * priced by the blocks moved, and sent in one packet; the server works everything out again on its own world.
 * <p>
 * The map is read here as the server reads it (same {@link SondeSol}, same {@link RegleSol} untouchable rule with the town's
 * buildings the client sees); the origin of each column is its present ground, so the preview is exact on a ground never
 * shaped before, and the server has the last word.
 */
public final class TerraTool
{
    /** Same pace as the path: the town's data reaches the client after a while. */
    private static final long REFRESH_MS = 1200;

    /** The squares' centres, in the order of the clicks (y = the ground clicked, for the outline). */
    private static final List<BlockPos> ZONES = new ArrayList<>();
    @Nullable
    private static BlockPos cursor;
    private static Pinceau.Mode mode = Pinceau.Mode.APLANIR;
    private static int cote;
    /** Aplanir: the ground of the first click's column, the height is this plus {@link #ecart}. */
    private static int solPremier;
    private static int ecart;
    /** Élever: blocks up (or down when negative), never 0. */
    private static int pas = 1;

    @Nullable
    private static IColonyView colony;
    @Nullable
    private static Sol.Carte carte;
    private static String carteCle = "";
    private static long carteA;
    private static String gesteCle = "";
    private static List<Sol.Cible> cibles = List.of();
    private static int blocs;
    private static List<PlacementCheck.Row> rows = List.of();

    /** The brush outline under the mouse: each border column's ground, read once per move. */
    private static String contourCle = "";
    private static List<float[]> contour = List.of();
    private static final Map<Long, List<float[]>> CONTOURS = new HashMap<>();

    /**
     * The zones of the last gesture sent, outlined on the ground {@link #TRACE_MS} so the player sees where it changed (naif j1,
     * 034 to 036): white, then fading. Their outline is read again now and then, the ground moving under it as the server works.
     */
    private static final long TRACE_MS = 15_000;
    private static final long TRACE_FONDU_MS = 5_000;
    private static final long TRACE_RELIRE_MS = 500;
    private static final List<BlockPos> TRACE = new ArrayList<>();
    private static int traceCote;
    private static long traceA;
    private static long traceLueA;
    private static List<List<float[]>> traceContours = List.of();

    private TerraTool()
    {
    }

    public static void reset()
    {
        ZONES.clear();
        cursor = null;
        mode = Pinceau.Mode.APLANIR;
        cote = Config.TERRA_PINCEAU_MOYEN.get();
        ecart = 0;
        pas = 1;
        TRACE.clear();
        forget();
    }

    private static void forget()
    {
        colony = null;
        carte = null;
        carteCle = "";
        gesteCle = "";
        cibles = List.of();
        blocs = 0;
        rows = List.of();
        contourCle = "";
        contour = List.of();
        CONTOURS.clear();
    }

    public static int zones()
    {
        return ZONES.size();
    }

    static boolean hasCursor()
    {
        return cursor != null;
    }

    public static Pinceau.Mode mode()
    {
        return mode;
    }

    public static void setMode(final Pinceau.Mode next)
    {
        mode = next;
        gesteCle = "";
    }

    public static int cote()
    {
        return cote;
    }

    /** One of the three brushes of the config. */
    public static void setCote(final int next)
    {
        if (next != cote)
        {
            cote = next;
            carteCle = "";
            CONTOURS.clear();
            contourCle = "";
        }
    }

    static int[] pinceaux()
    {
        return new int[] {Config.TERRA_PINCEAU_PETIT.get(), Config.TERRA_PINCEAU_MOYEN.get(), Config.TERRA_PINCEAU_GRAND.get()};
    }

    /** What the packet carries: the height aimed at (Aplanir), the step (Élever), nothing (Lisser). */
    public static int valeur()
    {
        return switch (mode)
        {
            case APLANIR -> solPremier + ecart;
            case ELEVER -> pas;
            case LISSER -> 0;
        };
    }

    /** Aplanir: the height over the first click's ground; Élever: the step. */
    static int ecart()
    {
        return ecart;
    }

    static int pas()
    {
        return pas;
    }

    /** Ctrl ↑↓: Aplanir moves the height a block, Élever changes its step (−limit to +limit, never 0); Lisser has none. */
    public static void decaler(final int d)
    {
        final int limite = Config.TERRA_LIMITE.get();
        if (mode == Pinceau.Mode.APLANIR)
        {
            ecart = Math.max(-limite, Math.min(limite, ecart + d));
        }
        else if (mode == Pinceau.Mode.ELEVER)
        {
            int next = pas + d;
            if (next == 0)
            {
                next = d > 0 ? 1 : -1;
            }
            pas = Math.max(-limite, Math.min(limite, next));
        }
        gesteCle = "";
    }

    /** The mouse points at this block of ground. */
    public static void aim(final BlockHitResult hit)
    {
        cursor = hit.getBlockPos();
    }

    /** Stamps a zone centred on the column under the mouse; the first one locks Aplanir's height on its ground. */
    public static void add(final BlockHitResult hit)
    {
        final BlockPos at = hit.getBlockPos();
        if (ZONES.size() >= Pinceau.MAX_ZONES || ZONES.stream().anyMatch(z -> z.getX() == at.getX() && z.getZ() == at.getZ()))
        {
            return;
        }
        if (ZONES.isEmpty())
        {
            final Level level = Minecraft.getInstance().level;
            final Terrain.Probe probe = level == null ? null : Terrain.probe(level, at.getX(), at.getZ());
            solPremier = probe != null && probe.loaded() ? probe.ground() : at.getY();
            ecart = 0;
        }
        ZONES.add(at);
        carteCle = "";
    }

    /** Takes the last zone back. */
    public static boolean undo()
    {
        if (ZONES.isEmpty())
        {
            return false;
        }
        ZONES.removeLast();
        carteCle = "";
        return true;
    }

    public static void clear()
    {
        ZONES.clear();
        ecart = 0;
        carteCle = "";
    }

    // --- Analysis ---

    /** What the client can tell of the gesture, made again when something changed or now and then. */
    public static List<PlacementCheck.Row> checks()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || ZONES.isEmpty())
        {
            colony = null;
            carte = null;
            cibles = List.of();
            blocs = 0;
            rows = List.of();
            return rows;
        }
        final String cle = ZONES + "|" + cote;
        final long now = Util.getMillis();
        if (!cle.equals(carteCle) || now - carteA > REFRESH_MS || carte == null)
        {
            carteCle = cle;
            carteA = now;
            lire(minecraft.level);
            gesteCle = "";
        }
        final String geste = cle + "|" + mode + "|" + valeur();
        if (!geste.equals(gesteCle))
        {
            gesteCle = geste;
            analyse();
        }
        return rows;
    }

    /** The columns of the squares and one more around them (the water rule and the smoothing's border), as the server reads them. */
    private static void lire(final Level level)
    {
        final int avant = cote / 2;
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (final BlockPos c : ZONES)
        {
            minX = Math.min(minX, c.getX() - avant - 1);
            minZ = Math.min(minZ, c.getZ() - avant - 1);
            maxX = Math.max(maxX, c.getX() - avant + cote);
            maxZ = Math.max(maxZ, c.getZ() - avant + cote);
        }
        colony = IColonyManager.getInstance().getClosestColonyView(level, ZONES.getFirst());
        final IColonyView ville = colony;
        final SondeSol.Intouchable intouchable;
        if (ville == null)
        {
            intouchable = (x, z) -> true;
        }
        else
        {
            final BoundingBox pres = new BoundingBox(minX, level.getMinBuildHeight(), minZ, maxX, level.getMaxBuildHeight(), maxZ);
            final List<BoundingBox> boites = new ArrayList<>();
            for (final PlacementCheck.Voisin voisin : PlacementCheck.voisins(level, ville, pres, null))
            {
                boites.add(voisin.existing());
            }
            intouchable = RegleSol.intouchable(p -> ville.isCoordInColony(level, p), boites);
        }
        final int largeur = maxX - minX + 1;
        final int profondeur = maxZ - minZ + 1;
        final Sol.Colonne[] colonnes = new Sol.Colonne[largeur * profondeur];
        java.util.Arrays.fill(colonnes, Sol.Colonne.HORS);
        // Only the squares and their ring: zones far apart must not read the whole rectangle between them
        for (final BlockPos c : ZONES)
        {
            for (int z = c.getZ() - avant - 1; z <= c.getZ() - avant + cote; z++)
            {
                for (int x = c.getX() - avant - 1; x <= c.getX() - avant + cote; x++)
                {
                    final int i = (x - minX) + largeur * (z - minZ);
                    if (colonnes[i] == Sol.Colonne.HORS)
                    {
                        colonnes[i] = SondeSol.lire(level, x, z, x, z, intouchable, null).en(x, z);
                    }
                }
            }
        }
        carte = new Sol.Carte(minX, minZ, largeur, profondeur, colonnes);
    }

    private static void analyse()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final List<PlacementCheck.Row> out = new ArrayList<>();
        final IColonyView ville = colony;
        boolean dehors = ville == null;
        if (ville != null && minecraft.level != null)
        {
            for (final BlockPos c : ZONES)
            {
                dehors |= !ville.isCoordInColony(minecraft.level, c);
            }
        }
        final int limite = Config.TERRA_LIMITE.get();
        final List<int[]> centres = new ArrayList<>();
        for (final BlockPos c : ZONES)
        {
            centres.add(new int[] {c.getX(), c.getZ()});
        }
        cibles = carte == null ? List.of() : Pinceau.geste(carte, centres, cote, mode, valeur(), limite, (x, z, sol) -> sol);
        blocs = Pinceau.blocs(cibles);
        if (dehors)
        {
            out.add(new PlacementCheck.Row(Ui.State.BAD, Terraformation.HORS_VILLE));
        }
        else if (cibles.isEmpty())
        {
            out.add(new PlacementCheck.Row(Ui.State.BAD, Terraformation.RIEN));
        }
        else if (mode == Pinceau.Mode.APLANIR)
        {
            int bornees = 0;
            for (final Sol.Cible c : cibles)
            {
                if (c.cible() != valeur())
                {
                    bornees++;
                }
            }
            if (bornees > 0)
            {
                out.add(new PlacementCheck.Row(Ui.State.WAIT, "Relief trop fort : " + bornees + (bornees > 1 ? " cases ne bougeront" : " case ne bougera") + " que de " + limite + (limite > 1 ? " blocs" : " bloc")));
            }
        }
        rows = out;
    }

    /** Whether the gesture can be sent: at least a zone, in the town, something to move. */
    public static boolean valid()
    {
        return !ZONES.isEmpty() && colony != null && !cibles.isEmpty() && rows.stream().noneMatch(row -> row.state() == Ui.State.BAD);
    }

    /** Blocks of ground the gesture moves (trees not counted). */
    public static int blocs()
    {
        return blocs;
    }

    // --- Price ---

    static boolean gratuit()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null && minecraft.player.isCreative() || offertParLeTuto();
    }

    /** The town's first gesture while the tutorial asks for it: the server takes nothing, the button must not ask. */
    static boolean offertParLeTuto()
    {
        final TutorialSyncPayload etat = ClientTutorial.state();
        if (etat == null)
        {
            return false;
        }
        final boolean saVille = colony == null || etat.colonyKey().equals(RegionalTreasury.keyOf(colony.getDimension(), colony.getID()));
        return TerraOffre.offert(etat.actif(), saVille, etat.etat());
    }

    public static long price()
    {
        return gratuit() ? 0 : BuildCosts.forTerra(blocs);
    }

    /** What the player and the town's treasury can pay together. */
    public static long owned()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null)
        {
            return 0;
        }
        return Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory())) + ClientTreasury.of(colony);
    }

    // --- Orders ---

    /** Sends the gesture; the server works it out again, charges it and answers by chat. */
    public static boolean send()
    {
        if (!valid() || colony == null)
        {
            return false;
        }
        final List<Integer> flat = new ArrayList<>();
        for (final BlockPos c : ZONES)
        {
            flat.add(c.getX());
            flat.add(c.getZ());
        }
        PacketDistributor.sendToServer(new TerraPayload(colony.getID(), mode.ordinal(), cote, valeur(), flat));
        TRACE.clear();
        TRACE.addAll(ZONES);
        traceCote = cote;
        traceA = Util.getMillis();
        traceLueA = 0;
        clear();
        return true;
    }

    /** The town the tool works for: the one under the zones, else the player's own; -1 without any. */
    static int ville()
    {
        if (colony != null)
        {
            return colony.getID();
        }
        final IColony own = VilleJoueur.ville();
        return own == null ? -1 : own.getID();
    }

    /** The server says the town's last gesture can be undone. */
    public static boolean annulable()
    {
        final int ville = ville();
        return ville >= 0 && ClientTerra.annulable(ville);
    }

    /** Asks the server to undo the town's last gesture. */
    public static boolean annuler()
    {
        if (!annulable())
        {
            return false;
        }
        PacketDistributor.sendToServer(new TerraAnnulerPayload(ville()));
        return true;
    }

    // --- Drawing ---

    private static final float[] OK = {0.30f, 0.80f, 0.30f};
    private static final float[] BAD = {0.95f, 0.25f, 0.20f};

    public static void render(final RenderLevelStageEvent event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            return;
        }
        if (!cibles.isEmpty())
        {
            SolApercu.dessiner(event, cibles, rows.stream().anyMatch(row -> row.state() == Ui.State.BAD) ? BAD : OK);
        }
        final float trace = traceAlpha();
        if (cursor == null && ZONES.isEmpty() && trace <= 0)
        {
            return;
        }
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final Matrix4f matrix = pose.last().pose();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        if (trace > 0)
        {
            for (final List<float[]> c : traceContours(minecraft.level))
            {
                outline(out, matrix, c, trace);
            }
        }
        for (final BlockPos zone : ZONES)
        {
            outline(out, matrix, contourOf(minecraft.level, zone), 0.5f);
        }
        if (cursor != null)
        {
            final String cle = cursor.getX() + "," + cursor.getZ() + "|" + cote;
            if (!cle.equals(contourCle))
            {
                contourCle = cle;
                contour = border(minecraft.level, cursor);
            }
            outline(out, matrix, contour, 0.9f);
        }
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    /** The last gesture's outline: full the first ten seconds, then fading out; 0 once it is gone. */
    private static float traceAlpha()
    {
        if (TRACE.isEmpty())
        {
            return 0;
        }
        final long age = Util.getMillis() - traceA;
        if (age >= TRACE_MS)
        {
            TRACE.clear();
            return 0;
        }
        final long fondu = TRACE_MS - TRACE_FONDU_MS;
        return age <= fondu ? 0.9f : 0.9f * (TRACE_MS - age) / (float) TRACE_FONDU_MS;
    }

    private static List<List<float[]>> traceContours(final Level level)
    {
        final long now = Util.getMillis();
        if (now - traceLueA > TRACE_RELIRE_MS)
        {
            traceLueA = now;
            final List<List<float[]>> lus = new ArrayList<>();
            for (final BlockPos zone : TRACE)
            {
                lus.add(border(level, zone, traceCote));
            }
            traceContours = lus;
        }
        return traceContours;
    }

    private static List<float[]> contourOf(final Level level, final BlockPos zone)
    {
        return CONTOURS.computeIfAbsent(BlockPos.asLong(zone.getX(), 0, zone.getZ()), k -> border(level, zone));
    }

    /**
     * The square's border columns, each {x, ground top, z, sides} where sides says which outer edges it carries (1 west, 2
     * east, 4 north, 8 south).
     */
    private static List<float[]> border(final Level level, final BlockPos centre)
    {
        return border(level, centre, cote);
    }

    private static List<float[]> border(final Level level, final BlockPos centre, final int cote)
    {
        final int avant = cote / 2;
        final int x0 = centre.getX() - avant;
        final int z0 = centre.getZ() - avant;
        final int x1 = x0 + cote - 1;
        final int z1 = z0 + cote - 1;
        final List<float[]> out = new ArrayList<>();
        for (int z = z0; z <= z1; z++)
        {
            for (int x = x0; x <= x1; x++)
            {
                final int sides = (x == x0 ? 1 : 0) | (x == x1 ? 2 : 0) | (z == z0 ? 4 : 0) | (z == z1 ? 8 : 0);
                if (sides == 0)
                {
                    continue;
                }
                final Terrain.Probe probe = Terrain.probe(level, x, z);
                if (probe.loaded())
                {
                    out.add(new float[] {x, probe.ground() + 1.06f, z, sides});
                }
            }
        }
        return out;
    }

    private static void outline(final VertexConsumer out, final Matrix4f m, final List<float[]> columns, final float a)
    {
        final float t = 0.14f;
        for (final float[] c : columns)
        {
            final float x = c[0];
            final float y = c[1];
            final float z = c[2];
            final int sides = (int) c[3];
            if ((sides & 1) != 0)
            {
                flat(out, m, x, y, z, x + t, z + 1, a);
            }
            if ((sides & 2) != 0)
            {
                flat(out, m, x + 1 - t, y, z, x + 1, z + 1, a);
            }
            if ((sides & 4) != 0)
            {
                flat(out, m, x, y, z, x + 1, z + t, a);
            }
            if ((sides & 8) != 0)
            {
                flat(out, m, x, y, z + 1 - t, x + 1, z + 1, a);
            }
        }
    }

    private static void flat(final VertexConsumer out, final Matrix4f m, final float xa, final float y, final float za, final float xb, final float zb,
      final float a)
    {
        out.addVertex(m, xa, y, za).setColor(1f, 1f, 1f, a);
        out.addVertex(m, xa, y, zb).setColor(1f, 1f, 1f, a);
        out.addVertex(m, xb, y, zb).setColor(1f, 1f, 1f, a);
        out.addVertex(m, xb, y, za).setColor(1f, 1f, 1f, a);
    }
}
