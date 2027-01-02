package fr.kodistan.interregne.arena.build;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Entree;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Genre;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Valeur;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.api.spell.summon.AttributeScaling;
import net.spell_engine.api.spell.summon.SummonBehaviour;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.SpellModifiers;
import net.spell_engine.internals.SpellParameters;
import net.spell_engine.internals.container.SpellContainerSource;
import net.spell_power.api.SpellPower;
import net.spell_power.api.statuseffects.VulnerabilityEffect;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The figures of every build's sheet, read in the spell engine, never copied by hand
 * (docs/oneshot/arenes-combat-conception.md, 4). The same for every player: worked out once, at the first need and after
 * each reload of the data.
 * <p>
 * Which figures to work out is said by the texts themselves ({@code interregne.arena.build.sort.*}): each of their
 * tokens is {@code kind[:where[:detail]]}, with a unit after {@code |}. {@code where} is the index of an impact in the
 * spell's file; {@code m}, or {@code m.<index>}, aims at what level 2 lends for that spell. The kinds:
 * <ul>
 * <li>{@code d:0}, {@code h:0}: damage and healing, without critical; per second for a held spell (haste included), fully charged for a
 * charged one. {@code d:0:tir}: one shot of a held spell. {@code d:coup}: a blow of the weapon. {@code d:fleche}: an
 * arrow. {@code d:invoc}, {@code h:invoc}: what a summoned creature does.</li>
 * <li>{@code temps:0}, {@code temps:nuage}, {@code temps:reserve}: seconds. {@code cumuls:0}, {@code cumuls:reserve},
 * {@code cumuls:canal}: how many times.</li>
 * <li>{@code effet:0}, {@code effet:0:haste}: what one stack of an effect changes, in %. {@code faiblesse:0}: the same for
 * the damage of one school. {@code fois:0}: how many times faster the effect makes what it speeds up.</li>
 * </ul>
 * The others are named in {@link Moteur#valeur}. No kind but those two may start with d or h: the screen paints by that
 * letter.
 */
public final class ArenaBuildFiches
{
    private static final String TEXTES = "interregne.arena.build.sort.";
    private static final Pattern JETON = Pattern.compile("\\{([^{}]+)}");
    /** Headers of a spell held or charged, sent instead of {@link ArenaBuildsPayload#INCANTATION}. */
    private static final String CANALISATION = "canalisation";
    private static final String CHARGE = "charge";

    /** The tokens of each text, by the path of the spell. The texts are in the jar: read once. */
    private static Map<String, Set<String>> jetons;

    private static List<ArenaBuildsPayload.Build> fiches = List.of();
    private static List<ArenaBuild> source;
    private static MinecraftServer serveur;

    private ArenaBuildFiches()
    {
    }

    /** The sixteen builds with the value of each token of their texts at both levels, in the order of {@link ArenaBuilds#all()}. */
    public static synchronized List<ArenaBuildsPayload.Build> fiches(final MinecraftServer server)
    {
        // A reload gives a new list, a new world a new server
        if (source != ArenaBuilds.all() || serveur != server)
        {
            source = ArenaBuilds.all();
            serveur = server;
            fiches = ModList.get().isLoaded("spell_engine") ? Moteur.fiches(server, source) : List.of();
        }
        return fiches;
    }

    /** The data was reloaded: worked out again at the next need. */
    public static synchronized void oublier()
    {
        source = null;
        serveur = null;
        fiches = List.of();
    }

    /** The figures of this level worked out on a player who really wears the build: what the sheets must say. */
    public static Map<String, Map<String, Double>> portees(final ServerPlayer porteur, final ArenaBuild build, final int niveau)
    {
        return Moteur.portees(porteur, build, niveau);
    }

    /** Every token of the texts of this spell or bonus, in both languages. */
    public static synchronized Set<String> jetons(final String sort)
    {
        if (jetons == null)
        {
            jetons = new HashMap<>();
            lire("fr_fr");
            lire("en_us");
        }
        return jetons.getOrDefault(sort.substring(sort.indexOf(':') + 1), Set.of());
    }

    private static void lire(final String langue)
    {
        try (InputStream in = ArenaBuildFiches.class.getResourceAsStream("/assets/interregne/lang/" + langue + ".json"))
        {
            if (in == null)
            {
                throw new IOException("absent");
            }
            final JsonObject textes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (final String cle : textes.keySet())
            {
                if (!cle.startsWith(TEXTES))
                {
                    continue;
                }
                final String chemin = cle.substring(TEXTES.length(), cle.indexOf('.', TEXTES.length()));
                final Matcher m = JETON.matcher(textes.get(cle).getAsString());
                while (m.find())
                {
                    jetons.computeIfAbsent(chemin, c -> new LinkedHashSet<>()).add(m.group(1));
                }
            }
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Textes des builds illisibles ({}) : leurs chiffres manqueront", langue, e);
        }
    }

    /** Names Spell Engine types: only loaded when the mod is there. */
    private static final class Moteur
    {
        private static final GameProfile MODELE = new GameProfile(UUID.nameUUIDFromBytes("fiches-des-builds".getBytes(StandardCharsets.UTF_8)), "fiches_builds");
        private static final String SOURCE = "interregne:arene_build";

        /** An impact, and the spell in whose name it is worked out. */
        private record Touche(Holder<Spell> sort, Spell.Impact impact)
        {
        }

        private final ServerLevel level;
        private final Registry<Spell> sorts;
        private final ServerPlayer joueur;
        private final ArenaBuild build;

        static List<ArenaBuildsPayload.Build> fiches(final MinecraftServer server, final List<ArenaBuild> builds)
        {
            final long debut = System.nanoTime();
            final List<ArenaBuildsPayload.Build> fiches = builds.stream().map(build -> {
                final Moteur un = new Moteur(server, build, 1);
                final Moteur deux = new Moteur(server, build, 2);
                final List<Entree> entrees = new ArrayList<>();
                build.sorts().forEach(s -> entrees.add(entree(un, s, deux, s, s, Genre.SORT, build.ameliorations().containsKey(s))));
                build.bonus().forEach(s -> entrees.add(
                  entree(un, s, deux, build.bonusNiveau2().getOrDefault(s, s), s, Genre.BONUS, build.bonusNiveau2().containsKey(s))));
                // Only lent at level 2: the same figures on both tabs
                final String ajoute = build.bonusAjoute();
                entrees.add(entree(deux, ajoute, deux, ajoute, ajoute, Genre.BONUS_AJOUTE, false));
                return new ArenaBuildsPayload.Build(build.id(), build.classe().id, build.rang(), entrees);
            }).toList();
            InterregneMod.LOGGER.info("Fiches des {} builds d'arène calculées en {} ms", fiches.size(), (System.nanoTime() - debut) / 1_000_000);
            return fiches;
        }

        static Map<String, Map<String, Double>> portees(final ServerPlayer porteur, final ArenaBuild build, final int niveau)
        {
            final Moteur moteur = new Moteur(porteur, build);
            final List<String> sorts = new ArrayList<>(build.sorts());
            sorts.addAll(build.bonus());
            if (niveau > 1)
            {
                sorts.add(build.bonusAjoute());
            }
            final Map<String, Map<String, Double>> valeurs = new HashMap<>();
            for (final String sort : sorts)
            {
                final Set<String> voulus = new LinkedHashSet<>(jetons(sort));
                // What only level 2 lends cannot be read at level 1
                voulus.removeIf(jeton -> niveau == 1 && (jeton.contains(":m.") || jeton.contains(":m|") || jeton.endsWith(":m")));
                voulus.add(ArenaBuildsPayload.RECHARGE);
                voulus.add(ArenaBuildsPayload.PORTEE);
                if (build.sorts().contains(sort))
                {
                    voulus.add(moteur.incantation(sort));
                }
                final String lu = niveau > 1 ? build.bonusNiveau2().getOrDefault(sort, sort) : sort;
                voulus.forEach(jeton -> valeurs.computeIfAbsent(sort, s -> new HashMap<>()).put(jeton, moteur.valeur(lu, sort, jeton)));
            }
            return valeurs;
        }

        private static Entree entree(final Moteur un, final String sortUn, final Moteur deux, final String sortDeux, final String sort, final Genre genre,
          final boolean ameliore)
        {
            final Set<String> voulus = new LinkedHashSet<>();
            voulus.add(ArenaBuildsPayload.RECHARGE);
            voulus.add(ArenaBuildsPayload.PORTEE);
            if (genre == Genre.SORT)
            {
                voulus.add(deux.incantation(sort));
            }
            voulus.addAll(jetons(sort));
            final List<Valeur> valeurs = new ArrayList<>();
            for (final String jeton : voulus)
            {
                try
                {
                    final double v2 = deux.valeur(sortDeux, sort, jeton);
                    // What only level 2 lends has no first level
                    final boolean prete = jeton.contains(":m.") || jeton.contains(":m|") || jeton.endsWith(":m");
                    valeurs.add(new Valeur(jeton, prete ? v2 : un.valeur(sortUn, sort, jeton), v2));
                }
                catch (final RuntimeException e)
                {
                    InterregneMod.LOGGER.error("Fiche {} : « {} » n'a pas de valeur dans {} : {}", deux.build.id(), jeton, sort, e.toString());
                }
            }
            return new Entree(sort, genre, ameliore, valeurs);
        }

        private Moteur(final ServerPlayer porteur, final ArenaBuild build)
        {
            this.level = porteur.serverLevel();
            this.sorts = SpellRegistry.from(level);
            this.build = build;
            this.joueur = porteur;
        }

        private Moteur(final MinecraftServer server, final ArenaBuild build, final int niveau)
        {
            this.level = server.overworld();
            this.sorts = SpellRegistry.from(level);
            this.build = build;
            this.joueur = new FakePlayer(level, MODELE);
            final ArenaBuildItems.Tenue tenue = ArenaBuildItems.tenue(build, niveau);
            porter(EquipmentSlot.HEAD, tenue.tete());
            porter(EquipmentSlot.CHEST, tenue.torse());
            porter(EquipmentSlot.LEGS, tenue.jambes());
            porter(EquipmentSlot.FEET, tenue.pieds());
            porter(EquipmentSlot.MAINHAND, tenue.main());
            porter(EquipmentSlot.OFFHAND, tenue.gauche());
            final SpellContainerSource.Owner porteur = (SpellContainerSource.Owner) joueur;
            porteur.serverSideSpellContainers().put(SOURCE, new SpellContainer(SpellContainer.ContentType.NONE, "", "", 0, build.prets(niveau)));
            porteur.spellContainerCache().clear();
            SpellContainerSource.update(joueur);
        }

        /** A fake player never ticks: the attributes of what it wears are given by hand. */
        private void porter(final EquipmentSlot place, final ItemStack stack)
        {
            joueur.setItemSlot(place, stack);
            stack.forEachModifier(place, (attribut, modificateur) -> {
                final AttributeInstance instance = joueur.getAttribute(attribut);
                if (instance != null)
                {
                    instance.removeModifier(modificateur.id());
                    instance.addTransientModifier(modificateur);
                }
            });
        }

        private Holder<Spell> sort(final String id)
        {
            return sorts.getHolder(ResourceLocation.parse(id)).orElseThrow(() -> new IllegalStateException("sort inconnu : " + id));
        }

        private String incantation(final String id)
        {
            final Spell sort = sort(id).value();
            return SpellParameters.isChanneled(sort) ? CANALISATION : SpellParameters.chargeConfigOf(sort) != null ? CHARGE : ArenaBuildsPayload.INCANTATION;
        }

        /**
         * @param id   the spell whose file is read (at level 2, the stronger copy of a bonus)
         * @param base the spell as named by the build, under which its upgrades are listed
         */
        private double valeur(final String id, final String base, final String jeton)
        {
            final Holder<Spell> holder = sort(id);
            final Spell sort = holder.value();
            final int barre = jeton.indexOf('|');
            final String[] mots = (barre < 0 ? jeton : jeton.substring(0, barre)).split(":");
            final String ou = mots.length > 1 ? mots[1] : "";
            final String detail = mots.length > 2 ? mots[2] : "";
            return switch (mots[0])
            {
                case ArenaBuildsPayload.RECHARGE -> SpellParameters.getCooldownDuration(joueur, ou.isEmpty() ? holder : passif(base));
                case ArenaBuildsPayload.PORTEE -> portee(holder);
                case ArenaBuildsPayload.INCANTATION, CANALISATION, CHARGE -> SpellParameters.getCastDuration(joueur, sort);
                case "d", "h" -> switch (ou)
                {
                    case "coup" -> SpellPower.getSpellPower(sort.school, joueur).baseValue() * (1 + sort.deliver.melee.attacks.get(0).damage_bonus
                          + modificateurs(holder).stream().mapToDouble(m -> m.melee_damage_multiplier).sum());
                    case "fleche" -> SpellPower.getSpellPower(sort.school, joueur).baseValue() * sort.arrow_perks.damage_multiplier;
                    case "invoc" -> invocation(holder);
                    default -> {
                        final Touche touche = touche(holder, base, ou);
                        yield points(touche, joueur) * canalise(touche, detail.equals("tir"));
                    }
                };
                case "temps" -> switch (ou)
                {
                    case "nuage" -> sort.deliver.clouds.get(0).time_to_live_seconds;
                    case "reserve" -> sort.deliver.stash_effect.duration;
                    default -> temps(touche(holder, base, ou));
                };
                case "cumuls" -> switch (ou)
                {
                    case "reserve" -> 1 + reserve(holder);
                    case "canal" -> SpellParameters.channelTicks(joueur, holder);
                    default -> 1 + cumul(touche(holder, base, ou), Integer.MAX_VALUE);
                };
                // Points of damage absorbed, once every shot of the spell has given its share
                case "absorption" -> ou.equals("reserve")
                  ? points(effet(sort.deliver.stash_effect.id), reserve(holder))
                  : absorption(touche(holder, base, ou));
                case "effet" -> ou.equals("reserve")
                  ? pourcent(effet(sort.deliver.stash_effect.id), detail)
                  : pourcent(effet(touche(holder, base, ou).impact().action.status_effect.effect_id), detail);
                case "fois" -> 1 + pourcent(effet(touche(holder, base, ou).impact().action.status_effect.effect_id), detail) / 100;
                case "faiblesse" -> faiblesse(holder, touche(holder, base, ou));
                // Of the trigger, or of an impact lent by level 2
                case "chance" -> 100 * (ou.isEmpty() ? sort.passive.triggers.get(0).chance
                  : ou.equals("m") ? passif(base).value().passive.triggers.get(0).chance : touche(holder, base, ou).impact().chance);
                case "sous" -> 100 * seuil(sort.passive.triggers.get(0));
                case "tirs" -> 1 + lancement(sort).extra_launch_count + modificateurs(holder).stream()
                  .mapToInt(m -> m.projectile_launch == null || m.projectile_launch.extra_launch_mod > 0 ? 0 : m.projectile_launch.extra_launch_count).sum();
                // One shot in how many comes with another
                case "un_sur" -> modificateurs(holder).stream().filter(m -> m.projectile_launch != null).findFirst().orElseThrow().projectile_launch.extra_launch_mod;
                case "invocations" -> sort.impacts.get(0).action.summon.group_count * sort.impacts.get(0).action.summon.spawn_count
                  + modificateurs(holder).stream().mapToInt(m -> m.summon_spawn_count_add).sum();
                case "pieces" -> places(holder).size();
                case "allonge" -> places(holder).stream().mapToDouble(p -> p.location_offset_by_look).max().orElseThrow();
                // The cloud strikes its area, then the spell it carries strikes its own
                case "coups" -> sort.deliver.clouds.get(0).impact_cap * (sort.area_impact == null ? 1 : 2);
                case "battement" -> sort.deliver.clouds.get(0).impact_tick_interval / 20.0;
                case "zone" -> sort.deliver.meteor.launch_radius + modificateurs(holder).stream().mapToDouble(m -> m.meteor_launch_radius_add).sum();
                case "rayon" -> switch (ou)
                {
                    case "" -> sort.area_impact.radius;
                    case "nuage" -> sort.deliver.clouds.get(0).volume.combinedRadius(SpellPower.getSpellPower(sort.school, joueur).nonCriticalValue());
                    default -> rayonPrete(holder, base);
                };
                case "rebonds" -> (ou.isEmpty() ? sort.deliver.projectile.projectile.perks.ricochet : 0)
                  + modificateurs(holder).stream().mapToInt(m -> m.projectile_perks == null ? 0 : m.projectile_perks.ricochet).sum();
                case "perce" -> sort.deliver.projectile.projectile.perks.pierce;
                case "murs" -> sort.deliver.projectile.projectile.perks.bounce;
                case "fleche" -> 100 * sort.arrow_perks.damage_multiplier;
                case "saut" -> sort.impacts.get(0).action.teleport.forward.distance
                  + modificateurs(holder).stream().mapToDouble(m -> m.teleport_distance_add).sum();
                case "reduction" -> -touche(holder, base, ou).impact().action.cooldown.actives.duration_add / 20.0;
                default -> throw new IllegalArgumentException("jeton inconnu");
            };
        }

        private List<Spell.Modifier> modificateurs(final Holder<Spell> sort)
        {
            return SpellModifiers.of(joueur, sort);
        }

        /** {@code 0}: an impact of the spell. {@code m.0}: one of those level 2 lends for it. */
        private Touche touche(final Holder<Spell> sort, final String base, final String ou)
        {
            if (!ou.startsWith("m."))
            {
                return new Touche(sort, sort.value().impacts.get(Integer.parseInt(ou)));
            }
            final List<Touche> pretees = new ArrayList<>();
            for (final String id : build.ameliorations().getOrDefault(base, List.of()))
            {
                final Holder<Spell> amelioration = sort(id);
                if (amelioration.value().type == Spell.Type.PASSIVE)
                {
                    amelioration.value().impacts.forEach(i -> pretees.add(new Touche(amelioration, i)));
                }
                amelioration.value().modifiers.forEach(m -> m.impacts.forEach(i -> pretees.add(new Touche(sort, i))));
            }
            return pretees.get(Integer.parseInt(ou.substring(2)));
        }

        /** The upgrades that are a passive of their own (an explosion, a chance to recharge). */
        private Holder<Spell> passif(final String base)
        {
            return build.ameliorations().get(base).stream().map(this::sort).filter(s -> s.value().type == Spell.Type.PASSIVE).findFirst().orElseThrow();
        }

        private double rayonPrete(final Holder<Spell> sort, final String base)
        {
            return modificateurs(sort).stream().filter(m -> m.replacing_area_impact != null).findFirst().map(m -> m.replacing_area_impact)
              .orElseGet(() -> passif(base).value().area_impact).radius;
        }

        /** Damage or healing as {@code SpellImpacts} works it out, on a target that nothing weakens, without critical. */
        private double points(final Touche touche, final LivingEntity lanceur)
        {
            final Spell.Impact.Action action = touche.impact().action;
            final SpellPower.Result brute = SpellExecution.Power.resolve(touche.sort().value(), touche.impact(), lanceur, null, null);
            final double bonus = SpellModifiers.ofImpact(lanceur, touche.sort(), touche.impact(), null).stream()
              .mapToDouble(m -> m.power_modifier == null ? 0 : m.power_modifier.power_multiplier).sum();
            final double puissance = SpellExecution.Power.clamped(
              new SpellPower.Result(brute.school(), brute.baseValue() * (1 + bonus), brute.criticalChance(), brute.criticalDamage()), action).nonCriticalValue();
            return puissance * (action.damage != null ? action.damage.spell_power_coefficient : action.heal.spell_power_coefficient);
        }

        /**
         * What a held spell makes of the points of an impact, for one shot or for a second. Haste shortens the channel but
         * leaves each shot its strength, so more of them fit in a second; it also strengthens each shot that heals.
         */
        private double canalise(final Touche touche, final boolean parTir)
        {
            final Spell sort = touche.sort().value();
            // What a spell keeps in store is spent after the channel, blow by blow
            if (!SpellParameters.isChanneled(sort) || sort.deliver.type == Spell.Delivery.Type.STASH_EFFECT)
            {
                return 1;
            }
            final double soin = touche.impact().action.type == Spell.Impact.Action.Type.HEAL
              ? SpellPower.getHaste(joueur, touche.impact().school != null ? touche.impact().school : sort.school) : 1;
            final double tir = SpellParameters.channelValueMultiplier(sort) * soin;
            return parTir ? tir : tir * SpellParameters.channelTicks(joueur, touche.sort()) / SpellParameters.getCastDuration(joueur, sort);
        }

        private double temps(final Touche touche)
        {
            final List<Spell.Modifier> modificateurs = SpellModifiers.ofImpact(joueur, touche.sort(), touche.impact());
            final Spell.Impact.Action action = touche.impact().action;
            return switch (action.type)
            {
                case STATUS_EFFECT -> action.status_effect.duration + modificateurs.stream().mapToDouble(m -> m.effect_duration_add).sum();
                case FIRE -> action.fire.duration + action.fire.tick_offset / 20.0;
                case SUMMON -> action.summon.behaviour.lifespan.active_seconds + modificateurs.stream().mapToInt(m -> m.summon_behaviour.lifespan.active_seconds_add).sum();
                case SPAWN -> action.spawns.get(0).time_to_live_seconds + modificateurs.stream().mapToDouble(m -> m.spawn_duration_add).sum();
                default -> throw new IllegalArgumentException("pas de durée : " + action.type);
            };
        }

        /** Highest amplifier of the effect after this many hits, by the rules of {@code SpellImpacts}. */
        private int cumul(final Touche touche, final int fois)
        {
            final Spell.Impact.Action.StatusEffect effet = touche.impact().action.status_effect;
            final List<Spell.Modifier> modificateurs = SpellModifiers.ofImpact(joueur, touche.sort(), touche.impact());
            final double puissance = SpellExecution.Power.clamped(
              SpellExecution.Power.resolve(touche.sort().value(), touche.impact(), joueur, null, null), touche.impact().action).nonCriticalValue();
            final int pas = effet.amplifier + (int) (effet.amplifier_power_multiplier * puissance)
              + modificateurs.stream().mapToInt(m -> m.effect_amplifier_add).sum();
            final int plafond = effet.amplifier_cap + (int) (effet.amplifier_cap_power_multiplier * puissance)
              + modificateurs.stream().mapToInt(m -> m.effect_amplifier_cap_add).sum();
            if (effet.apply_mode != Spell.Impact.Action.StatusEffect.ApplyMode.ADD)
            {
                return plafond > 0 ? Math.min(pas, plafond) : pas;
            }
            final int premier = Math.max(pas - 1, 0);
            // An effect added with an amplifier of 0 is only renewed, whatever its cap says
            return pas == 0 || fois <= 1 ? premier : (int) Math.min(premier + (long) pas * (fois - 1), plafond);
        }

        private int reserve(final Holder<Spell> sort)
        {
            final Spell.Delivery.StashEffect reserve = sort.value().deliver.stash_effect;
            return reserve.amplifier + (int) (reserve.amplifier_power_multiplier * SpellPower.getSpellPower(sort.value().school, joueur).nonCriticalValue())
              + modificateurs(sort).stream().mapToInt(m -> m.stash_amplifier_add).sum();
        }

        private double absorption(final Touche touche)
        {
            final int fois = Math.max(1, touche.sort().value().active == null ? 1 : SpellParameters.channelTicks(joueur, touche.sort()));
            return points(effet(touche.impact().action.status_effect.effect_id), cumul(touche, fois));
        }

        private static double points(final MobEffect effet, final int amplificateur)
        {
            final double[] points = {Double.NaN};
            effet.createModifiers(amplificateur, (attribut, m) -> {
                if (attribut.is(Attributes.MAX_ABSORPTION))
                {
                    points[0] = m.amount();
                }
            });
            return trouve(points[0], "l'effet n'absorbe rien");
        }

        private static MobEffect effet(final String id)
        {
            return BuiltInRegistries.MOB_EFFECT.getOptional(ResourceLocation.parse(id)).orElseThrow(() -> new IllegalStateException("effet inconnu : " + id));
        }

        /**
         * What one stack changes, always positive: the text says whether it is more or less. A bonus of the wearer's adds
         * up with those of the armour, both counted on the bare value: what the player sees is its share of what he already has.
         */
        private double pourcent(final MobEffect effet, final String attribut)
        {
            final double[] trouve = {Double.NaN};
            effet.createModifiers(0, (lequel, m) -> {
                if (Double.isNaN(trouve[0]) && lequel.unwrapKey().orElseThrow().location().getPath().endsWith(attribut))
                {
                    trouve[0] = 100 * Math.abs(m.amount()) / (effet.getCategory() == MobEffectCategory.HARMFUL ? 1 : deja(lequel, m));
                }
            });
            return trouve(trouve[0], "l'effet ne change pas cet attribut");
        }

        /** By how much the outfit already multiplies what this modifier adds to; 1 for a chance, counted in points. */
        private double deja(final Holder<Attribute> attribut, final AttributeModifier m)
        {
            final AttributeInstance instance = joueur.getAttribute(attribut);
            return instance == null || m.operation() != AttributeModifier.Operation.ADD_MULTIPLIED_BASE || attribut.unwrapKey().orElseThrow().location().getPath().contains("chance") ? 1
              : 1 + instance.getModifiers().stream().filter(d -> d.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE).mapToDouble(AttributeModifier::amount).sum();
        }

        private static double trouve(final double valeur, final String sinon)
        {
            if (Double.isNaN(valeur))
            {
                throw new IllegalArgumentException(sinon);
            }
            return valeur;
        }

        private static double faiblesse(final Holder<Spell> sort, final Touche touche)
        {
            final SpellPower.Vulnerability v = ((VulnerabilityEffect) effet(touche.impact().action.status_effect.effect_id)).getVulnerability(sort.value().school, 0);
            return 100 * Math.max(v.powerBaseMultiplier(), Math.max(v.criticalChanceBonus(), v.criticalDamageBonus()));
        }

        private static double seuil(final Spell.Trigger declencheur)
        {
            final List<Spell.TargetCondition> conditions = declencheur.caster_conditions != null ? declencheur.caster_conditions : declencheur.target_conditions;
            return conditions.get(0).health_percent_below;
        }

        private static Spell.LaunchProperties lancement(final Spell sort)
        {
            return sort.deliver.projectile != null ? sort.deliver.projectile.launch_properties
              : sort.deliver.meteor != null ? sort.deliver.meteor.launch_properties : sort.deliver.shoot_arrow.launch_properties;
        }

        private List<Spell.EntityPlacement> places(final Holder<Spell> sort)
        {
            final Spell.Delivery.Cloud nuage = sort.value().deliver.clouds.get(0);
            final List<Spell.EntityPlacement> places = new ArrayList<>(nuage.additional_placements);
            places.add(nuage.placement);
            modificateurs(sort).forEach(m -> places.addAll(m.additional_placements));
            return places;
        }

        /** Of a spell that summons: how far the creature casts, nothing when it only bites. */
        private double portee(final Holder<Spell> sort)
        {
            final List<Spell.Impact> impacts = sort.value().impacts;
            if (!impacts.isEmpty() && impacts.get(0).action.type == Spell.Impact.Action.Type.SUMMON)
            {
                final SummonBehaviour.Action.Entry action = impacts.get(0).action.summon.behaviour.actions.get(0);
                return action.type == SummonBehaviour.Action.Type.SPELL_CAST ? sort(action.spell_cast.spell_id).value().range : 0;
            }
            return SpellParameters.getMaxRange(joueur, sort);
        }

        /** The first action of the summoned creature, whose attributes follow its owner's as in {@code SummonedEntity}. */
        private double invocation(final Holder<Spell> sort)
        {
            final Spell.Impact.Action.Summon invocation = sort.value().impacts.get(0).action.summon;
            final Entity entity = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(invocation.entity_type_id)).create(level);
            if (!(entity instanceof final LivingEntity creature))
            {
                throw new IllegalStateException("créature inconnue : " + invocation.entity_type_id);
            }
            AttributeScaling suivi = invocation.attribute_scaling;
            for (final Spell.Modifier m : modificateurs(sort))
            {
                suivi = m.summon_attribute_scaling == null ? suivi : AttributeScaling.merged(suivi, m.summon_attribute_scaling);
            }
            for (final AttributeScaling.Entry entry : suivi.entries)
            {
                final AttributeInstance instance = creature.getAttribute(attribut(entry.attribute_id));
                if (instance == null)
                {
                    continue;
                }
                double bonus = 0;
                for (final AttributeScaling.Entry.OwnerModifier m : entry.modifiers)
                {
                    final AttributeInstance maitre = joueur.getAttribute(attribut(m.attribute_id));
                    bonus += maitre == null ? 0 : m.base + maitre.getValue() * m.coefficient;
                }
                instance.addTransientModifier(new AttributeModifier(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "fiche"), bonus,
                  AttributeModifier.Operation.ADD_VALUE));
            }
            final SummonBehaviour.Action.Entry action = invocation.behaviour.actions.get(0);
            if (action.type == SummonBehaviour.Action.Type.MELEE_ATTACK)
            {
                return creature.getAttributeValue(Attributes.ATTACK_DAMAGE);
            }
            final Holder<Spell> lance = sort(action.spell_cast.spell_id);
            return points(new Touche(lance, lance.value().impacts.get(0)), creature);
        }

        private static Holder<Attribute> attribut(final String id)
        {
            return BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(id)).orElseThrow(() -> new IllegalStateException("attribut inconnu : " + id));
        }
    }
}
