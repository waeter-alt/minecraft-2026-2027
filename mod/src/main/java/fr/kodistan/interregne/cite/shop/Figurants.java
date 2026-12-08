package fr.kodistan.interregne.cite.shop;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;

/**
 * The city's crowd: guards, passers-by, courtiers, a minstrel, a priest. None of them sells anything; a right-click gets a
 * line of conversation, drawn from the figurant's own repertoire so a guard never talks like a washerwoman.
 */
public final class Figurants
{
    private static final Map<String, List<String>> LINES = Map.of(
      "garde_imperial", List.of("Circulez, citoyen, la cité est sous bonne garde.", "La Banque est au sud de la place, le Palais au nord : ne vous perdez pas.",
        "Pas de duel dans les rues, l'arène est faite pour ça.", "Une bourse bien remplie attire les voleurs : passez à la Banque.", "L'Empire veille, citoyen."),
      "passant", List.of("Belle journée pour flâner, n'est-ce pas ?", "Les fleurs du Croissant n'ont jamais été aussi belles.", "On dit que la forge du sud tient des armes d'exception.",
        "Je cherche l'auberge... c'est bien par là ?"),
      "passante", List.of("Le marché sent bon le pain chaud ce matin.", "Les roses de la fontaine, j'en rêve toute la semaine.", "Vous avez vu les bannières ? Elles changent à chaque fête.",
        "Mon mari joue aux machines du casino. Je préfère les fleurs."),
      "bourgeois", List.of("Les affaires sont bonnes, merci de demander.", "Un marché bien tenu, voilà ce qui fait une capitale.", "Je placerais bien quelques Couronnes à la Banque.",
        "Les prix montent à la criée, il faut vendre au bon moment."),
      "ouvrier", List.of("Il y a toujours une pierre à poser dans cette ville.", "Le chantier ne dort jamais, ni moi non plus.", "Mon contremaître dit que les remparts tiendront mille ans."),
      "courtisan", List.of("Sa Majesté reçoit à l'heure qu'il lui plaît.", "Le Palais est plus beau de nuit, aux chandelles.", "Chut : les murs ont des oreilles, ici.",
        "Un titre, ça s'achète... ou ça se gagne, dit-on."),
      "menestrel", List.of("Une chanson contre une chope, voilà mon tarif.", "Je compose une ballade sur la prise des remparts, elle fera pleurer.",
        "La taverne a le meilleur public de l'Empire."),
      "pretre", List.of("Que la lumière des vitraux vous accompagne.", "Les portails sont sous la garde de la Cathédrale : entrez avec prudence.",
        "Prier ne coûte rien, mais le cierge est à une Couronne."));

    private Figurants()
    {
    }

    public static void register()
    {
        for (final String id : LINES.keySet())
        {
            ShopBehaviour.register(id, new ShopBehaviour()
            {
                @Override
                public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
                {
                    final List<String> lines = LINES.get(id);
                    final String line = lines.get(player.getRandom().nextInt(lines.size()));
                    player.sendSystemMessage(Component.literal(Vendors.name(id) + " : « " + line + " »").withStyle(ChatFormatting.GRAY));
                    return true;
                }
            });
        }
    }

    public static boolean has(final String id)
    {
        return LINES.containsKey(id);
    }
}
