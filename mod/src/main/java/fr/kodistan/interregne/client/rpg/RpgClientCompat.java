package fr.kodistan.interregne.client.rpg;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.rpg.classes.ArbreGuide;
import fr.kodistan.interregne.client.rpg.classes.ClassesTouche;
import fr.kodistan.interregne.client.rpg.liaison.TableLiaisonClient;
import fr.kodistan.interregne.client.rpg.niveau.MonteeNiveauClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;

/**
 * Client half of RpgCompat: only called on a client, with what RpgCompat found loaded.
 */
public final class RpgClientCompat
{
    private static final String TOUCHE_ARBRE = "key.puffish_skills.open";
    private static final String TOUCHE_SHADERS = "iris.keybind.toggleShaders";

    private RpgClientCompat()
    {
    }

    public static void register(final IEventBus modBus, final boolean spellEngine, final boolean puffishSkills)
    {
        if (spellEngine)
        {
            TableLiaisonClient.register(modBus);
        }
        if (puffishSkills)
        {
            MonteeNiveauClient.register(modBus);
            // Class gallery at the first K, and the guide drawn over Puffish's tree
            ClassesTouche.register();
            ArbreGuide.register(modBus);
        }
    }

    /**
     * Unbinds Iris's shader toggle when it sits on the skill tree's key (K for both by default). The badge and the chat
     * line send the player to K, which would also switch Solas off. mod/env/options.txt only reaches new installs (it is
     * copied when absent), so existing ones are fixed here, once, and saved. A player who moved either key elsewhere is
     * left alone.
     */
    public static void delierBasculeShaders(final Minecraft minecraft)
    {
        KeyMapping arbre = null;
        KeyMapping shaders = null;
        for (final KeyMapping mapping : minecraft.options.keyMappings)
        {
            if (TOUCHE_ARBRE.equals(mapping.getName()))
            {
                arbre = mapping;
            }
            else if (TOUCHE_SHADERS.equals(mapping.getName()))
            {
                shaders = mapping;
            }
        }
        if (arbre == null || shaders == null || shaders.isUnbound() || arbre.isUnbound()
          || !shaders.getKey().equals(arbre.getKey()) || shaders.getKeyModifier() != arbre.getKeyModifier())
        {
            return;
        }
        final String touche = shaders.getTranslatedKeyMessage().getString();
        shaders.setKey(InputConstants.UNKNOWN);
        KeyMapping.resetMapping();
        minecraft.options.save();
        InterregneMod.LOGGER.info("[Touches] {} déliée : elle partageait {} avec {}", TOUCHE_SHADERS, touche, TOUCHE_ARBRE);
    }
}
