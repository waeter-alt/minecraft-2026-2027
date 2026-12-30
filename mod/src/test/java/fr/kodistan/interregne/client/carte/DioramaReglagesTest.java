package fr.kodistan.interregne.client.carte;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DioramaReglagesTest
{
    private static JsonObject lire(final Path jeu) throws IOException
    {
        return JsonParser.parseString(Files.readString(jeu.resolve("diorama/config.json"))).getAsJsonObject();
    }

    @Test
    void uneInstallationNeuveNaNiMiniCarteNiRadar(@TempDir final Path jeu) throws IOException
    {
        DioramaReglages.imposer(jeu);
        for (final String nom : DioramaReglages.NON)
        {
            assertFalse(lire(jeu).get(nom).getAsBoolean(), nom);
        }
    }

    @Test
    void desOptionsDejaLaSontRemisesEtLeResteGarde(@TempDir final Path jeu) throws IOException
    {
        Files.createDirectories(jeu.resolve("diorama"));
        Files.writeString(jeu.resolve("diorama/config.json"), "{\"minimap\": true, \"radarOnMap\": true, \"defaultsMoved\": 0, \"cameraPitch\": 42}");
        DioramaReglages.imposer(jeu);
        assertFalse(lire(jeu).get("minimap").getAsBoolean());
        assertFalse(lire(jeu).get("radarOnMap").getAsBoolean());
        assertEquals(42, lire(jeu).get("cameraPitch").getAsInt());
    }

    @Test
    void unFichierAbimeEstRefait(@TempDir final Path jeu) throws IOException
    {
        Files.createDirectories(jeu.resolve("diorama"));
        Files.writeString(jeu.resolve("diorama/config.json"), "{\"minimap\": tr");
        DioramaReglages.imposer(jeu);
        assertFalse(lire(jeu).get("minimap").getAsBoolean());
    }

    /** A setting renamed by a new version of Diorama would silently come back to its default. */
    @Test
    void chaqueReglageExisteDansDiorama() throws ClassNotFoundException
    {
        final Class<?> config = Class.forName("dev.diorama.Settings", false, getClass().getClassLoader());
        for (final String nom : DioramaReglages.imposer(new JsonObject()).keySet())
        {
            boolean trouve = false;
            for (final Field field : config.getDeclaredFields())
            {
                trouve |= field.getName().equals(nom);
            }
            assertTrue(trouve, nom);
        }
    }

    /** The server's « no radar » is only worth what Diorama reads. */
    @Test
    void lOrdreSansRadarEstCeluiQueDioramaLit() throws ReflectiveOperationException
    {
        final Field ordre = Class.forName("dev.diorama.ServerRules", false, getClass().getClassLoader()).getDeclaredField("FAIR_PLAY");
        ordre.setAccessible(true);
        assertEquals(ordre.get(null), fr.kodistan.interregne.commerce.SansRadar.FAIR_PLAY);
    }
}
