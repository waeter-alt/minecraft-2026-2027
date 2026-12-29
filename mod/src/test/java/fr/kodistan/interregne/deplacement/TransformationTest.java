package fr.kodistan.interregne.deplacement;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le bâtiment tourne et glisse d'un bloc, revient exactement, et rien hors de son emprise ne bouge. */
class TransformationTest
{
    /** Coordonnées négatives et ancre décentrée : les deux pièges d'une rotation. */
    private static final BlockPos ANCIENNE = new BlockPos(-10, 64, 5);
    private static final BlockPos NOUVELLE = new BlockPos(100, 70, -200);
    private static final BoundingBox EMPRISE = new BoundingBox(-12, 63, 4, -7, 68, 12);

    private static Transformation vers(final Rotation rotation)
    {
        return new Transformation(ANCIENNE, NOUVELLE, rotation, EMPRISE);
    }

    @Test
    void lesQuatreRotationsTournentAutourDeLAncre()
    {
        // 2 à l'est, 1 en haut, 3 au sud de l'ancre
        final BlockPos pos = ANCIENNE.offset(2, 1, 3);
        assertEquals(NOUVELLE.offset(2, 1, 3), vers(Rotation.NONE).appliquer(pos));
        assertEquals(NOUVELLE.offset(-3, 1, 2), vers(Rotation.CLOCKWISE_90).appliquer(pos));
        assertEquals(NOUVELLE.offset(-2, 1, -3), vers(Rotation.CLOCKWISE_180).appliquer(pos));
        assertEquals(NOUVELLE.offset(3, 1, -2), vers(Rotation.COUNTERCLOCKWISE_90).appliquer(pos));
    }

    @ParameterizedTest
    @EnumSource(Rotation.class)
    void chaqueBlocVaDansLEmpriseDArriveeEtRevient(final Rotation rotation)
    {
        final Transformation t = vers(rotation);
        final Transformation retour = t.inverse();
        assertEquals(NOUVELLE, t.appliquer(ANCIENNE));
        assertEquals(EMPRISE, retour.empriseArrivee());
        assertEquals(t, retour.inverse());

        final Set<BlockPos> arrivees = new HashSet<>();
        for (final BlockPos pos : BlockPos.betweenClosed(EMPRISE.minX(), EMPRISE.minY(), EMPRISE.minZ(), EMPRISE.maxX(), EMPRISE.maxY(), EMPRISE.maxZ()))
        {
            final BlockPos arrivee = t.appliquer(pos);
            assertTrue(t.empriseArrivee().isInside(arrivee), () -> arrivee + " hors de " + t.empriseArrivee());
            assertEquals(pos.immutable(), retour.appliquer(arrivee));
            arrivees.add(arrivee);

            final Vec3 centre = t.appliquer(Vec3.atCenterOf(pos));
            assertEquals(Vec3.atCenterOf(arrivee), centre, "une entité au centre d'un bloc suit ce bloc");
        }
        assertEquals(EMPRISE.getXSpan() * EMPRISE.getYSpan() * EMPRISE.getZSpan(), arrivees.size());
    }

    @ParameterizedTest
    @EnumSource(Rotation.class)
    void unePositionDecimaleRevientBordsCompris(final Rotation rotation)
    {
        final Transformation t = vers(rotation);
        for (final Vec3 pos : List.of(new Vec3(-9.97, 64.0625, 7.3), new Vec3(-12, 63, 4), new Vec3(-6, 68.5, 13), new Vec3(-12, 65, 13)))
        {
            final Vec3 arrivee = t.appliquer(pos);
            assertTrue(t.inverse().contient(arrivee), () -> pos + " arrive hors emprise : " + arrivee);
            assertTrue(pos.distanceTo(t.inverse().appliquer(arrivee)) < 1.0E-9, () -> pos + " ne revient pas");
        }
    }

    @ParameterizedTest
    @EnumSource(Rotation.class)
    void horsEmpriseRienNeBouge(final Rotation rotation)
    {
        final Transformation t = vers(rotation);
        for (final BlockPos pos : List.of(new BlockPos(-13, 64, 5), new BlockPos(-6, 64, 5), new BlockPos(-10, 62, 5),
          new BlockPos(-10, 69, 5), new BlockPos(-10, 64, 3), new BlockPos(-10, 64, 13)))
        {
            assertEquals(pos, t.appliquer(pos));
            assertEquals(Vec3.atCenterOf(pos), t.appliquer(Vec3.atCenterOf(pos)));
        }
    }

    @Test
    void unePositionMutableNEstPasGardee()
    {
        final BlockPos.MutableBlockPos curseur = new BlockPos.MutableBlockPos(0, 0, 0);
        final BlockPos rendu = vers(Rotation.NONE).appliquer(curseur);
        curseur.set(9, 9, 9);
        assertEquals(new BlockPos(0, 0, 0), rendu);
    }

    @ParameterizedTest
    @EnumSource(Rotation.class)
    void lesDirectionsEtLesAnglesTournentCommeLesBlocs(final Rotation rotation)
    {
        final Transformation t = vers(rotation);
        for (final Direction d : Direction.values())
        {
            assertEquals(t.deplacer(ANCIENNE.relative(d)), NOUVELLE.relative(t.tourner(d)));
            assertEquals(d, t.inverse().tourner(t.tourner(d)));
            if (d.getAxis().isHorizontal())
            {
                assertEquals(t.tourner(d), Direction.fromYRot(t.tourner(d.toYRot())));
            }
        }
        assertEquals(Direction.UP, t.tourner(Direction.UP));
        assertEquals(-33.5F, t.inverse().tourner(t.tourner(-33.5F)), 1.0E-4F);
    }

    @ParameterizedTest
    @EnumSource(Rotation.class)
    void leNbtRendLaMemeTransformation(final Rotation rotation)
    {
        assertEquals(vers(rotation), Transformation.lire(vers(rotation).ecrire()));
    }

    @Test
    void unNbtIncompletEstRefuse()
    {
        assertThrows(IllegalArgumentException.class, () -> Transformation.lire(new CompoundTag()));
        for (final String cle : vers(Rotation.NONE).ecrire().getAllKeys())
        {
            final CompoundTag tag = vers(Rotation.NONE).ecrire();
            tag.remove(cle);
            assertThrows(IllegalArgumentException.class, () -> Transformation.lire(tag), cle);
        }
        final CompoundTag tag = vers(Rotation.NONE).ecrire();
        tag.putString("rotation", "inconnue");
        assertThrows(IllegalArgumentException.class, () -> Transformation.lire(tag));
    }

    @ParameterizedTest
    @EnumSource(Rotation.class)
    void laDemandeArriveCommeEnvoyee(final Rotation rotation)
    {
        for (final boolean averti : new boolean[] {false, true})
        {
            final DeplacementDemandePayload envoyee = new DeplacementDemandePayload(3, ANCIENNE, NOUVELLE, rotation, averti, !averti);
            final RegistryFriendlyByteBuf buf = tampon();
            DeplacementDemandePayload.STREAM_CODEC.encode(buf, envoyee);
            assertEquals(envoyee, DeplacementDemandePayload.STREAM_CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
        }
    }

    @Test
    void laReponseArriveCommeEnvoyee()
    {
        final DeplacementDemandePayload demande = new DeplacementDemandePayload(3, ANCIENNE, NOUVELLE, Rotation.CLOCKWISE_90, false, false);
        final DeplacementReponsePayload accord = DeplacementReponsePayload.accord(demande, List.of());
        final DeplacementReponsePayload refus = DeplacementReponsePayload.refus(demande, Component.literal("Une route passe ici."));
        final DeplacementReponsePayload avertissement = DeplacementReponsePayload.avertissement(demande, List.of(ANCIENNE, ANCIENNE.above()));
        for (final DeplacementReponsePayload envoyee : List.of(accord, refus, avertissement))
        {
            assertEquals(envoyee, allerRetour(envoyee));
        }
        assertFalse(accord.avertir());
        assertFalse(refus.avertir());
        assertTrue(avertissement.avertir());
        assertEquals("Une route passe ici.", allerRetour(refus).message().getString());
    }

    @Test
    void tropDeBlocsDuJoueurGardeLeVraiCompte()
    {
        final DeplacementDemandePayload demande = new DeplacementDemandePayload(3, ANCIENNE, NOUVELLE, Rotation.NONE, false, true);
        final int total = DeplacementReponsePayload.MAX_POSITIONS + 500;
        final DeplacementReponsePayload recue = allerRetour(DeplacementReponsePayload.accord(demande,
          IntStream.range(0, total).mapToObj(i -> new BlockPos(i, 64, -i)).toList()));
        assertEquals(total, recue.blocs());
        assertEquals(DeplacementReponsePayload.MAX_POSITIONS, recue.positions().size());
    }

    private static DeplacementReponsePayload allerRetour(final DeplacementReponsePayload envoyee)
    {
        final RegistryFriendlyByteBuf buf = tampon();
        DeplacementReponsePayload.STREAM_CODEC.encode(buf, envoyee);
        final DeplacementReponsePayload recue = DeplacementReponsePayload.STREAM_CODEC.decode(buf);
        assertEquals(0, buf.readableBytes());
        return recue;
    }

    private static RegistryFriendlyByteBuf tampon()
    {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    }
}
