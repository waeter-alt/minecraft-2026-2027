package fr.kodistan.interregne.rpg.classes;

import fr.kodistan.interregne.network.ArbreRemiseAZeroPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.puffish.skillsmod.api.SkillsAPI;

import java.util.List;

/**
 * Every point spent in both trees, given back at once and for free (the skill tree's button). Same effect as Skill Tree
 * RPG's Orb of Oblivion, which it replaces: the same two categories, reset only if points are spent there. Names Puffish
 * types: only reached when Pufferfish's Skills is loaded.
 */
public final class RemiseAZero
{
    public static final List<ResourceLocation> CATEGORIES = List.of(
      ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "class_skills"),
      ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "weapon_skills"));

    private RemiseAZero()
    {
    }

    public static void registerPayloads(final PayloadRegistrar registrar)
    {
        registrar.playToServer(ArbreRemiseAZeroPayload.TYPE, ArbreRemiseAZeroPayload.STREAM_CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof final ServerPlayer player)
            {
                rendre(player);
            }
        }));
    }

    /** The number of points given back, 0 when nothing was spent. */
    public static int rendre(final ServerPlayer player)
    {
        int rendus = 0;
        for (final ResourceLocation id : CATEGORIES)
        {
            final var categorie = SkillsAPI.getCategory(id);
            if (categorie.isEmpty())
            {
                continue;
            }
            final int depenses = categorie.get().getSpentPoints(player);
            if (depenses > 0)
            {
                categorie.get().resetSkills(player);
                rendus += depenses;
            }
        }
        if (rendus > 0)
        {
            player.playNotifySound(SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1f, 1f);
        }
        return rendus;
    }
}
