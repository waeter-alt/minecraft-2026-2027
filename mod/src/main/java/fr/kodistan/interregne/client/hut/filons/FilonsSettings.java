package fr.kodistan.interregne.client.hut.filons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A player's own settings for Les filons, kept on their computer whatever mine they are edited from: Valorant sensitivity
 * and DPI (none set = aim with the normal cursor). One entry per Minecraft account, in
 * {@code <game dir>/interregne/filons.json}: outside {@code config/}, so the shared test environment never copies it.
 * The record belongs to the game being played ({@link FilonsRecords}).
 */
public final class FilonsSettings
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final double MIN_SENS = 0.01;
    public static final double MAX_SENS = 10;
    public static final int MIN_DPI = 100;
    public static final int MAX_DPI = 32_000;

    private static JsonObject all;
    /** The single-player game the record in memory was read for. */
    private static java.lang.ref.WeakReference<net.minecraft.client.server.IntegratedServer> played = new java.lang.ref.WeakReference<>(null);

    private FilonsSettings()
    {
    }

    private static Path file()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("interregne").resolve("filons.json");
    }

    private static String player()
    {
        return Minecraft.getInstance().getUser().getProfileId().toString();
    }

    private static JsonObject mine()
    {
        if (all == null)
        {
            all = new JsonObject();
            try
            {
                final Path file = file();
                if (Files.exists(file))
                {
                    all = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
                }
            }
            catch (final Exception e)
            {
                LOGGER.warn("Les filons: could not read {}, starting afresh", file(), e);
                all = new JsonObject();
            }
        }
        if (!all.has(player()) || !all.get(player()).isJsonObject())
        {
            all.add(player(), new JsonObject());
        }
        return all.getAsJsonObject(player());
    }

    private static void save()
    {
        try
        {
            final Path file = file();
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(all), StandardCharsets.UTF_8);
        }
        catch (final Exception e)
        {
            LOGGER.warn("Les filons: could not write {}", file(), e);
        }
    }

    private static double number(final String key)
    {
        try
        {
            final JsonObject own = mine();
            return own.has(key) ? own.get(key).getAsDouble() : 0;
        }
        catch (final Exception e)
        {
            return 0;
        }
    }

    /**
     * The Valorant sensitivity, 0 when not set.
     */
    public static double sensitivity()
    {
        final double sens = number("sensitivity");
        return sens >= MIN_SENS && sens <= MAX_SENS ? sens : 0;
    }

    /**
     * The mouse's DPI, 0 when not set.
     */
    public static int dpi()
    {
        final int dpi = (int) number("dpi");
        return dpi >= MIN_DPI && dpi <= MAX_DPI ? dpi : 0;
    }

    /**
     * Whether games aim like Valorant (mouse captured) rather than with the cursor.
     */
    public static boolean aims()
    {
        return sensitivity() > 0;
    }

    public static int record()
    {
        return FilonsRecords.of(recordsFile(), recordKey());
    }

    public static void setSensitivity(final double sensitivity)
    {
        mine().addProperty("sensitivity", sensitivity);
        save();
    }

    public static void setDpi(final int dpi)
    {
        mine().addProperty("dpi", dpi);
        save();
    }

    /**
     * Back to aiming with the cursor.
     */
    public static void clearAim()
    {
        mine().remove("sensitivity");
        mine().remove("dpi");
        save();
    }

    public static void setRecord(final int record)
    {
        FilonsRecords.set(recordsFile(), recordKey(), record);
    }

    /**
     * Alone, the record lives in the world's own folder: a new world starts without one, whatever its name. On a server, on
     * the player's computer.
     */
    private static Path recordsFile()
    {
        final net.minecraft.client.server.IntegratedServer solo = Minecraft.getInstance().getSingleplayerServer();
        if (solo != played.get())
        {
            played = new java.lang.ref.WeakReference<>(solo);
            FilonsRecords.forget();
        }
        return solo != null ? solo.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("interregne-filons.json")
                 : file().resolveSibling("filons-records.json");
    }

    private static String recordKey()
    {
        final net.minecraft.client.multiplayer.ServerData server = Minecraft.getInstance().getCurrentServer();
        return FilonsRecords.key(player(), Minecraft.getInstance().getSingleplayerServer() != null || server == null ? null : server.ip);
    }

    /**
     * A typed sensitivity (comma or dot), or 0 when it is not one.
     */
    public static double parseSensitivity(final String typed)
    {
        try
        {
            final double sens = Double.parseDouble(typed.trim().replace(',', '.'));
            return sens >= MIN_SENS && sens <= MAX_SENS ? sens : 0;
        }
        catch (final NumberFormatException e)
        {
            return 0;
        }
    }

    /**
     * A typed DPI, or 0 when it is not one.
     */
    public static int parseDpi(final String typed)
    {
        try
        {
            final int dpi = Integer.parseInt(typed.trim());
            return dpi >= MIN_DPI && dpi <= MAX_DPI ? dpi : 0;
        }
        catch (final NumberFormatException e)
        {
            return 0;
        }
    }
}
