package fr.kodistan.interregne.rpg;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.rpg.classes.ClassesServeur;
import fr.kodistan.interregne.rpg.liaison.ArmesLiees;
import fr.kodistan.interregne.rpg.liaison.LiaisonServeur;
import fr.kodistan.interregne.rpg.liaison.SansLivresDeSort;
import fr.kodistan.interregne.rpg.niveau.MonteeNiveauServeur;
import fr.kodistan.interregne.rpg.sorts.SortsRepares;
import fr.kodistan.interregne.rpg.xp.XpColonieEvents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Wires the three RPG lots (docs/rpg.md) only when their mods are loaded: Spell Engine for the spells bound to wands
 * and staves, Pufferfish's Skills for the colony XP and the level-up screen. Both are optional dependencies, because
 * the JUnit run and the plain GameTest folder start without them.
 * <p>
 * Each lot fills its own {@code register} methods, so lots never edit the same file. Rule for those classes: one that
 * names a Spell Engine or Puffish type is only ever touched from a branch below that checked the mod, never through a
 * static {@code @EventBusSubscriber}.
 */
public final class RpgCompat
{
    public static final String SPELL_ENGINE = "spell_engine";
    public static final String PUFFISH_SKILLS = "puffish_skills";

    private RpgCompat()
    {
    }

    public static boolean spellEngine()
    {
        return ModList.get().isLoaded(SPELL_ENGINE);
    }

    public static boolean puffishSkills()
    {
        return ModList.get().isLoaded(PUFFISH_SKILLS);
    }

    /**
     * From the mod constructor.
     */
    public static void register(final IEventBus modBus)
    {
        final boolean spells = spellEngine();
        final boolean skills = puffishSkills();
        // Our own sounds and the loot modifier codec: no foreign type, and the codec must exist whenever our
        // global_loot_modifiers.json names it, with or without Spell Engine
        RpgSons.register(modBus);
        SansLivresDeSort.register(modBus);
        // The class screen's free outfit: item ids only, no foreign type, so always wired
        ClassesServeur.register(modBus);
        if (spells)
        {
            ArmesLiees.register(modBus);
            LiaisonServeur.register(modBus);
            SortsRepares.register();
        }
        if (skills)
        {
            XpColonieEvents.register(modBus);
            MonteeNiveauServeur.register(modBus);
        }
        if (FMLEnvironment.dist.isClient())
        {
            fr.kodistan.interregne.client.rpg.RpgClientCompat.register(modBus, spells, skills);
        }
        InterregneMod.LOGGER.info("L'Interregne RPG: Spell Engine {}, Pufferfish's Skills {}", spells ? "chargé" : "absent", skills ? "chargé" : "absent");
    }

    /**
     * From the mod's payload registration. Only for the lots whose mod is there: the pack loads them on both sides.
     */
    public static void registerPayloads(final PayloadRegistrar registrar)
    {
        ClassesServeur.registerPayloads(registrar);
        if (spellEngine())
        {
            LiaisonServeur.registerPayloads(registrar);
        }
        if (puffishSkills())
        {
            MonteeNiveauServeur.registerPayloads(registrar);
            fr.kodistan.interregne.rpg.classes.RemiseAZero.registerPayloads(registrar);
        }
    }
}
