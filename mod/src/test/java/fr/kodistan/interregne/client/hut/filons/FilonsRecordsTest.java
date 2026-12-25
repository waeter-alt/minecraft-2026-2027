package fr.kodistan.interregne.client.hut.filons;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The mine's record belongs to one game: verif2 showed « Record : 6 » in a brand new one.
 */
class FilonsRecordsTest
{
    @Test
    void aNewWorldStartsWithoutARecord(@TempDir final Path saves) throws Exception
    {
        final Path first = saves.resolve("Partie").resolve("interregne-filons.json");
        FilonsRecords.set(first, "joueur", 6);
        assertEquals(6, FilonsRecords.of(first, "joueur"));
        assertEquals(0, FilonsRecords.of(first, "autre"), "each player has their own");
        assertEquals(0, FilonsRecords.of(saves.resolve("Autre").resolve("interregne-filons.json"), "joueur"), "another world, no record");
        assertEquals(6, FilonsRecords.of(first, "joueur"), "read back from the file");

        // The world deleted, then made anew under the same name
        Files.delete(first);
        FilonsRecords.forget();
        assertEquals(0, FilonsRecords.of(first, "joueur"));
    }

    @Test
    void onServersTheRecordIsKeptByAddress()
    {
        assertEquals("joueur@play.exemple.fr", FilonsRecords.key("joueur", " Play.Exemple.fr "));
        assertEquals("joueur", FilonsRecords.key("joueur", null));
    }
}
