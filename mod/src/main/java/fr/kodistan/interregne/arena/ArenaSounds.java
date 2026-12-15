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
    /** Invisibility, vampirism and iron skin: apart from Haste, which alone plays a file of ours. */
    public static final SoundEvent BONUS_EFFECT = of("arene.bonus.effet");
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

    // Hearts and pickups (retours 3); the pickup sound goes by the family of what was taken
    public static final SoundEvent HEART = of("arene.coeur");
    public static final SoundEvent GOLDEN_HEART = of("arene.coeur_or");
    public static final SoundEvent PICKUP_BONUS = of("arene.ramassage.bonus");
    public static final SoundEvent PICKUP_BIG_BONUS = of("arene.ramassage.grand_bonus");
    public static final SoundEvent PICKUP_ITEM = of("arene.ramassage.objet");
    public static final SoundEvent PICKUP_GOLD = of("arene.ramassage.dore");
    public static final SoundEvent PICKUP_RELIC = of("arene.ramassage.relique");

    // The chest rising from the ground in a closed arena, and the reward wheel
    public static final SoundEvent CHEST_CRACK = of("arene.coffre.fissure");
    public static final SoundEvent CHEST_RISE = of("arene.coffre.sortie");
    public static final SoundEvent WHEEL_TICK = of("arene.roue.tic");
    public static final SoundEvent WHEEL_LOCK = of("arene.roue.verrou");
    public static final SoundEvent WHEEL_REWARD = of("arene.roue.recompense");

    // The K.O. (see ArenaKO)
    public static final SoundEvent KO_BLOW = of("arene.ko.coup");
    public static final SoundEvent KO_ROCKET = of("arene.ko.fusee");
    public static final SoundEvent KO_BURST = of("arene.ko.eclat");
    public static final SoundEvent KO_BOOM = of("arene.ko.explosion");
    public static final SoundEvent KO_TWINKLE = of("arene.ko.scintillement");

    // Le Piège: a trap ready again, the Surge and its transfers
    public static final SoundEvent TRAP_READY = of("arene.piege.pret");
    public static final SoundEvent SURGE_WARNING = of("arene.piege.surtension_preavis");
    public static final SoundEvent SURGE_START = of("arene.piege.surtension_debut");
    public static final SoundEvent SURGE_THUNDER = of("arene.piege.surtension_foudre");
    public static final SoundEvent SURGE_END = of("arene.piege.surtension_fin");
    public static final SoundEvent TRANSFER = of("arene.piege.transfert");

    // Abysses and Croissant de glace
    public static final SoundEvent HEART_CAPTURE = of("arene.abysses.capture");
    public static final SoundEvent BEACON_FIRE = of("arene.glace.feu");
    public static final SoundEvent BEACON_FIRE_ROAR = of("arene.glace.feu_souffle");

    // Le Feu: eruption, chimneys, lava bombs and the Forge
    public static final SoundEvent VOLCANO_RUMBLE = of("arene.feu.grondement");
    public static final SoundEvent ERUPTION_END = of("arene.feu.fin_eruption");
    public static final SoundEvent CHIMNEY_IN = of("arene.feu.cheminee_entree");
    public static final SoundEvent CHIMNEY_OUT = of("arene.feu.cheminee_sortie");
    public static final SoundEvent BOMB_LAUNCH = of("arene.feu.bombe_depart");
    public static final SoundEvent BOMB_IMPACT = of("arene.feu.bombe_impact");
    public static final SoundEvent FORGE_TAKEN = of("arene.feu.forge_prise");
    public static final SoundEvent MOLTEN_IGNITE = of("arene.feu.lame");
    public static final SoundEvent MOLTEN_ANVIL = of("arene.feu.lame_enclume");
    public static final SoundEvent MOLTEN_END = of("arene.feu.lame_fin");
    public static final SoundEvent FORGE_COOLING = of("arene.feu.forge_tiedit");
    public static final SoundEvent FORGE_BELL = of("arene.feu.forge_cloche");

    // Les Portes and Ténèbres
    public static final SoundEvent GOLDEN_DOOR = of("arene.portes.doree");
    public static final SoundEvent GOLDEN_DOOR_REWARD = of("arene.portes.doree_gain");
    public static final SoundEvent BLACKOUT_WARNING = of("arene.tenebres.preavis");
    public static final SoundEvent BLACKOUT_FLICKER = of("arene.tenebres.vacille");
    public static final SoundEvent SANCTUARY = of("arene.tenebres.sanctuaire");
    public static final SoundEvent FLAME_TAKEN = of("arene.tenebres.flamme");
    public static final SoundEvent LIGHTS_BACK = of("arene.tenebres.retour");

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
