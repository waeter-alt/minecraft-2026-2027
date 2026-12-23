package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyView;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * Our plain-French reading of MineColonies' happiness factors: what raises or lowers this citizen's happiness, and
 * what to do about it. Every sentence follows the factor's code (CitizenHappinessHandler,
 * ModHappinessFactorTypeInitializer); factors we do not know fall back to MineColonies' own text.
 */
public final class HappinessFactors
{
    /**
     * A factor for this citizen: its name, why it is up or down (null when the name says it), and what to do (null when nothing is to be done).
     */
    public record Reading(String name, @Nullable String why, @Nullable String fix)
    {
    }

    private static final String NAME_KEY = "com.minecolonies.coremod.gui.townhall.happiness.";
    private static final String DESC_KEY = "com.minecolonies.coremod.gui.townhall.happiness.desc.";

    private HappinessFactors()
    {
    }

    public static Reading read(final String id, final boolean good, final ICitizenDataView citizen, final IColonyView colony)
    {
        return switch (id)
        {
            case "security" -> good
              ? new Reading("Sécurité", null, null)
              : new Reading("Sécurité", "Aucun garde ne protège la ville.", "Achète des gardes à l'Académie de combat ou à l'Archerie.");
            case "social" -> good
              ? new Reading("Ambiance", null, null)
              : new Reading("Ambiance", "Des voisins sont sans maison, malades ou affamés.", null);
            case "health" -> new Reading("Santé", null, "Fais-le soigner à l'hôpital ou à l'Intendance.");
            case "idleatjob" -> new Reading("Désœuvrement", "Il est à son poste mais ne peut pas travailler.",
              "Vois ce qui manque dans les demandes de sa hutte.");
            case "slepttonight" -> good
              ? new Reading("Sommeil", null, null)
              : new Reading("Sommeil", "Il n'a pas dormi depuis deux nuits ou plus.", "Il lui faut une maison avec un lit.");
            case "food" -> good
              ? new Reading("Repas", null, null)
              : new Reading("Repas", "Ses repas manquent de variété ou de qualité. Plus sa maison est grande, plus il est exigeant.",
                "Propose plus de plats différents au restaurant.");
            case "greatfood" -> new Reading("Bon repas", null, null);
            case "school" -> good
              ? new Reading("École", null, null)
              : new Reading("École", "Cet enfant ne va pas à l'école.", "Construis une école.");
            case "mysticalsite" -> new Reading("Site mystique", null, null);
            case "damage" -> new Reading("Blessure", null, null);
            case "death" -> new Reading("Deuil", null, null);
            case "raidwithoutdeath" -> new Reading("Raid repoussé", null, null);
            case "quest" -> new Reading("Quête", null, null);
            default -> new Reading(Component.translatable(NAME_KEY + id).getString(), Component.translatable(DESC_KEY + id).getString(), null);
        };
    }
}
