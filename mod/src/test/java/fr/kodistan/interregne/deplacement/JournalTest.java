package fr.kodistan.interregne.deplacement;

import com.minecolonies.api.colony.savedata.ServerColonySaveData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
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
import java.util.Arrays;
import java.util.List;

import static fr.kodistan.interregne.deplacement.LecteurRegionTest.chunk;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Un petit monde avec chaque forme de chunk, dans son état d'avant (0) ou d'après (1) le déplacement 7. */
class JournalTest
{
    private static final int NUMERO = 7;
    private static final int VILLE = 3;
    private static final int GROS = 1_500_000;
    private static final int PETIT = 6000;
    private static final Transformation DEPLACEMENT = new Transformation(new BlockPos(10, 64, 10), new BlockPos(100, 66, -40), Rotation.CLOCKWISE_90,
      new BoundingBox(5, 60, 5, 20, 75, 18));

    /** Un chunk sur le disque : avant et après, null pour « rien ». */
    private record Piece(Journal.Famille famille, ChunkPos pos, CompoundTag avant, CompoundTag apres)
    {
    }

    private static final List<Piece> PIECES = List.of(
      new Piece(Journal.Famille.BLOCS, new ChunkPos(0, 0), chunk(1, PETIT), marque(chunk(2, PETIT * 3), NUMERO)),
      new Piece(Journal.Famille.ENTITES, new ChunkPos(0, 0), chunk(3, PETIT), null),
      new Piece(Journal.Famille.INTERETS, new ChunkPos(0, 0), chunk(4, PETIT), null),
      new Piece(Journal.Famille.BLOCS, new ChunkPos(-40, 3), chunk(5, PETIT), marque(chunk(6, GROS), NUMERO)),
      new Piece(Journal.Famille.BLOCS, new ChunkPos(-41, 3), chunk(7, GROS), marque(chunk(8, PETIT), NUMERO)),
      new Piece(Journal.Famille.ENTITES, new ChunkPos(-41, 3), null, marque(chunk(9, GROS), NUMERO)));

    @TempDir
    Path racine;
    Path monde;

    private static CompoundTag marque(final CompoundTag tag, final int numero)
    {
        tag.putInt(Retenue.MARQUE, numero);
        return tag;
    }

    @BeforeEach
    void monde() throws IOException
    {
        monde = Files.createDirectories(racine.resolve("monde"));
        for (final Piece p : PIECES)
        {
            mettre(p, 0);
        }
        // Un chunk qui n'a rien à voir
        LecteurRegionTest.ecrire(monde.resolve("region"), "chunk", new ChunkPos(9, 9), chunk(99, PETIT));
    }

    private void mettre(final Piece p, final int etat) throws IOException
    {
        LecteurRegionTest.ecrire(p.famille().dossier(monde, Level.OVERWORLD), p.famille().type, p.pos(), etat == 0 ? p.avant() : p.apres());
    }

    private void verifier(final int etat) throws IOException
    {
        for (final Piece p : PIECES)
        {
            assertEquals(etat == 0 ? p.avant() : p.apres(), lire(p.famille(), p.pos()), p.famille() + " " + p.pos());
        }
        assertEquals(chunk(99, PETIT), lire(Journal.Famille.BLOCS, new ChunkPos(9, 9)), "un chunk étranger a changé");
    }

    private CompoundTag lire(final Journal.Famille famille, final ChunkPos pos) throws IOException
    {
        try (LecteurRegion lecteur = new LecteurRegion(famille.dossier(monde, Level.OVERWORLD)))
        {
            return lecteur.nbt(pos);
        }
    }

    private static Journal.Contenu contenu(final int numero, final Journal.Etat etat)
    {
        return new Journal.Contenu(numero, etat, Level.OVERWORLD, VILLE, DEPLACEMENT, List.of(new BlockPos(10, 64, 10), new BlockPos(12, 70, 9)),
          List.of(new BoundingBox(1, 2, 3, 4, 5, 6)),
          etat == Journal.Etat.COMPLET ? PIECES.stream().map(p -> new Journal.Image(p.famille(), p.pos(), p.apres())).toList() : List.of());
    }

    private Journal.Etat etat() throws IOException
    {
        return Journal.lire(Files.readAllBytes(journal())).etat();
    }

    private Path journal()
    {
        return Journal.fichier(monde, NUMERO);
    }

    @Test
    void leJournalSeRelitTelQuel() throws IOException
    {
        for (final Journal.Etat etat : Journal.Etat.values())
        {
            assertEquals(contenu(NUMERO, etat), Journal.lire(Journal.ecrire(contenu(NUMERO, etat))));
        }
    }

    /** Coupé pendant que les images vont à leur place, chacune est d'avant ou d'après : toutes les combinaisons. */
    @Test
    void touteCombinaisonAvantApresFinitApres() throws IOException
    {
        for (int combinaison = 0; combinaison < 1 << PIECES.size(); combinaison++)
        {
            for (int i = 0; i < PIECES.size(); i++)
            {
                mettre(PIECES.get(i), combinaison >> i & 1);
            }
            Journal.poser(monde, contenu(NUMERO, Journal.Etat.COMPLET));
            final Journal.Reprise r = Journal.auDemarrage(monde);
            verifier(1);
            assertEquals(List.of(contenu(NUMERO, Journal.Etat.COURT)), r.courts(), "combinaison " + combinaison);
            assertEquals(Journal.Etat.COURT, etat());
        }
    }

    @Test
    void uneRepriseCoupeeReprend() throws IOException
    {
        final int[] etapes = {0};
        Journal.poser(monde, contenu(NUMERO, Journal.Etat.COMPLET));
        Journal.auDemarrage(monde, quoi -> etapes[0]++);
        assertEquals(PIECES.size() + 1, etapes[0]);
        for (int coupure = 0; coupure < etapes[0]; coupure++)
        {
            for (final Piece p : PIECES)
            {
                mettre(p, 0);
            }
            Journal.poser(monde, contenu(NUMERO, Journal.Etat.COMPLET));
            final int[] reste = {coupure};
            assertThrows(CoupureError.class, () -> Journal.auDemarrage(monde, quoi -> {
                if (reste[0]-- == 0)
                {
                    throw new CoupureError();
                }
            }), "coupure " + coupure);
            assertEquals(Journal.Etat.COMPLET, etat(), "coupure " + coupure);
            Journal.auDemarrage(monde);
            verifier(1);
        }
    }

    /** Une Error traverse tout, comme un arrêt du processus. */
    private static final class CoupureError extends Error
    {
    }

    /** Le jeu a pu réenregistrer un chunk après y avoir mis l'image : ce qu'un joueur y a fait depuis reste. */
    @Test
    void unChunkPlusRecentReste() throws IOException
    {
        final CompoundTag recent = marque(chunk(50, PETIT), NUMERO + 1);
        LecteurRegionTest.ecrire(monde.resolve("region"), "chunk", new ChunkPos(0, 0), recent);
        Journal.poser(monde, contenu(NUMERO, Journal.Etat.COMPLET));
        Journal.auDemarrage(monde);
        assertEquals(recent, lire(Journal.Famille.BLOCS, new ChunkPos(0, 0)));
    }

    @Test
    void sansImagesRienNeBougeEtLeNumeroResteBrule() throws IOException
    {
        Journal.poser(monde, contenu(NUMERO, Journal.Etat.INTENTION));
        // Coupé pendant l'écriture des images
        Files.write(journal().resolveSibling("7.dat.tmp"), new byte[] {1, 2, 3});
        for (int demarrage = 0; demarrage < 2; demarrage++)
        {
            final Journal.Reprise r = Journal.auDemarrage(monde);
            verifier(0);
            assertEquals(List.of(contenu(NUMERO, Journal.Etat.ANNULE)), r.annules());
            assertTrue(r.courts().isEmpty());
            assertEquals(NUMERO, r.plusHaut());
        }
        assertFalse(Files.exists(journal().resolveSibling("7.dat.tmp")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"octet", "tronque", "vide", "allonge"})
    void unJournalAbimeArreteLeDemarrageSansRienToucher(final String degat) throws IOException
    {
        Journal.poser(monde, contenu(NUMERO, Journal.Etat.COMPLET));
        final byte[] bon = Files.readAllBytes(journal());
        final byte[] abime = switch (degat)
        {
            case "octet" -> bon.clone();
            case "tronque" -> Arrays.copyOf(bon, bon.length / 2);
            case "vide" -> new byte[0];
            default -> Arrays.copyOf(bon, bon.length + 1);
        };
        if (degat.equals("octet"))
        {
            abime[bon.length / 3] ^= 1;
        }
        Files.write(journal(), abime);
        final Path ignorer = journal().resolveSibling(Journal.IGNORER);
        final String message = assertThrows(Journal.DemarrageRefuse.class, () -> Journal.auDemarrage(monde)).getMessage();
        assertTrue(message.contains("Remets la dernière sauvegarde du monde") && message.contains(ignorer.toString()) && message.contains(journal().toString()), message);
        verifier(0);
        assertTrue(Files.exists(journal()), "il doit arrêter aussi le démarrage suivant");

        Files.createFile(ignorer);
        assertEquals(NUMERO, Journal.auDemarrage(monde).plusHaut());
        verifier(0);
        assertFalse(Files.exists(ignorer), "l'autorisation ne sert qu'une fois");
        assertArrayEquals(abime, Files.readAllBytes(journal().resolveSibling("7.dat" + Journal.ABIME)));
        assertEquals(NUMERO, Journal.auDemarrage(monde).plusHaut(), "un numéro mis de côté ne resservira pas");
    }

    // --- Attendre la ville et les données

    private void donnees(final int marqueDesFichiers, final int marqueDeLaVille) throws IOException
    {
        for (final Path f : Journal.attendus(monde, Level.OVERWORLD))
        {
            final CompoundTag tag = marque(new CompoundTag(), marqueDesFichiers);
            if (f.getFileName().toString().equals(ServerColonySaveData.NAME + ".dat"))
            {
                final CompoundTag ville = marque(new CompoundTag(), marqueDeLaVille);
                ville.putInt("id", VILLE);
                final ListTag villes = new ListTag();
                villes.add(ville);
                final CompoundTag dedans = new CompoundTag();
                dedans.put("colonies", villes);
                final CompoundTag data = new CompoundTag();
                data.put("minecolonies", dedans);
                tag.put("data", data);
            }
            Files.createDirectories(f.getParent());
            NbtIo.writeCompressed(tag, f);
        }
    }

    @Test
    void leJournalAttendLaVilleEtChaqueFichier() throws IOException
    {
        final Journal.Contenu court = contenu(NUMERO, Journal.Etat.COURT);
        Journal.poser(monde, court);
        donnees(NUMERO, NUMERO - 1);
        assertFalse(Journal.conclure(monde, court), "la ville est encore d'avant");
        for (final Path f : Journal.attendus(monde, Level.OVERWORLD))
        {
            donnees(NUMERO, NUMERO);
            final CompoundTag vieux = NbtIo.readCompressed(f, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            NbtIo.writeCompressed(marque(vieux, NUMERO - 1), f);
            assertFalse(Journal.conclure(monde, court), f + " est encore d'avant");
        }
        donnees(NUMERO, NUMERO);
        assertTrue(Journal.conclure(monde, court));
        assertFalse(Files.exists(journal()));
    }

    @Test
    void deuxDeplacementsReprennentDansLOrdre() throws IOException
    {
        donnees(NUMERO, NUMERO);
        Journal.poser(monde, contenu(NUMERO + 4, Journal.Etat.COURT));
        Journal.poser(monde, contenu(NUMERO, Journal.Etat.COURT));
        final Journal.Reprise r = Journal.auDemarrage(monde);
        assertEquals(List.of(NUMERO, NUMERO + 4), r.courts().stream().map(Journal.Contenu::numero).toList());
        assertEquals(NUMERO, r.villes().get(NUMERO + 4));
        assertEquals(NUMERO + 4, r.plusHaut());
    }

    // --- Un autre programme tient un fichier. Sous Linux un verrou n'empêche pas d'écrire ---

    @ParameterizedTest
    @ValueSource(strings = {"region/r.0.0.mca", "entities/r.0.0.mca"})
    @EnabledOnOs(OS.WINDOWS)
    void unFichierVerrouilleAuDemarrageArretePuisReprend(final String fichier) throws IOException
    {
        Journal.poser(monde, contenu(NUMERO, Journal.Etat.COMPLET));
        try (FileChannel autre = FileChannel.open(monde.resolve(fichier), StandardOpenOption.WRITE); FileLock verrou = autre.lock())
        {
            assertTrue(verrou.isValid());
            final String message = assertThrows(Journal.DemarrageRefuse.class, () -> Journal.auDemarrage(monde)).getMessage();
            assertTrue(message.contains("puis relance"), message);
        }
        assertEquals(Journal.Etat.COMPLET, etat());
        Journal.auDemarrage(monde);
        verifier(1);
    }
}
