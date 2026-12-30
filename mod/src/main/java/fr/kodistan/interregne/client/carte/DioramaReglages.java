package fr.kodistan.interregne.client.carte;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Diorama's settings, written before it reads them and at every start: no mini-map, no radar, no waypoints, whatever the
 * player's file held. Its own screens being closed ({@link DioramaFerme}), nothing changes them while the game runs.
 */
public final class DioramaReglages
{
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static final List<String> NON = List.of("minimap", "radarOnMinimap", "radarOnMap", "radarPlayers", "radarHostile", "radarNeutral", "radarPassive", "radarItems",
      "waypointsOnMap", "waypointsInWorld", "deathMarkers", "bedMarkers", "portalMarkers", "portalMarkersInWorld", "mapWaypointsButton", "mapSettingsButton", "mapMapsButton",
      "mapDimensionButton", "mapAddWaypoints", "allowTeleport", "chunkGrid", "slimeChunks",
      // Draws a single player's whole save in the background: a third of the FPS while it lasts, and land nobody has seen
      "mapSavedChunks");

    private DioramaReglages()
    {
    }

    public static void imposer(final Path jeu)
    {
        final Path fichier = jeu.resolve("diorama").resolve("config.json");
        try
        {
            final JsonObject avant = lire(fichier);
            final JsonObject apres = imposer(avant.deepCopy());
            if (!apres.equals(avant))
            {
                Files.createDirectories(fichier.getParent());
                Files.writeString(fichier, GSON.toJson(apres), StandardCharsets.UTF_8);
            }
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("[Carte] réglages de Diorama non écrits dans {}", fichier, e);
        }
    }

    private static JsonObject lire(final Path fichier) throws IOException
    {
        if (Files.exists(fichier))
        {
            try
            {
                return JsonParser.parseString(Files.readString(fichier, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            catch (final JsonParseException | IllegalStateException e)
            {
                InterregneMod.LOGGER.warn("[Carte] {} illisible, refait", fichier);
            }
        }
        return new JsonObject();
    }

    static JsonObject imposer(final JsonObject reglages)
    {
        NON.forEach(nom -> reglages.addProperty(nom, false));
        reglages.addProperty("webMap", "OFF");
        reglages.addProperty("claims", "OFF");
        reglages.addProperty("drawings", "OFF");
        reglages.addProperty("worldBorder", "OFF");
        reglages.addProperty("spawnSpots", "OFF");
        // A map is read at night as well
        reglages.addProperty("dayNight", "DAY");
        // Measured: the tiles made by the graphics card, without the fine shading
        reglages.addProperty("quality", "FAST");
        reglages.addProperty("gpuBaking", true);
        // Below 2, Diorama takes the file for an older version's and changes some of these again
        reglages.addProperty("defaultsMoved", 2);
        // Where a player would have left our module, or a dimension, out
        reglages.add("addonHidesOff", new JsonArray());
        reglages.add("mapOffDimensions", new JsonArray());
        return reglages;
    }
}
