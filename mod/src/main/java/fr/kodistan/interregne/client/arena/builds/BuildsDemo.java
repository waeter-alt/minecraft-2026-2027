package fr.kodistan.interregne.client.arena.builds;

import fr.kodistan.interregne.arena.build.ArenaBuildFiches;
import fr.kodistan.interregne.client.rpg.classes.Mannequin;
import fr.kodistan.interregne.network.ArenaBuildStatePayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** UiShot: the sixteen real builds for a captured screen, with the sheets of the world's own server, and a made-up player. */
public final class BuildsDemo
{
    private BuildsDemo()
    {
    }

    public static List<ArenaBuildsPayload.Build> builds()
    {
        final IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        return server == null ? List.of() : server.submit(() -> ArenaBuildFiches.fiches(server)).join();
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
