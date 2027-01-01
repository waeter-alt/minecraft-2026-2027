package fr.kodistan.interregne.client.arena.builds;

import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildFiches;
import fr.kodistan.interregne.arena.build.ArenaBuilds;
import fr.kodistan.interregne.client.rpg.classes.Mannequin;
import fr.kodistan.interregne.network.ArenaBuildStatePayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Entree;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Genre;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Valeur;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.locale.Language;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;

/**
 * UiShot: the sixteen real builds for a captured screen, with the server's real sheets. Without a sheet, every token of
 * a text gets a made-up figure, which a capture shows but no player sees.
 */
public final class BuildsDemo
{
    private BuildsDemo()
    {
    }

    public static List<ArenaBuildsPayload.Build> builds()
    {
        final IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        final List<ArenaBuildsPayload.Build> fiches = server == null ? List.of() : server.submit(() -> ArenaBuildFiches.fiches(server)).join();
        return fiches.isEmpty() ? ArenaBuilds.all().stream().map(BuildsDemo::inventer).toList() : fiches;
    }

    private static ArenaBuildsPayload.Build inventer(final ArenaBuild b)
    {
        final List<Entree> entrees = new ArrayList<>();
        b.sorts().forEach(s -> entrees.add(entree(s, Genre.SORT, b.ameliorations().containsKey(s))));
        b.bonus().forEach(s -> entrees.add(entree(s, Genre.BONUS, b.bonusNiveau2().containsKey(s))));
        entrees.add(entree(b.bonusAjoute(), Genre.BONUS_AJOUTE, false));
        return new ArenaBuildsPayload.Build(b.id(), b.classe().id, b.rang(), entrees);
    }

    private static Entree entree(final String sort, final Genre genre, final boolean ameliore)
    {
        final List<Valeur> valeurs = new ArrayList<>();
        valeurs.add(new Valeur(ArenaBuildsPayload.RECHARGE, 10, 10));
        if (genre == Genre.SORT)
        {
            valeurs.add(new Valeur(ArenaBuildsPayload.PORTEE, 32, 32));
            valeurs.add(new Valeur(ArenaBuildsPayload.INCANTATION, 1, 1));
        }
        final String texte = Language.getInstance().getOrDefault("interregne.arena.build.sort." + sort.substring(sort.indexOf(':') + 1) + ".texte", "");
        final Matcher m = TextesFiche.JETON.matcher(texte);
        while (m.find())
        {
            final String jeton = m.group(1);
            valeurs.add(switch (jeton.charAt(0))
            {
                case 'd' -> new Valeur(jeton, 14, 17.6);
                case 'h' -> new Valeur(jeton, 6, 7.5);
                default -> new Valeur(jeton, 3, ameliore ? 4 : 3);
            });
        }
        return new Entree(sort, genre, ameliore, valeurs);
    }

    /** The player of the mock-up, a fire mage: his two builds are his, plus what {@code niveaux} says. */
    public static ArenaBuildStatePayload etat(final Map<String, Integer> niveaux, final String porte, final boolean ville, final long influence,
      final int sortieTicks)
    {
        final Map<String, Integer> tous = new java.util.HashMap<>(Map.of("feu_meteore", 1, "feu_brasier", 1));
        tous.putAll(niveaux);
        return new ArenaBuildStatePayload(tous, porte, "feu", ville, influence, 50, 100, sortieTicks, perso(), ArenaBuildStatePayload.Resultat.AUCUN, "",
          Optional.empty());
    }

    private static List<ItemStack> perso()
    {
        return List.of(Mannequin.pile("minecraft:iron_helmet"), Mannequin.pile("minecraft:diamond_chestplate"), Mannequin.pile("minecraft:iron_leggings"),
          Mannequin.pile("minecraft:iron_boots"), Mannequin.pile("minecraft:diamond_axe"), Mannequin.pile("minecraft:shield"));
    }
}
