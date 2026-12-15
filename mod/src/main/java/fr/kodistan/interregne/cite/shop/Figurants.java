package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.cite.foule.Dialogues;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;

/**
 * The city's crowd: guards, passers-by, courtiers, a minstrel, a priest. None of them sells anything; a right-click gets a
 * line of conversation, drawn from the figurant's own repertoire so a guard never talks like a washerwoman. The lines are
 * in interregne/cite_imperiale/dialogues.json, tips included.
 */
public final class Figurants
{
    /** The lines of each figurant, from dialogues.json (shared with the passers-by of the clients' crowd). */
    private static Map<String, List<Dialogues.Replique>> lines()
    {
        return Dialogues.roles();
    }

    private Figurants()
    {
    }

    public static void register()
    {
        for (final String id : lines().keySet())
        {
            ShopBehaviour.register(id, new ShopBehaviour()
            {
                @Override
                public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
                {
                    final List<Dialogues.Replique> lines = lines().get(id);
                    final String line = lines.get(player.getRandom().nextInt(lines.size())).texte();
                    player.sendSystemMessage(Component.literal(Vendors.name(id) + " : « " + line + " »").withStyle(ChatFormatting.GRAY));
                    return true;
                }
            });
        }
    }

    public static boolean has(final String id)
    {
        return lines().containsKey(id);
    }
}
