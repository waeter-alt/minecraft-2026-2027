package fr.kodistan.interregne.arena.build;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.resources.ResourceLocation;

/** The copies of data/interregne/spell/arene (a bonus of the skill tree at another strength) go by the name of their original. */
public final class ArenaBuildNoms
{
    private static final String DOSSIER = "arene/";

    private ArenaBuildNoms()
    {
    }

    /** The spell whose name and description this one takes: the skill tree's for one of our copies, itself otherwise. */
    public static ResourceLocation origine(final ResourceLocation sort)
    {
        return InterregneMod.MODID.equals(sort.getNamespace()) && sort.getPath().startsWith(DOSSIER)
          ? ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", sort.getPath().substring(DOSSIER.length()).replaceFirst("_n\\d+$", "")) : sort;
    }
}
