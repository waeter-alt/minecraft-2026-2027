package fr.kodistan.interregne.arena;

import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a pedestal holds since the arena lost its ammunition (Duncan, 2026-12-11; docs/oneshot/arenes-retours-2-conception.md,
 * 7.3): contents sorted in families, one colour per family for the beam and the ring, so that a player knows what he
 * runs for before reading the icon. The pedestal types of the arena files do not change; only what they draw does.
 * <p>
 * Pure: strings and a random source, read by the JUnit draw test without loading the game.
 */
public final class ArenaPedestalDraw
{
    public enum Family
    {
        /** The only healing: a heart, red or golden, always taken (retours 3, critère 7). */
        COEUR(0xFF4545),
        /** One of the five small effects of retours 1. */
        BONUS(0xFF6BD5),
        /** One of the five arena items. */
        OBJET(0x6BE36B),
        /** Rage or Shield, the big bonus pedestals: unchanged. */
        GRAND_BONUS(0xB45CFF);

        public final int color;

        Family(final int color)
        {
            this.color = color;
        }

        /** The family's name in translation keys: {@code interregne.arena.pedestal.family.<id>}. */
        public String id()
        {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    // The pedestal types of the arena files
    public static final String CRYSTAL_SMALL = "cristal_petit";
    public static final String CRYSTAL_LARGE = "cristal_gros";
    public static final String BONUS_SMALL = "bonus_petit";
    public static final String BONUS_LARGE = "bonus_gros";

    // Contents
    public static final String HEART = "coeur";
    /** Rarer: a share of the hearts drawn ({@code hearts.goldPercentSmall} and {@code Large}). */
    public static final String GOLDEN_HEART = "coeur_or";
    /** The golden heart's beam and ring are yellow, apart from the gold of the golden pedestal. */
    private static final int GOLDEN_HEART_COLOR = 0xFFE650;

    public static final String ITEM_PREFIX = "objet:";
    public static final String GRENADE = ITEM_PREFIX + "grenade";
    public static final String SMOKE = ITEM_PREFIX + "fumigene";
    public static final String LIGHTNING_FLASK = ITEM_PREFIX + "fiole_foudre";
    public static final String JUMP_PEARL = ITEM_PREFIX + "perle_saut";
    public static final String TOTEM = ITEM_PREFIX + "totem";
    public static final List<String> ITEMS = List.of(GRENADE, SMOKE, LIGHTNING_FLASK, JUMP_PEARL, TOTEM);

    /** Written out: the constants of {@link ArenaBonuses} are the same words, kept out of this pure class. */
    public static final List<String> SMALL_BONUSES = List.of("hate", "bond", "invisibilite", "vampirisme", "peau_de_fer");
    public static final List<String> BIG_BONUSES = List.of("rage", "bouclier");

    /** One line of a draw table: a family and its share in percent, the content picked inside at equal weights. */
    public record Share(Family family, int percent, List<String> contents)
    {
    }

    /** The draw of each pedestal type; each table adds up to 100. */
    public static final Map<String, List<Share>> TABLES = Map.of(
      CRYSTAL_SMALL, List.of(
        new Share(Family.COEUR, 75, List.of(HEART)),
        new Share(Family.OBJET, 25, ITEMS)),
      CRYSTAL_LARGE, List.of(
        new Share(Family.COEUR, 60, List.of(HEART)),
        new Share(Family.OBJET, 40, ITEMS)),
      BONUS_SMALL, List.of(
        new Share(Family.BONUS, 75, SMALL_BONUSES),
        new Share(Family.OBJET, 25, ITEMS)),
      BONUS_LARGE, List.of(
        new Share(Family.GRAND_BONUS, 100, BIG_BONUSES)));

    private ArenaPedestalDraw()
    {
    }

    /**
     * What a pedestal of this type gets at its (re)appearance; a type this class does not know stays itself.
     *
     * @param goldPercent the share of the hearts that are golden, for this type of pedestal
     */
    public static String draw(final String type, final RandomSource random, final int goldPercent)
    {
        final List<Share> table = TABLES.get(type);
        if (table == null)
        {
            return type;
        }
        int roll = random.nextInt(100);
        Share picked = table.getLast();
        for (final Share share : table)
        {
            if (roll < share.percent())
            {
                picked = share;
                break;
            }
            roll -= share.percent();
        }
        final String content = picked.contents().get(random.nextInt(picked.contents().size()));
        return HEART.equals(content) && random.nextInt(100) < goldPercent ? GOLDEN_HEART : content;
    }

    /**
     * What a {@code "fixe": true} pedestal holds, never drawn: a red heart for a crystal pedestal, one of its two
     * bonuses for a bonus pedestal (as before the draws).
     */
    public static String undrawn(final String type, final RandomSource random)
    {
        return switch (type)
        {
            case BONUS_SMALL -> random.nextBoolean() ? "hate" : "bond";
            case BONUS_LARGE -> random.nextBoolean() ? "rage" : "bouclier";
            default -> refill(type);
        };
    }

    /** What the Frenzy puts on an empty crystal pedestal: a red heart, never a rain of items. */
    public static String refill(final String type)
    {
        return switch (type)
        {
            case CRYSTAL_SMALL, CRYSTAL_LARGE -> HEART;
            default -> type;
        };
    }

    /** The family of a content, null for one this class does not know. */
    @Nullable
    public static Family family(final String content)
    {
        if (ITEMS.contains(content))
        {
            return Family.OBJET;
        }
        if (SMALL_BONUSES.contains(content))
        {
            return Family.BONUS;
        }
        if (BIG_BONUSES.contains(content))
        {
            return Family.GRAND_BONUS;
        }
        return HEART.equals(content) || GOLDEN_HEART.equals(content) ? Family.COEUR : null;
    }

    /** The beam's colour of a content: its family's, yellow for the golden heart, white for an unknown one. */
    public static int color(final String content)
    {
        if (GOLDEN_HEART.equals(content))
        {
            return GOLDEN_HEART_COLOR;
        }
        final Family family = family(content);
        return family == null ? 0xFFFFFF : family.color;
    }

    /** The rarity of a content, for the pickup's sound: the golden heart and the effects ring higher. */
    public static String rarity(final String content)
    {
        final Family family = family(content);
        if (family == null)
        {
            return "courant";
        }
        return switch (family)
        {
            case GRAND_BONUS -> "epique";
            case BONUS, OBJET -> "rare";
            case COEUR -> GOLDEN_HEART.equals(content) ? "rare" : "courant";
        };
    }

    /** Every content a pedestal may hold, for /arene dev socle. */
    public static List<String> contents()
    {
        final List<String> all = new ArrayList<>(List.of(HEART, GOLDEN_HEART));
        all.addAll(SMALL_BONUSES);
        all.addAll(BIG_BONUSES);
        all.addAll(ITEMS);
        return all;
    }
}
