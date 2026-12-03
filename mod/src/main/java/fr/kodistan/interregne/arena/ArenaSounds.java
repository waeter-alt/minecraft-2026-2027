package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/**
 * The arena's sound events ({@code interregne:arene.*}, listed at the top of {@code sounds.json}). They are not put in
 * a registry: a direct sound event plays as well, and each lot of the arena can use these without sharing a register.
 * Most point to vanilla sounds in {@code sounds.json} for now; a real {@code .ogg} replaces one there, with no code.
 */
public final class ArenaSounds
{
    public static final SoundEvent CROWD_KILL = of("arene.foule.kill");
    /**
     * Multi-kill or shutdown: the long applause.
     */
    public static final SoundEvent CROWD_BIG = of("arene.foule.grand");
    public static final SoundEvent GOLD_PEDESTAL = of("arene.socle.dore");
    public static final SoundEvent CRYSTAL = of("arene.cristal");
    public static final SoundEvent HASTE = of("arene.hate");
    public static final SoundEvent LEAP = of("arene.bond");
    public static final SoundEvent RAGE_START = of("arene.rage.debut");
    public static final SoundEvent RAGE_STEP = of("arene.rage.pas");
    public static final SoundEvent RAGE_POP = of("arene.rage.pop");
    public static final SoundEvent SHIELD_ABSORB = of("arene.bouclier.absorbe");
    public static final SoundEvent SHIELD_BREAK = of("arene.bouclier.brise");
    public static final SoundEvent BAT_CHARGE = of("arene.batte.charge");
    public static final SoundEvent BAT_TICK = of("arene.batte.tictac");
    public static final SoundEvent BAT_IMPACT = of("arene.batte.impact");
    public static final SoundEvent BAT_HOME_RUN = of("arene.batte.homerun");
    public static final SoundEvent BANNER_PLANT = of("arene.renforts.plante");
    public static final SoundEvent SOLDIERS_LAND = of("arene.renforts.atterrit");
    public static final SoundEvent SOLDIERS_SMOKE = of("arene.renforts.fumee");
    public static final SoundEvent AIRDROP_ANNOUNCE = of("arene.largage.annonce");
    public static final SoundEvent AIRDROP_FALL = of("arene.largage.descente");
    public static final SoundEvent AIRDROP_OPEN = of("arene.largage.ouvre");

    private static final SoundEvent PEDESTAL_COMMON = of("arene.socle.courant");
    private static final SoundEvent PEDESTAL_RARE = of("arene.socle.rare");
    private static final SoundEvent PEDESTAL_EPIC = of("arene.socle.epique");
    private static final SoundEvent PEDESTAL_LEGENDARY = of("arene.socle.legendaire");

    private ArenaSounds()
    {
    }

    /**
     * Picking up from a pedestal, by rarity: {@code courant}, {@code rare}, {@code epique}, {@code legendaire}
     * (anything else counts as {@code courant}).
     */
    public static SoundEvent pedestal(final String rarity)
    {
        return switch (rarity)
        {
            case "rare" -> PEDESTAL_RARE;
            case "epique" -> PEDESTAL_EPIC;
            case "legendaire" -> PEDESTAL_LEGENDARY;
            default -> PEDESTAL_COMMON;
        };
    }

    public static SoundEvent of(final String path)
    {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, path));
    }
}
