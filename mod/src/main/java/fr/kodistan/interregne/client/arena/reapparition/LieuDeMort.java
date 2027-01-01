package fr.kodistan.interregne.client.arena.reapparition;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Where the camera stands over the place of death: high enough to know the place again, with nothing in front of it.
 * Tried all around, on the whole picture and not only on its middle: a wall beside the way to the body used to cover half
 * of the screen, and a pit to swallow the camera.
 */
final class LieuDeMort
{
    private static final double[] AZIMUTS = {0, 0.4, -0.4, 0.8, -0.8, 1.2, -1.2, 1.6, -1.6, 2, -2, 2.4, -2.4, 2.8, -2.8, Math.PI};
    /** Height of the view in degrees, and what choosing it costs. */
    private static final double[][] PENTES = {{45, 0}, {35, 0.02}, {58, 0.05}, {72, 0.14}, {22, 0.16}};
    private static final double[] RECULS = {12, 9, 6.5, 4.5};
    private static final double[] COLONNES = {-0.95, -0.5, 0, 0.5, 0.95};
    private static final double[] LIGNES = {-0.9, -0.45, 0, 0.45, 0.9};
    private static final double CORPS = 0.6;

    private final ClientLevel monde;
    private final Entity joueur;
    private final Vec3 mort;
    @Nullable
    private final Vec3 tueur;
    private final double haut;
    private final double large;

    private LieuDeMort(final ClientLevel monde, final Entity joueur, final Vec3 mort, @Nullable final Vec3 tueur, final double fov)
    {
        this.monde = monde;
        this.joueur = joueur;
        this.mort = mort;
        this.tueur = tueur;
        this.haut = Math.tan(fov / 2);
        final var fenetre = Minecraft.getInstance().getWindow();
        this.large = haut * fenetre.getWidth() / Math.max(1, fenetre.getHeight());
    }

    /**
     * @param lacet where the player looked, in radians: the camera is behind them when it can be
     * @param tueur the killer's feet when they are close enough to be in the picture
     */
    static Vec3 oeil(final ClientLevel monde, final Entity joueur, final Vec3 mort, @Nullable final Vec3 tueur, final double lacet, final double fov)
    {
        final long debut = System.nanoTime();
        final Vec3 oeil = new LieuDeMort(monde, joueur, mort, tueur, fov).chercher(lacet);
        // All in the frame of the death: the time it takes is a hitch the player would feel
        InterregneMod.LOGGER.info("Réapparition : lieu de mort cadré en {} ms", (System.nanoTime() - debut) / 1_000_000.0);
        return oeil;
    }

    private Vec3 chercher(final double lacet)
    {
        final Vec3 centre = mort.add(0, 0.5, 0);
        Vec3 choix = null;
        double mieux = 0;
        for (final double azimut : AZIMUTS)
        {
            for (final double[] pente : PENTES)
            {
                final Vec3 recul = direction(lacet + azimut, Math.toRadians(pente[0]));
                for (final double distance : RECULS)
                {
                    final double cout = pente[1] + 0.05 * (RECULS[0] - distance) / 3 + 0.025 * Math.abs(azimut);
                    if (1 + CORPS - cout <= mieux)
                    {
                        continue;
                    }
                    final Vec3 oeil = centre.add(recul.scale(distance));
                    final double corps = corps(oeil, recul);
                    if (corps < 0.5 || 1 + CORPS * corps - cout <= mieux)
                    {
                        continue;
                    }
                    final double note = ouverture(oeil, recul, distance) + CORPS * corps - cout;
                    if (note > mieux)
                    {
                        mieux = note;
                        choix = oeil;
                    }
                }
            }
        }
        return choix != null ? choix : auPlusLoin(centre, lacet);
    }

    /** The share of the body, and of the killer, seen from there. */
    private double corps(final Vec3 oeil, final Vec3 recul)
    {
        final Vec3 cote = new Vec3(-recul.z, 0, recul.x).normalize().scale(0.9);
        final Vec3 sol = mort.add(0, 0.4, 0);
        int vus = 0;
        int total = 4;
        for (final Vec3 point : new Vec3[] {sol, sol.add(cote), sol.subtract(cote), mort.add(0, 1.6, 0)})
        {
            vus += libre(oeil, point) >= 1 ? 1 : 0;
        }
        if (tueur != null)
        {
            total++;
            vus += libre(oeil, tueur.add(0, 1.2, 0)) >= 1 ? 1 : 0;
        }
        return vus / (double) total;
    }

    /** How little of the picture is covered by what stands between the camera and the place. */
    private double ouverture(final Vec3 oeil, final Vec3 recul, final double distance)
    {
        final Vec3 droite = new Vec3(recul.z, 0, -recul.x).normalize();
        final Vec3 dessus = recul.cross(droite).normalize();
        double somme = 0;
        for (final double x : COLONNES)
        {
            for (final double y : LIGNES)
            {
                final Vec3 vers = recul.scale(-1).add(droite.scale(x * large)).add(dessus.scale(y * haut)).normalize();
                // To the ground of the place, or as far as past it
                final double attendu = Math.min(distance * 1.3, (oeil.y - mort.y) / Math.max(-vers.y, 0.05)) * 0.62;
                somme += libre(oeil, oeil.add(vers.scale(attendu)));
            }
        }
        return somme / (COLONNES.length * LIGNES.length);
    }

    /** Buried under something everywhere (a passage one block high): the longest way out there is. */
    private Vec3 auPlusLoin(final Vec3 centre, final double lacet)
    {
        Vec3 choix = centre.add(0, 1, 0);
        double mieux = 0;
        for (final double azimut : AZIMUTS)
        {
            for (final double pente : new double[] {45, 22, 8, 75})
            {
                final Vec3 recul = direction(lacet + azimut, Math.toRadians(pente));
                final double longueur = libre(centre, centre.add(recul.scale(RECULS[0]))) * RECULS[0] - 0.5;
                if (longueur > mieux + 0.5)
                {
                    mieux = longueur;
                    choix = centre.add(recul.scale(longueur));
                }
            }
        }
        return choix;
    }

    private static Vec3 direction(final double lacet, final double pente)
    {
        return new Vec3(Math.sin(lacet) * Math.cos(pente), Math.sin(pente), -Math.cos(lacet) * Math.cos(pente));
    }

    /** The share of this way before the first block, 1 when there is none. */
    private double libre(final Vec3 de, final Vec3 a)
    {
        final HitResult touche = monde.clip(new Regard(de, a, joueur));
        return touche.getType() == HitResult.Type.MISS ? 1 : Math.min(0.999, de.distanceTo(touche.getLocation()) / de.distanceTo(a));
    }

    /** What spoils a picture: glass too, but neither plants nor the barriers nobody sees. */
    private static final class Regard extends ClipContext
    {
        Regard(final Vec3 de, final Vec3 a, final Entity joueur)
        {
            super(de, a, Block.COLLIDER, Fluid.NONE, joueur);
        }

        @Override
        public VoxelShape getBlockShape(final BlockState state, final BlockGetter level, final BlockPos pos)
        {
            return state.is(Blocks.BARRIER) ? Shapes.empty() : super.getBlockShape(state, level, pos);
        }
    }
}
