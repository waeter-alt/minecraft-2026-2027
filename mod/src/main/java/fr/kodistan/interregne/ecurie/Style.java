package fr.kodistan.interregne.ecurie;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.DyeColor;

/**
 * How a horse is dressed: its coat, its carpet (a dye colour, "" for none), its armour ("" for none), saddlebags, the city's
 * banner (worn over an armour only) and its name ("" until it has one: it then goes by its breed).
 */
public record Style(String robe, String tapis, String armure, boolean sacoches, boolean banniere, String nom)
{
    public static final int NOM_MAX = 16;

    public static final StreamCodec<ByteBuf, Style> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(64), Style::robe,
      ByteBufCodecs.stringUtf8(32), Style::tapis,
      ByteBufCodecs.stringUtf8(16), Style::armure,
      ByteBufCodecs.BOOL, Style::sacoches,
      ByteBufCodecs.BOOL, Style::banniere,
      ByteBufCodecs.stringUtf8(64), Style::nom,
      Style::new);

    public static Style neuf(final Race race)
    {
        return new Style(race.robes.get(0).id(), "", "", true, false, "");
    }

    public Style robe(final String valeur)
    {
        return new Style(valeur, tapis, armure, sacoches, banniere, nom);
    }

    public Style tapis(final String valeur)
    {
        return new Style(robe, valeur, armure, sacoches, banniere, nom);
    }

    /** Without an armour there is nothing to fix the banner on. */
    public Style armure(final String valeur)
    {
        return new Style(robe, tapis, valeur, sacoches, banniere && !valeur.isEmpty(), nom);
    }

    public Style sacoches(final boolean valeur)
    {
        return new Style(robe, tapis, armure, valeur, banniere, nom);
    }

    public Style banniere(final boolean valeur)
    {
        return new Style(robe, tapis, armure, sacoches, valeur, nom);
    }

    public Style nom(final String valeur)
    {
        return new Style(robe, tapis, armure, sacoches, banniere, valeur);
    }

    /** What a client asked for, brought back to what exists for this breed. */
    public Style propre(final Race race, final boolean ville)
    {
        final String couleur = DyeColor.byName(tapis, null) == null ? "" : tapis;
        final String bardes = Ecuries.ARMURES.containsKey(armure) ? armure : "";
        final String filtre = StringUtil.filterText(nom.replace("§", "")).strip();
        final int fin = filtre.offsetByCodePoints(0, Math.min(NOM_MAX, filtre.codePointCount(0, filtre.length())));
        return new Style(race.robe(robe) == null ? race.robes.get(0).id() : robe, couleur, bardes, sacoches, banniere && ville && !bardes.isEmpty(), filtre.substring(0, fin).strip());
    }

    public String appele(final Race race)
    {
        return nom.isBlank() ? race.nom : nom.strip();
    }

    /** The mod keeps one coat for a Thoroughbred named Palmiche. */
    public boolean palmiche(final Race race)
    {
        return race == Race.PURSANG && nom.strip().equalsIgnoreCase("palmiche");
    }

    public String nomRobe(final Race race)
    {
        final Race.Robe choisie = race.robe(robe);
        return palmiche(race) ? "Palmiche" : (choisie == null ? race.robes.get(0) : choisie).nom();
    }

    public CompoundTag save()
    {
        final CompoundTag tag = new CompoundTag();
        tag.putString("robe", robe);
        tag.putString("tapis", tapis);
        tag.putString("armure", armure);
        tag.putBoolean("sacoches", sacoches);
        tag.putBoolean("banniere", banniere);
        tag.putString("nom", nom);
        return tag;
    }

    public static Style load(final CompoundTag tag)
    {
        return new Style(tag.getString("robe"), tag.getString("tapis"), tag.getString("armure"), tag.getBoolean("sacoches"), tag.getBoolean("banniere"), tag.getString("nom"));
    }
}
