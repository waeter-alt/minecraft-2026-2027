package fr.kodistan.interregne.client.dev.arena;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.UiScenarios;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** UiShot captures of the arena sounds: the list of the ones the client cannot find (retours 3, critère 4): target {@code arene-sons}. */
public final class SoundShots
{
    private SoundShots()
    {
    }

    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (!"arene-sons".equals(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-sons", 5, () -> Minecraft.getInstance().setScreen(new Report())));
        return true;
    }

    /**
     * Asks the client's sound manager, as a game would, for every {@code arene.*} event of the mod's own
     * {@code sounds.json}: a file that is missing or a referenced event that does not exist leaves its weight at zero.
     */
    private static final class Report extends Screen
    {
        private int total;
        private int vanilla;
        private final List<String> missing = new ArrayList<>();

        Report()
        {
            super(Component.literal("arene-sons"));
            try (InputStream in = SoundShots.class.getResourceAsStream("/assets/interregne/sounds.json");
                 Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
            {
                read(JsonParser.parseReader(reader).getAsJsonObject());
            }
            catch (final IOException e)
            {
                throw new IllegalStateException("sounds.json illisible", e);
            }
            missing.forEach(key -> InterregneMod.LOGGER.warn("arene-sons : introuvable {}", key));
            InterregneMod.LOGGER.info("arene-sons : {} clés, {} introuvables, {} encore sur un son du jeu", total, missing.size(), vanilla);
        }

        private void read(final JsonObject sounds)
        {
            for (final Map.Entry<String, JsonElement> entry : sounds.entrySet())
            {
                if (!entry.getKey().startsWith("arene."))
                {
                    continue;
                }
                total++;
                final WeighedSoundEvents found = Minecraft.getInstance().getSoundManager()
                  .getSoundEvent(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, entry.getKey()));
                if (found == null || found.getWeight() == 0)
                {
                    missing.add(entry.getKey());
                }
                final JsonArray played = entry.getValue().getAsJsonObject().getAsJsonArray("sounds");
                for (final JsonElement sound : played)
                {
                    if (sound.isJsonObject() && sound.getAsJsonObject().has("type"))
                    {
                        vanilla++;
                        break;
                    }
                }
            }
        }

        @Override
        public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
        {
            super.render(graphics, mouseX, mouseY, partialTick);
            line(graphics, "Bruitages de l'arène : " + total + " clés", 8, 0xFFFFFFFF);
            line(graphics, "Introuvables : " + missing.size(), 22, missing.isEmpty() ? 0xFF55FF55 : 0xFFFF5555);
            line(graphics, "Encore sur un son du jeu (matière comprise) : " + vanilla, 34, 0xFFFFD166);
            final int rows = Math.max(1, (height - 62) / 10);
            final int shown = Math.min(missing.size(), rows);
            for (int i = 0; i < shown; i++)
            {
                line(graphics, missing.get(i), 50 + i * 10, 0xFFFF5555);
            }
            if (shown < missing.size())
            {
                line(graphics, "+ " + (missing.size() - shown) + " autres (voir le journal)", 50 + shown * 10, 0xFFFF5555);
            }
        }

        private void line(final GuiGraphics graphics, final String text, final int y, final int color)
        {
            graphics.drawString(font, text, 8, y, color, true);
        }

        @Override
        public boolean isPauseScreen()
        {
            return false;
        }
    }
}
