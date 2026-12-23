package fr.kodistan.interregne.ecurie;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * A horse a player owns, whether it stands in the world or waits in its box. {@code corps} is the last picture of its entity
 * (the saddlebags and the bond are in it); {@code generation} tells the entity that counts from an older copy a chunk may bring
 * back.
 */
public final class Monture
{
    public final UUID    id;
    public final Race    race;
    public final boolean offert;

    Style       style;
    CompoundTag corps = new CompoundTag();
    int         generation;
    int         lien;
    /** Overworld game time its rest ends at, and how long that rest lasts, in ticks. */
    long        reposFin;
    long        reposDuree;
    /** It fell: the next time it leaves its box, it leaves it healed. */
    boolean     blesse;
    /**
     * Its body was put into the world ({@code partir}, {@code sortir}) and not taken back by {@code rentrer}: its box is empty,
     * whether that body's chunk is loaded or not. A body that leaves the world any other way keeps it true until {@code ranger}.
     */
    boolean     dehors;
    /** What it looks like ({@link MontureEntites#apparence}), read from its body each time it is photographed. */
    CompoundTag apparence = new CompoundTag();

    Monture(final UUID id, final Race race, final Style style, final boolean offert)
    {
        this.id = id;
        this.race = race;
        this.style = style;
        this.offert = offert;
    }

    public Style style()
    {
        return style;
    }

    public int lien()
    {
        return lien;
    }

    public boolean dehors()
    {
        return dehors;
    }

    /** Never changed by the reader: a copy is not made, the stables' exhibition reads it on every check. */
    public CompoundTag apparence()
    {
        return apparence;
    }

    public String nom()
    {
        return style.appele(race);
    }

    public long reste(final long maintenant)
    {
        return Math.max(0, reposFin - maintenant);
    }

    CompoundTag save()
    {
        final CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("race", race.name());
        tag.put("style", style.save());
        tag.put("corps", corps);
        tag.putInt("generation", generation);
        tag.putInt("lien", lien);
        tag.putLong("repos_fin", reposFin);
        tag.putLong("repos_duree", reposDuree);
        tag.putBoolean("blesse", blesse);
        tag.putBoolean("offert", offert);
        tag.putBoolean("dehors", dehors);
        tag.put("apparence", apparence);
        return tag;
    }

    static Monture load(final CompoundTag tag, final Race race)
    {
        final Monture monture = new Monture(tag.getUUID("id"), race, Style.load(tag.getCompound("style")), tag.getBoolean("offert"));
        monture.corps = tag.getCompound("corps");
        monture.generation = tag.getInt("generation");
        monture.lien = tag.getInt("lien");
        monture.reposFin = tag.getLong("repos_fin");
        monture.reposDuree = tag.getLong("repos_duree");
        monture.blesse = tag.getBoolean("blesse");
        monture.dehors = tag.getBoolean("dehors");
        monture.apparence = tag.getCompound("apparence");
        return monture;
    }
}
