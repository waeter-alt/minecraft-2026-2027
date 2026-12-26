package fr.kodistan.interregne.client.hut.filons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * The records of Les filons in one file, by player (and by server for the file kept on the player's computer).
 */
final class FilonsRecords
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** The file last read and what it holds: the mine's window asks for the record at every frame. */
    @Nullable
    private static Path loaded;
    private static JsonObject records = new JsonObject();

    private FilonsRecords()
    {
    }

    static String key(final String player, @Nullable final String server)
    {
        return server == null || server.isBlank() ? player : player + "@" + server.strip().toLowerCase(Locale.ROOT);
    }

    static int of(final Path file, final String key)
    {
        load(file);
        try
        {
            return records.has(key) ? Math.max(0, records.get(key).getAsInt()) : 0;
        }
        catch (final RuntimeException e)
        {
            return 0;
        }
    }

    static void set(final Path file, final String key, final int record)
    {
        load(file);
        records.addProperty(key, record);
        try
        {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(records), StandardCharsets.UTF_8);
        }
        catch (final Exception e)
        {
            LOGGER.warn("Les filons: could not write {}", file, e);
        }
    }

    private static void load(final Path file)
    {
        if (file.equals(loaded))
        {
            return;
        }
        loaded = file;
        records = new JsonObject();
        try
        {
            if (Files.exists(file))
            {
                records = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            }
        }
        catch (final Exception e)
        {
            LOGGER.warn("Les filons: could not read {}, starting afresh", file, e);
        }
    }

    /** Another game begins, perhaps in a world made anew under the same name: the next reading goes to the file. */
    static void forget()
    {
        loaded = null;
    }
}
