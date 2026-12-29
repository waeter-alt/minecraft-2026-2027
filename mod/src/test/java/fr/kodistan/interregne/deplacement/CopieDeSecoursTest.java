package fr.kodistan.interregne.deplacement;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static fr.kodistan.interregne.deplacement.LecteurRegionTest.chunk;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Un petit monde avec chaque forme de fichier, dans son état d'avant (0) ou d'après (1) le déplacement. */
class CopieDeSecoursTest
{
    private static final int GROS = 1_500_000;
    private static final int PETIT = 6000;
    private static final Transformation DEPLACEMENT = new Transformation(new BlockPos(10, 64, 10), new BlockPos(100, 66, -40), Rotation.CLOCKWISE_90,
      new BoundingBox(5, 60, 5, 20, 75, 18));

    /** Une donnée du monde : son contenu avant et après, null pour « n'existe pas ». */
    private interface Piece
    {
        void mettre(int etat) throws IOException;

        Object lire() throws IOException;

        Object voulu(int etat);
    }

    @TempDir
    Path racine;
    Path monde;
    private final Map<String, Piece> pieces = new LinkedHashMap<>();
    private final Map<ResourceKey<Level>, List<ChunkPos>> chunks = new LinkedHashMap<>();
    private final List<String> fichiers = new ArrayList<>();

    @BeforeEach
    void monde() throws IOException
    {
        monde = Files.createDirectories(racine.resolve("monde"));
        // Une famille de fichiers par ligne : les blocs, les entités, les points d'intérêt, les données, les joueurs
        morceau("blocs", Level.OVERWORLD, CopieDeSecours.Famille.BLOCS, new ChunkPos(0, 0), chunk(1, PETIT), chunk(2, PETIT * 3));
        morceau("entités", Level.OVERWORLD, CopieDeSecours.Famille.ENTITES, new ChunkPos(0, 0), chunk(3, PETIT), null);
        morceau("points d'intérêt", Level.OVERWORLD, CopieDeSecours.Famille.INTERETS, new ChunkPos(-1, 0), null, chunk(4, PETIT));
        fichier("ville", "data/minecolonies.dat", new byte[] {1, 2, 3}, new byte[] {4, 5, 6, 7});
        fichier("joueur", "playerdata/0000.dat", null, new byte[] {9});
        morceau("mcc apparu", Level.NETHER, CopieDeSecours.Famille.BLOCS, new ChunkPos(-40, 3), chunk(5, PETIT), chunk(6, GROS));
        morceau("mcc disparu", Level.NETHER, CopieDeSecours.Famille.BLOCS, new ChunkPos(-41, 3), chunk(7, GROS), chunk(8, PETIT));
        morceau("mcc de rien", Level.NETHER, CopieDeSecours.Famille.ENTITES, new ChunkPos(-41, 3), null, chunk(9, GROS));
        mettre(0);
        // Un chunk et un fichier qui n'ont rien à voir
        LecteurRegionTest.ecrire(monde.resolve("region"), "chunk", new ChunkPos(9, 9), chunk(99, PETIT));
        Files.write(monde.resolve("data/autre.dat"), new byte[] {42});
    }

    private void morceau(final String nom, final ResourceKey<Level> dimension, final CopieDeSecours.Famille famille, final ChunkPos pos, final CompoundTag avant,
      final CompoundTag apres)
    {
        final List<ChunkPos> liste = chunks.computeIfAbsent(dimension, k -> new ArrayList<>());
        if (!liste.contains(pos))
        {
            liste.add(pos);
        }
        final Path dossier = famille.dossier(monde, dimension);
        pieces.put(nom, new Piece()
        {
            @Override
            public void mettre(final int etat) throws IOException
            {
                LecteurRegionTest.ecrire(dossier, famille.type, pos, voulu(etat));
            }

            @Override
            public Object lire() throws IOException
            {
                try (LecteurRegion lecteur = new LecteurRegion(dossier))
                {
                    return lecteur.nbt(pos);
                }
            }

            @Override
            public CompoundTag voulu(final int etat)
            {
                return etat == 0 ? avant : apres;
            }
        });
    }

    private void fichier(final String nom, final String chemin, final byte[] avant, final byte[] apres)
    {
        fichiers.add(chemin);
        pieces.put(nom, new Piece()
        {
            @Override
            public void mettre(final int etat) throws IOException
            {
                final byte[] contenu = etat == 0 ? avant : apres;
                Files.createDirectories(monde.resolve(chemin).getParent());
                if (contenu == null)
                {
                    Files.deleteIfExists(monde.resolve(chemin));
                }
                else
                {
                    Files.write(monde.resolve(chemin), contenu);
                }
            }

            @Override
            public Object lire() throws IOException
            {
                return Files.exists(monde.resolve(chemin)) ? List.of(Files.readAllBytes(monde.resolve(chemin)).length, Files.readAllBytes(monde.resolve(chemin))[0]) : null;
            }

            @Override
            public Object voulu(final int etat)
            {
                final byte[] contenu = etat == 0 ? avant : apres;
                return contenu == null ? null : List.of(contenu.length, contenu[0]);
            }
        });
    }

    private void mettre(final int etat) throws IOException
    {
        for (final Piece piece : pieces.values())
        {
            piece.mettre(etat);
        }
    }

    private void verifier(final int etat) throws IOException
    {
        for (final Map.Entry<String, Piece> piece : pieces.entrySet())
        {
            assertEquals(piece.getValue().voulu(etat), piece.getValue().lire(), piece.getKey());
        }
        try (LecteurRegion lecteur = new LecteurRegion(monde.resolve("region")))
        {
            assertEquals(chunk(99, PETIT), lecteur.nbt(new ChunkPos(9, 9)), "un chunk étranger a changé");
        }
        assertArrayEquals(new byte[] {42}, Files.readAllBytes(monde.resolve("data/autre.dat")));
    }

    private CopieDeSecours.Copie relever() throws IOException
    {
        return CopieDeSecours.relever(monde, 7, Level.NETHER, DEPLACEMENT, chunks, fichiers);
    }

    private void poser() throws IOException
    {
        CopieDeSecours.poser(monde, relever());
    }

    private Path copie()
    {
        return monde.resolve("interregne/deplacement.dat");
    }

    private List<Path> aPart() throws IOException
    {
        try (Stream<Path> tous = Files.walk(monde))
        {
            return tous.filter(p -> p.toString().endsWith(".mcc")).map(monde::relativize).sorted().toList();
        }
    }

    @Test
    void laCopieSeRelitTelleQuelle() throws IOException
    {
        final CopieDeSecours.Copie copie = relever();
        final CopieDeSecours.Copie lue = CopieDeSecours.lire(CopieDeSecours.ecrire(copie));
        assertEquals(7, lue.numero());
        assertEquals(Level.NETHER, lue.dimension());
        assertEquals(DEPLACEMENT, lue.transformation());
        assertEquals(copie.morceaux().size(), lue.morceaux().size());
        assertArrayEquals(CopieDeSecours.ecrire(copie), CopieDeSecours.ecrire(lue));
    }

    /** Coupé n'importe où pendant la barrière 2, chaque donnée est d'avant ou d'après : toutes les combinaisons. */
    @Test
    void touteCombinaisonAvantApresRevientAvant() throws IOException
    {
        poser();
        final byte[] copie = Files.readAllBytes(copie());
        final List<Path> aPartAvant = aPart();
        final List<Piece> liste = List.copyOf(pieces.values());
        for (int combinaison = 0; combinaison < 1 << liste.size(); combinaison++)
        {
            for (int i = 0; i < liste.size(); i++)
            {
                liste.get(i).mettre(combinaison >> i & 1);
            }
            Files.write(copie(), copie);
            CopieDeSecours.auDemarrage(monde);
            verifier(0);
            assertEquals(aPartAvant, aPart(), "combinaison " + combinaison);
            assertFalse(CopieDeSecours.presente(monde));
        }
    }

    @Test
    void uneRestaurationCoupeeReprend() throws IOException
    {
        poser();
        final byte[] copie = Files.readAllBytes(copie());
        final int[] etapes = {0};
        mettre(1);
        CopieDeSecours.auDemarrage(monde, quoi -> etapes[0]++);
        assertTrue(etapes[0] > pieces.size(), "trop peu d'étapes : " + etapes[0]);
        for (int coupure = 0; coupure < etapes[0]; coupure++)
        {
            Files.write(copie(), copie);
            mettre(1);
            final int[] reste = {coupure};
            final int ici = coupure;
            assertThrows(CoupureError.class, () -> CopieDeSecours.auDemarrage(monde, quoi -> {
                if (reste[0]-- == 0)
                {
                    throw new CoupureError();
                }
            }), "coupure " + ici);
            assertTrue(CopieDeSecours.presente(monde), "coupure " + ici);
            CopieDeSecours.auDemarrage(monde);
            verifier(0);
            assertFalse(CopieDeSecours.presente(monde));
        }
    }

    /** Une Error traverse tout, comme un arrêt du processus. */
    private static final class CoupureError extends Error
    {
    }

    @Test
    void laisseLaTransformationAnnulee() throws IOException
    {
        assertNull(CopieDeSecours.note(monde));
        poser();
        mettre(1);
        CopieDeSecours.auDemarrage(monde);
        assertEquals(new CopieDeSecours.Note(7, Level.NETHER, DEPLACEMENT), CopieDeSecours.note(monde));
        CopieDeSecours.auDemarrage(monde);
        assertEquals(7, CopieDeSecours.note(monde).numero(), "un second démarrage ne perd pas la note");
        CopieDeSecours.effacerNote(monde);
        assertNull(CopieDeSecours.note(monde));
    }

    @Test
    void sansCopieRienNeBouge() throws IOException
    {
        mettre(1);
        Files.createDirectories(copie().getParent());
        // Coupé pendant l'écriture de la copie : le monde n'a pas encore été touché
        Files.write(copie().resolveSibling("deplacement.dat.tmp"), new byte[] {1, 2, 3});
        CopieDeSecours.auDemarrage(monde);
        verifier(1);
        assertNull(CopieDeSecours.note(monde));
        assertFalse(Files.exists(copie().resolveSibling("deplacement.dat.tmp")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"octet", "tronquee", "vide", "allongee"})
    void uneCopieAbimeeArreteLeDemarrageSansRienToucher(final String degat) throws IOException
    {
        poser();
        mettre(1);
        final byte[] bonne = Files.readAllBytes(copie());
        final byte[] abimee = switch (degat)
        {
            case "octet" -> bonne.clone();
            case "tronquee" -> java.util.Arrays.copyOf(bonne, bonne.length / 2);
            case "vide" -> new byte[0];
            default -> java.util.Arrays.copyOf(bonne, bonne.length + 1);
        };
        if (degat.equals("octet"))
        {
            abimee[bonne.length / 3] ^= 1;
        }
        Files.write(copie(), abimee);
        final String message = assertThrows(CopieDeSecours.DemarrageRefuse.class, () -> CopieDeSecours.auDemarrage(monde)).getMessage();
        assertTrue(message.contains("Remets la dernière sauvegarde du monde") && message.contains("deplacement-ignorer") && message.contains(copie().toString()), message);
        verifier(1);
        assertTrue(CopieDeSecours.presente(monde), "elle doit arrêter aussi le démarrage suivant");

        final Path ignorer = Files.createFile(copie().resolveSibling("deplacement-ignorer"));
        CopieDeSecours.auDemarrage(monde);
        verifier(1);
        assertFalse(Files.exists(ignorer), "l'autorisation ne sert qu'une fois");
        assertFalse(CopieDeSecours.presente(monde));
        assertArrayEquals(abimee, Files.readAllBytes(copie().resolveSibling("deplacement.dat.abime")));
    }

    @Test
    void uneAutorisationOublieeNeFaitPasIgnorerUneBonneCopie() throws IOException
    {
        poser();
        mettre(1);
        final Path ignorer = Files.createFile(copie().resolveSibling("deplacement-ignorer"));
        CopieDeSecours.auDemarrage(monde);
        verifier(0);
        assertFalse(Files.exists(ignorer));
    }

    @Test
    void unCheminHorsDuMondeEstRefuse()
    {
        assertThrows(IOException.class, () -> CopieDeSecours.relever(monde, 1, Level.OVERWORLD, DEPLACEMENT, Map.of(), List.of("../ailleurs.dat")));
    }

    @Test
    void conclureRetireLaCopieAuPremierOuAuSecondEssai() throws IOException
    {
        poser();
        assertEquals(List.of(), CopieDeSecours.conclure(monde, List::of));
        assertFalse(CopieDeSecours.presente(monde));

        poser();
        final int[] essais = {0};
        assertEquals(List.of(), CopieDeSecours.conclure(monde, () -> essais[0]++ == 0 ? List.of("raté") : List.of()));
        assertEquals(2, essais[0]);
        assertFalse(CopieDeSecours.presente(monde));

        poser();
        assertEquals(List.of("raté"), CopieDeSecours.conclure(monde, () -> List.of("raté")));
        assertTrue(CopieDeSecours.presente(monde), "deux échecs : le prochain démarrage doit restaurer");
    }

    // --- Un autre programme tient un fichier. Sous Linux un verrou n'empêche pas d'écrire ---

    /** Barrière 1 : le chunk n'a pas été écrit, la relecture le voit. */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void uneRegionVerrouilleeSeVoitALaRelecture() throws IOException
    {
        final ChunkPos pos = new ChunkPos(0, 0);
        final Path region = monde.resolve("region").resolve(LecteurRegion.fichier(pos));
        try (FileChannel autre = FileChannel.open(region, StandardOpenOption.WRITE); FileLock verrou = autre.lock())
        {
            assertTrue(verrou.isValid());
            assertThrows(IOException.class, () -> pieces.get("blocs").mettre(1));
        }
        try (LecteurRegion lecteur = new LecteurRegion(monde.resolve("region")))
        {
            assertTrue(Barriere.ecart(lecteur, pos, chunk(2, PETIT * 3)).contains("pas à jour"));
            assertNull(Barriere.ecart(lecteur, pos, chunk(1, PETIT)));
            assertTrue(Barriere.ecart(lecteur, new ChunkPos(1, 0), chunk(1, PETIT)).contains("absent"));
        }
    }

    /** Écriture de la copie : rien n'est posé, le déplacement s'arrête avant d'avoir commencé. */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void unFichierVerrouilleEmpecheDePoserLaCopie() throws IOException
    {
        try (FileChannel autre = FileChannel.open(monde.resolve("data/minecolonies.dat"), StandardOpenOption.WRITE); FileLock verrou = autre.lock())
        {
            assertTrue(verrou.isValid());
            assertThrows(IOException.class, this::poser);
        }
        assertFalse(CopieDeSecours.presente(monde));
    }

    /** Restauration : le serveur ne démarre pas, et le démarrage suivant finit le travail. */
    @ParameterizedTest
    @ValueSource(strings = {"region/r.0.0.mca", "entities/r.0.0.mca", "data/minecolonies.dat"})
    @EnabledOnOs(OS.WINDOWS)
    void unFichierVerrouilleAuDemarrageArretePuisReprend(final String fichier) throws IOException
    {
        poser();
        mettre(1);
        try (FileChannel autre = FileChannel.open(monde.resolve(fichier), StandardOpenOption.WRITE); FileLock verrou = autre.lock())
        {
            assertTrue(verrou.isValid());
            final String message = assertThrows(CopieDeSecours.DemarrageRefuse.class, () -> CopieDeSecours.auDemarrage(monde)).getMessage();
            assertTrue(message.contains("puis relance"), message);
        }
        assertTrue(CopieDeSecours.presente(monde));
        CopieDeSecours.auDemarrage(monde);
        verifier(0);
    }
}
