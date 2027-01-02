package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildFiches;
import fr.kodistan.interregne.arena.build.ArenaBuildLoan;
import fr.kodistan.interregne.arena.build.ArenaBuilds;
import fr.kodistan.interregne.dev.gametest.ArenaBuildDamageTests.Banc;
import fr.kodistan.interregne.dev.gametest.ArenaBuildDamageTests.Banc.Lance;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Genre;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.spell_engine.api.effect.EntityActionsAllowed;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.entity.SpellCloud;
import net.spell_engine.entity.SpellProjectile;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.SpellTriggers;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.target.SpellTarget;
import net.spell_power.api.SpellDamageSource;
import net.spell_power.api.SpellSchools;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/**
 * Every spell and every bonus of the sixteen builds, at both levels, tried on real targets against what its sheet says
 * (docs/oneshot/arenes-combat-conception.md, 11). The figures expected are those of {@link ArenaBuildFiches}, never
 * written here. One test for each build, all at once, each on a platform of its own; what was measured is left in
 * {@code arene-builds-essais/<build>.tsv}.
 * <p>
 * A bonus is set off by the event the game sends: a roll ({@code SpellTriggers.onRoll}, all Combat Roll does), a blow, an
 * arrow, a cast, a wound. Its odds are never touched: it is tried enough times, and the count must fit them.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBuildEssaisTests
{
    private static final String LOT = "arene_builds_essais";
    private static final Path SORTIE = Path.of("arene-builds-essais");
    /** Further than the 64 blocks a bench cleans around itself. */
    private static final int ECART = 176;

    private ArenaBuildEssaisTests()
    {
    }

    @GameTestGenerator
    public static Collection<TestFunction> essais()
    {
        final List<TestFunction> essais = new ArrayList<>();
        final List<String> builds = List.of("arcane_artillerie", "arcane_mobile", "feu_meteore", "feu_brasier", "givre_controle", "givre_ricochet", "archer_precision",
          "archer_meute", "paladin_gardien", "paladin_justicier", "pretre_soigneur", "pretre_chatiment", "voleur_assassin", "voleur_piegeur", "guerrier_berserker",
          "guerrier_gladiateur");
        for (int i = 0; i < builds.size(); i++)
        {
            final String build = builds.get(i);
            final int place = i;
            essais.add(new TestFunction(LOT, "arenabuildessaistests." + build, InterregneMod.MODID + ":empty", 40_000, 0L, true,
              helper -> new Essais(helper, ArenaBuilds.get(build), (place + 1) * ECART).partir()));
        }
        essais.add(new TestFunction(LOT + "_fiches", "arenabuildessaistests.fichesmatchawornbuild", InterregneMod.MODID + ":empty", 400, 0L, true,
          ArenaBuildEssaisTests::fichesMatchAWornBuild));
        return essais;
    }

    /** The sheets are worked out on a player who was never in the world: each figure again on one who wears the build for good. */
    private static void fichesMatchAWornBuild(final GameTestHelper helper)
    {
        final ServerPlayer porteur = ArenaSessionTests.player(helper);
        final List<String> ecarts = new ArrayList<>();
        final int[] compte = new int[1];
        final List<ArenaBuild> builds = List.copyOf(ArenaBuilds.all());
        for (int i = 0; i < builds.size() * 2; i++)
        {
            final ArenaBuild build = builds.get(i / 2);
            final int niveau = 1 + i % 2;
            helper.runAfterDelay(1 + i * 4L, () -> ArenaBuildLoan.apply(porteur, build, niveau));
            for (int tick = 0; tick < 3; tick++)
            {
                helper.runAfterDelay(2 + i * 4L + tick, porteur::doTick);
            }
            helper.runAfterDelay(4 + i * 4L, () -> {
                final ArenaBuildsPayload.Build fiche = fiche(helper, build);
                ArenaBuildFiches.portees(porteur, build, niveau).forEach((sort, valeurs) -> valeurs.forEach((jeton, portee) -> {
                    final double dite = fiche.entrees().stream().filter(e -> e.sort().equals(sort)).flatMap(e -> e.valeurs().stream()).filter(v -> v.jeton().equals(jeton))
                      .mapToDouble(v -> niveau == 1 ? v.niveau1() : v.niveau2()).findFirst().orElse(Double.NaN);
                    compte[0]++;
                    if (!(Math.abs(dite - portee) < 0.01))
                    {
                        ecarts.add(String.format(Locale.ROOT, "%s %d %s « %s » : fiche %.3f, porté %.3f", build.id(), niveau, sort, jeton, dite, portee));
                    }
                }));
            });
        }
        helper.runAfterDelay(6 + builds.size() * 8L, () -> {
            ArenaBuildLoan.clear(porteur);
            ArenaSessionTests.leave(porteur);
            InterregneMod.LOGGER.info("Fiches comparées à un joueur habillé : {} chiffres, {} écarts", compte[0], ecarts.size());
            helper.assertTrue(compte[0] > 500, "seulement " + compte[0] + " chiffres comparés");
            helper.assertTrue(ecarts.isEmpty(), String.join("\n", ecarts));
            helper.succeed();
        });
    }

    private static ArenaBuildsPayload.Build fiche(final GameTestHelper helper, final ArenaBuild build)
    {
        return ArenaBuildFiches.fiches(helper.getLevel().getServer()).stream().filter(f -> f.id().equals(build.id())).findFirst().orElseThrow();
    }

    /** One blow that reached someone, before armour. */
    private record Touche(int tick, LivingEntity qui, DamageSource source, double brut)
    {
        String type()
        {
            return source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("?");
        }

        /** Neither burning nor bleeding nor poison: the blow of the spell itself. */
        boolean direct()
        {
            return source.getEntity() != null && !type().startsWith("minecraft:on_fire") && !type().startsWith("minecraft:in_fire") && !type().contains("bleed")
              && !type().equals("minecraft:magic");
        }
    }

    /** An effect seen on someone, tick after tick. */
    private static final class Vu
    {
        int cumuls;
        int duree;
        int ticks;
    }

    /** What the world did to one player since the last clean-up. */
    private static final class Suivi
    {
        final Map<String, Vu> effets = new TreeMap<>();
        final Map<String, Double> avant = new HashMap<>();
        final Map<String, double[]> bornes = new HashMap<>();
        double recul;
        /** The strongest push along the ground, whatever its direction. */
        Vec3 poussee = Vec3.ZERO;
        double attire;
        double monte;
        int feu;
        int fige;
        int etourdi;
        double bouclier;
        double rendu;
        int soins;
    }

    private static final class Essais extends Banc
    {
        private static final List<String> ATTRIBUTS = List.of("minecraft:generic.movement_speed", "minecraft:generic.jump_strength", "minecraft:generic.attack_damage",
          "minecraft:generic.attack_speed", "minecraft:generic.armor", "minecraft:generic.max_health", "minecraft:generic.scale", "ranged_weapon:haste", "spell_power:haste",
          "spell_engine:damage_taken", "spell_engine:healing_taken", "spell_engine:evasion_chance", "combat_roll:recharge", "critical_strike:chance");
        private static final String VITESSE = "minecraft:generic.movement_speed";
        private static final String DEGATS = "minecraft:generic.attack_damage";
        private static final Vec3[] COTES = {new Vec3(0, 0, 1), new Vec3(1, 0, 0), new Vec3(0, 0, -1), new Vec3(-1, 0, 0)};
        private static final Vec3 LOIN = new Vec3(30, 0, 0);

        private final ArenaBuild build;
        private final ArenaBuildsPayload.Build fiche;
        private final List<Touche> touches = new ArrayList<>();
        private final Map<ServerPlayer, Suivi> suivis = new LinkedHashMap<>();
        private final List<Mob> mannequins = new ArrayList<>();
        /** Entities by type, and for each the first and last tick it was seen. */
        private final Map<String, Map<Integer, int[]>> entites = new TreeMap<>();
        private final List<String> registre = new ArrayList<>();
        private final List<String> ecarts = new ArrayList<>();
        private final boolean defauts = System.getProperty("interregne.gametests", "").contains("defauts");
        private Vec3 autre = LOIN;
        private boolean libre;
        private boolean reel;

        Essais(final GameTestHelper helper, final ArenaBuild build, final int ecart)
        {
            super(helper, "essai_" + build.id(), ecart);
            this.build = build;
            this.fiche = ArenaBuildEssaisTests.fiche(helper, build);
        }

        // -----------------------------------------------------------------------------------------------------------
        // The run

        @Override
        void partir()
        {
            brancher();
            for (int niveau = 1; niveau <= ArenaBuild.NIVEAU_MAX; niveau++)
            {
                habiller(attaquant, build, niveau, modificateurs(build, niveau));
                for (final String id : build.sorts())
                {
                    sort(new Dite(id, id, niveau));
                }
                final List<String> bonus = new ArrayList<>(build.bonus());
                if (niveau > 1)
                {
                    bonus.add(build.bonusAjoute());
                }
                for (final String id : bonus)
                {
                    final String prete = niveau > 1 ? build.bonusNiveau2().getOrDefault(id, id) : id;
                    final List<String> portes = modificateurs(build, niveau);
                    portes.add(prete);
                    habiller(attaquant, build, niveau, portes);
                    bonus(new Dite(id, prete, niveau));
                }
            }
            faire(() -> {
                if (!ecarts.isEmpty())
                {
                    throw new GameTestAssertException(ecarts.size() + " écarts :\n" + String.join("\n", ecarts));
                }
            });
        }

        @Override
        void ecrire()
        {
            mannequins.forEach(Entity::discard);
            try
            {
                Files.createDirectories(SORTIE);
                Files.write(SORTIE.resolve(build.id() + ".tsv"), registre);
                InterregneMod.LOGGER.info("Essais de {} : {} constats, {} écarts, {} ticks", build.id(), registre.size(), ecarts.size(), horloge);
            }
            catch (final IOException e)
            {
                throw new UncheckedIOException(e);
            }
        }

        /** A spell or a bonus as its sheet says it at one level; the verdicts go to the register. */
        private final class Dite
        {
            final String id;
            /** The passive really lent: at level 2, the stronger copy. */
            final String prete;
            final int niveau;

            Dite(final String id, final String prete, final int niveau)
            {
                this.id = id;
                this.prete = prete;
                this.niveau = niveau;
            }

            double v(final String jeton)
            {
                return fiche.entrees().stream().filter(e -> e.sort().equals(id)).flatMap(e -> e.valeurs().stream()).filter(v -> v.jeton().equals(jeton))
                  .mapToDouble(v -> niveau == 1 ? v.niveau1() : v.niveau2()).findFirst()
                  .orElseThrow(() -> new GameTestAssertException(build.id() + " " + id + " : la fiche ne dit pas « " + jeton + " »"));
            }

            void note(final String quoi, final String attendu, final String mesure, final boolean bon)
            {
                registre.add(String.join("\t", build.id(), String.valueOf(niveau), id, quoi, attendu, mesure, bon ? "conforme" : "ECART"));
                if (!bon)
                {
                    ecarts.add(niveau + " " + id + " : " + quoi + ", attendu " + attendu + ", mesuré " + mesure);
                }
            }

            /** What no sheet promises, written down without a verdict. */
            void constat(final String quoi, final String mesure)
            {
                registre.add(String.join("\t", build.id(), String.valueOf(niveau), id, quoi, "", mesure, "constat"));
            }

            void egal(final String quoi, final double attendu, final double mesure, final double marge)
            {
                note(quoi, dire(attendu), dire(mesure), Math.abs(attendu - mesure) <= marge);
            }

            void egal(final String quoi, final double attendu, final double mesure)
            {
                egal(quoi, attendu, mesure, 0.02 + Math.abs(attendu) * 0.015);
            }

            /** In seconds on the sheet, seen in ticks: the first and the last are not always counted. */
            void duree(final String quoi, final double secondes, final double ticks)
            {
                egal(quoi + " (s)", secondes, ticks / 20, 0.2);
            }

            void vrai(final String quoi, final boolean bon, final Object mesure)
            {
                note(quoi, "oui", String.valueOf(mesure), bon);
            }

            /** Four standard deviations: one false alarm in fifteen thousand. */
            void chance(final String quoi, final double pourcent, final int essais, final int reussis)
            {
                final double p = pourcent / 100;
                note(quoi + " (%)", dire(pourcent), dire(100.0 * reussis / essais) + " (" + reussis + " sur " + essais + ")",
                  reussis > 0 && Math.abs((double) reussis / essais - p) <= 4 * Math.sqrt(p * (1 - p) / essais) + 1.0 / essais);
            }
        }

        private static String dire(final double v)
        {
            return String.format(Locale.ROOT, "%.2f", v);
        }

        // -----------------------------------------------------------------------------------------------------------
        // What is seen

        @Override
        void observer()
        {
            if (level.getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION))
            {
                level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, server);
            }
            for (final ServerPlayer joueur : List.of(attaquant, cible, porteur))
            {
                final Suivi s = suivis.computeIfAbsent(joueur, j -> new Suivi());
                for (final MobEffectInstance effet : joueur.getActiveEffects())
                {
                    final Vu vu = s.effets.computeIfAbsent(effet.getEffect().getRegisteredName(), n -> new Vu());
                    vu.cumuls = Math.max(vu.cumuls, effet.getAmplifier() + 1);
                    vu.duree = Math.max(vu.duree, effet.getDuration());
                    vu.ticks++;
                }
                for (final String attribut : ATTRIBUTS)
                {
                    final double v = valeur(joueur, attribut);
                    final double[] bornes = s.bornes.computeIfAbsent(attribut, a -> new double[] {v, v});
                    bornes[0] = Math.min(bornes[0], v);
                    bornes[1] = Math.max(bornes[1], v);
                }
                s.feu = Math.max(s.feu, joueur.getRemainingFireTicks());
                final EntityActionsAllowed permis = ((EntityActionsAllowed.ControlledEntity) joueur).actionImpairing();
                s.fige += !permis.canMove() || valeur(joueur, VITESSE) <= 1e-6 ? 1 : 0;
                s.etourdi += !permis.players().canAttack() && !permis.players().canCastSpell() && !permis.canMove() ? 1 : 0;
                s.bouclier = Math.max(s.bouclier, joueur.getAbsorptionAmount());
            }
            for (final Entity entite : level.getEntitiesOfClass(Entity.class, new AABB(centre, centre).inflate(60), e -> !(e instanceof Player) && !mannequins.contains(e)))
            {
                entites.computeIfAbsent(BuiltInRegistries.ENTITY_TYPE.getKey(entite.getType()).toString(), n -> new TreeMap<>())
                  .computeIfAbsent(entite.getId(), i -> new int[] {horloge, horloge})[1] = horloge;
            }
        }

        /** Where each player is thrown, read before they are put back in their place. */
        private void pousses()
        {
            for (final ServerPlayer joueur : List.of(attaquant, cible, porteur))
            {
                final Suivi s = suivis.computeIfAbsent(joueur, j -> new Suivi());
                final Vec3 pousse = joueur.getDeltaMovement();
                final Vec3 vers = new Vec3(joueur.getX() - centre.x, 0, joueur.getZ() - centre.z).normalize();
                s.recul = Math.max(s.recul, pousse.dot(vers));
                s.poussee = pousse.horizontalDistance() > s.poussee.horizontalDistance() ? pousse : s.poussee;
                s.attire = Math.max(s.attire, -pousse.dot(vers));
                s.monte = Math.max(s.monte, pousse.y);
            }
        }

        @Override
        void blessure(final LivingDamageEvent.Pre event)
        {
            if (!suivi(event.getEntity()))
            {
                return;
            }
            final float passe = arrive - event.getContainer().getReduction(DamageContainer.Reduction.INVULNERABILITY) - event.getContainer().getBlockedDamage();
            if (passe > 0.001)
            {
                touches.add(new Touche(t, event.getEntity(), event.getSource(), passe));
            }
            if (reel)
            {
                return;
            }
            super.blessure(event);
        }

        @Override
        void soin(final LivingHealEvent event)
        {
            if (suivi(event.getEntity()) && event.getEntity() instanceof ServerPlayer joueur)
            {
                final Suivi s = suivis.computeIfAbsent(joueur, j -> new Suivi());
                s.rendu += event.getAmount();
                s.soins++;
            }
            super.soin(event);
        }

        @Override
        boolean suivi(final Entity entity)
        {
            return super.suivi(entity) || mannequins != null && entity instanceof Mob && mannequins.contains(entity);
        }

        @Override
        int repos()
        {
            return 25;
        }

        @Override
        void nettoyer()
        {
            final List<Mob> gardes = List.copyOf(mannequins);
            mannequins.clear();
            super.nettoyer();
            gardes.forEach(Entity::discard);
            touches.clear();
            entites.clear();
            suivis.clear();
            for (final ServerPlayer joueur : List.of(attaquant, cible, porteur))
            {
                final Suivi s = new Suivi();
                ATTRIBUTS.forEach(a -> s.avant.put(a, valeur(joueur, a)));
                suivis.put(joueur, s);
            }
        }

        @Override
        void placer()
        {
            pousses();
            if (libre)
            {
                attaquant.getFoodData().setFoodLevel(20);
            }
            else
            {
                poser(attaquant, 0, 0, 0);
            }
            poser(visee, 0, distance, 180);
            poser(visee == cible ? porteur : cible, autre.x, autre.z, 180);
        }

        private Suivi de(final ServerPlayer joueur)
        {
            return suivis.get(joueur);
        }

        private Vu vu(final ServerPlayer joueur, final String effet)
        {
            return de(joueur).effets.getOrDefault(effet, new Vu());
        }

        /** How much an attribute changed at most, in percent of what it was. */
        private double plus(final ServerPlayer joueur, final String attribut)
        {
            return 100 * (de(joueur).bornes.get(attribut)[1] / de(joueur).avant.get(attribut) - 1);
        }

        private double moins(final ServerPlayer joueur, final String attribut)
        {
            // Someone just thawed is still a little slow when the try starts
            return 100 * (1 - de(joueur).bornes.get(attribut)[0] / Math.max(de(joueur).avant.get(attribut), de(joueur).bornes.get(attribut)[1]));
        }

        private List<Double> coups(final LivingEntity qui)
        {
            return touches.stream().filter(c -> c.qui() == qui && c.direct()).map(Touche::brut).toList();
        }

        private double somme(final LivingEntity qui)
        {
            return coups(qui).stream().mapToDouble(d -> d).sum();
        }

        private double premier(final LivingEntity qui)
        {
            return coups(qui).isEmpty() ? 0 : coups(qui).getFirst();
        }

        private double fort(final LivingEntity qui)
        {
            return coups(qui).stream().mapToDouble(d -> d).max().orElse(0);
        }

        private int nombre(final String type)
        {
            return entites.getOrDefault(type, Map.of()).size();
        }

        /** How long the one that stayed the longest was there. */
        private int vie(final String type)
        {
            return entites.getOrDefault(type, Map.of()).values().stream().mapToInt(v -> v[1] - v[0]).max().orElse(0);
        }

        // -----------------------------------------------------------------------------------------------------------
        // How a try goes

        /** Nothing left of the last one; then this setting. */
        private void debut(final double loin, final Runnable avant)
        {
            faire(() -> {
                visee = cible;
                distance = loin;
                autre = LOIN;
                libre = false;
                reel = false;
                allie(false);
                // Nobody has hit anybody yet: the summons look at that
                for (final ServerPlayer joueur : List.of(attaquant, cible, porteur))
                {
                    joueur.setLastHurtMob(null);
                    joueur.setLastHurtByMob(null);
                }
                nettoyer();
                avant.run();
                placer();
            });
            attendre(2);
            faire(() -> {
                final List<Mob> gardes = List.copyOf(mannequins);
                mannequins.clear();
                // Measured again once everyone is in place, the stand-ins kept
                final Map<ServerPlayer, Suivi> neufs = new LinkedHashMap<>();
                for (final ServerPlayer joueur : List.of(attaquant, cible, porteur))
                {
                    final Suivi s = new Suivi();
                    ATTRIBUTS.forEach(a -> s.avant.put(a, valeur(joueur, a)));
                    neufs.put(joueur, s);
                }
                suivis.putAll(neufs);
                touches.clear();
                mannequins.addAll(gardes);
            });
        }

        private void debut(final double loin)
        {
            debut(loin, () -> { });
        }

        /** The third player on the caster's side, or back on the other one. */
        private void allie(final boolean oui)
        {
            final PlayerTeam equipe = server.getScoreboard().getPlayerTeam(equipes + (oui ? "_a" : "_b"));
            server.getScoreboard().addPlayerToTeam(porteur.getScoreboardName(), equipe);
        }

        /** An enemy who does nothing, for the spells that need a crowd. */
        private Mob mannequin(final double x, final double z)
        {
            final Mob mob = EntityType.VINDICATOR.create(level);
            mob.setNoAi(true);
            mob.setSilent(true);
            mob.setPersistenceRequired();
            mob.moveTo(centre.x + x, centre.y, centre.z + z, 180, 0);
            mannequins.add(mob);
            level.addFreshEntity(mob);
            return mob;
        }

        private Lance lancer(final String id)
        {
            return lancer(id, 1);
        }

        private Lance lancer(final String id, final double relache)
        {
            final Lance lance = new Lance();
            lance.relache = relache;
            // The strikes of a melee spell fall every four ticks after it
            etapes.add(t -> incanter(id, lance, t) && t > lance.fin + 1 + 4 * lance.frappes.size());
            return lance;
        }

        /** Until nothing of the spell is left, at least that many ticks. */
        private void finir(final int auMoins)
        {
            final Lance repos = new Lance();
            etapes.add(t -> {
                final boolean reste = List.of(attaquant, cible, porteur).stream().anyMatch(j -> !j.getActiveEffects().isEmpty() || j.isOnFire());
                final boolean choses = entites.values().stream().flatMap(m -> m.values().stream()).anyMatch(v -> v[1] >= horloge - 1);
                if (reste || choses)
                {
                    repos.fin = t;
                }
                return t >= auMoins && t > repos.fin + 15 || t >= 1100;
            });
        }

        private void recharger()
        {
            final SpellCaster.Player lanceur = (SpellCaster.Player) attaquant;
            lanceur.getCooldownManager().spellsOnCooldown().stream().toList().forEach(lanceur.getCooldownManager()::reset);
        }

        private boolean recharge(final String id)
        {
            return ((SpellCaster.Player) attaquant).getCooldownManager().isCoolingDown(sort(id));
        }

        private void enRecharge(final String id)
        {
            ((SpellCaster.Player) attaquant).getCooldownManager().set(sort(id), 400);
        }

        private void oublierEffets(final ServerPlayer joueur)
        {
            List.copyOf(joueur.getActiveEffects()).forEach(effet -> joueur.removeEffect(effet.getEffect()));
            joueur.setAbsorptionAmount(0);
        }

        private static Holder<MobEffect> effet(final String id)
        {
            return BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(id)).orElseThrow(() -> new GameTestAssertException("effet absent : " + id));
        }

        private DamageSource coup(final LivingEntity par)
        {
            return par instanceof Player joueur ? level.damageSources().playerAttack(joueur) : level.damageSources().mobAttack(par);
        }

        private void blesser(final ServerPlayer qui, final LivingEntity par, final float combien)
        {
            qui.invulnerableTime = 0;
            qui.hurt(coup(par), combien);
        }

        private void fleche(final ServerPlayer par, final ServerPlayer vers)
        {
            final Arrow fleche = new Arrow(level, par, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
            final Vec3 d = vers.getEyePosition().subtract(par.getEyePosition());
            fleche.shoot(d.x, d.y, d.z, 2.5F, 0);
            level.addFreshEntity(fleche);
            vers.invulnerableTime = 0;
        }

        /** {@code n} tries of something that only happens sometimes, each on players left as new; then the count against the odds. */
        private void tirages(final Dite d, final String quoi, final double pourcent, final int n, final Runnable geste, final BooleanSupplier reussi)
        {
            final int[] reussis = new int[1];
            etapes.add(t -> {
                if (t % 3 == 0)
                {
                    recharger();
                    oublierEffets(attaquant);
                    oublierEffets(cible);
                    touches.clear();
                    attaquant.invulnerableTime = 0;
                    geste.run();
                }
                else if (t % 3 == 2 && reussi.getAsBoolean())
                {
                    reussis[0]++;
                }
                return t >= 3 * n - 1;
            });
            faire(() -> d.chance(quoi, pourcent, n, reussis[0]));
        }

        /** The same thing again until it happens. */
        private void jusqua(final Dite d, final String quoi, final int pas, final int fois, final IntConsumer geste, final BooleanSupplier arrive)
        {
            final boolean[] vu = new boolean[1];
            etapes.add(t -> {
                if (arrive.getAsBoolean())
                {
                    vu[0] = true;
                    return true;
                }
                geste.accept(t % pas);
                return t >= pas * fois;
            });
            faire(() -> {
                if (!vu[0])
                {
                    d.vrai(quoi, false, "jamais en " + fois + " fois");
                }
            });
        }

        private void roulade()
        {
            SpellTriggers.onRoll(attaquant);
        }

        /** What a blow of this spell tells the bonuses. */
        private void touche(final String id, final boolean critique)
        {
            final Holder<Spell> sort = sort(id);
            final Spell.Impact impact = sort.value().impacts.stream().filter(i -> i.action.type == Spell.Impact.Action.Type.DAMAGE).findFirst().orElseThrow();
            SpellTriggers.onSpellImpactSpecific(attaquant, cible, sort, impact, critique, Spell.Trigger.Stage.POST);
        }

        private void soigne(final String id, final ServerPlayer qui)
        {
            final Holder<Spell> sort = sort(id);
            final Spell.Impact impact = sort.value().impacts.stream().filter(i -> i.action.type == Spell.Impact.Action.Type.HEAL).findFirst().orElseThrow();
            SpellTriggers.onSpellImpactSpecific(attaquant, qui, sort, impact, false, Spell.Trigger.Stage.POST);
        }

        private void lancement(final String id)
        {
            // As the engine says it: a spell cast on oneself has no target, and what it triggers goes to the caster
            SpellTriggers.onSpellCast(attaquant, sort(id), sort(id).value().target.type == Spell.Target.Type.CASTER ? List.of() : List.of(cible));
        }

        private boolean porte(final ServerPlayer qui, final String id)
        {
            return qui.hasEffect(effet(id));
        }

        /** The attribute that decides of critical hits, forced: the odds of a critical are not what is tried here. */
        private void critiques(final boolean oui)
        {
            for (final String id : List.of("critical_strike:chance", "spell_power:critical_chance"))
            {
                instance(attaquant, id).removeModifier(SANS_HASARD);
            }
            final ResourceLocation sur = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "essai_critique");
            for (final String id : List.of("critical_strike:chance", "spell_power:critical_chance"))
            {
                instance(attaquant, id).removeModifier(sur);
                if (oui)
                {
                    instance(attaquant, id).addTransientModifier(new AttributeModifier(sur, 1000, AttributeModifier.Operation.ADD_VALUE));
                }
            }
            if (!oui)
            {
                sansHasard(attaquant);
            }
        }

        /** What a critical hit of this spell multiplies its blow by. */
        private double critique(final String attribut)
        {
            return valeur(attaquant, attribut) / 100;
        }

        private static double secondes(final Dite d)
        {
            return d.v("canalisation");
        }

        /** A spell that hurts one still target once. */
        private void simple(final Dite d, final double loin, final String jeton, final Runnable suite)
        {
            debut(loin);
            lancer(d.id);
            finir(40);
            faire(() -> {
                d.egal("dégâts", d.v(jeton), premier(cible));
                suite.run();
            });
        }

        // -----------------------------------------------------------------------------------------------------------
        // The spells

        private void sort(final Dite d)
        {
            final boolean deux = d.niveau == 2;
            switch (d.id)
            {
                case "wizards:arcane_blast" ->
                {
                    debut(4.5);
                    for (int i = 0; i < 5; i++)
                    {
                        faire(this::recharger);
                        lancer(d.id);
                    }
                    faire(() -> {
                        final List<Double> c = coups(cible);
                        d.egal("dégâts", d.v("d:0"), premier(cible));
                        d.egal("charges au plus", d.v("cumuls:1"), vu(attaquant, "wizards:arcane_charge").cumuls);
                        d.egal("dégâts en plus par charge (%)", d.v("effet:1|%"), c.size() < 2 ? 0 : 100 * (c.get(1) / c.get(0) - 1));
                        d.egal("dégâts avec toutes les charges", d.v("d:0") * (1 + d.v("cumuls:1") * d.v("effet:1|%") / 100), fort(cible));
                    });
                }
                case "wizards:arcane_missile" -> missiles(d, deux);
                case "wizards:arcane_barrage" ->
                {
                    debut(8);
                    lancer(d.id);
                    finir(60);
                    faire(() -> {
                        d.egal("émetteurs", d.v("invocations"), nombre("wizards:arcane_emitter"));
                        d.egal("durée des émetteurs (s)", d.v("temps:0|s"), vie("wizards:arcane_emitter") / 20.0, 1.6);
                        d.egal("dégâts par tir, sur la cible visée", d.v("d:invoc"), coups(cible).isEmpty() ? 0 : coups(cible).stream().sorted().toList().get(coups(cible).size() / 2));
                        d.constat("tirs reçus par une cible visée, jamais touchée avant", coups(cible).size() + " : " + coupsDits(cible));
                    });
                    // The last enemy hit is another one, off the line of sight
                    debut(8, () -> autre = new Vec3(8, 0, 0));
                    lancer(d.id);
                    faire(() -> attaquant.setLastHurtMob(porteur));
                    attendre(5);
                    faire(() -> attaquant.attack(porteur));
                    finir(60);
                    faire(() -> d.vrai("les émetteurs visent ensuite l'ennemi que tu frappes", coups(porteur).size() > 5,
                      coups(porteur).size() + " coups sur lui, " + coups(cible).size() + " sur la cible visée"));
                }
                case "wizards:arcane_evocation" ->
                {
                    debut(4.5);
                    lancer(d.id);
                    final double[] coupe = new double[1];
                    faire(() -> {
                        d.egal("charges", d.v("cumuls:0"), vu(attaquant, "wizards:arcane_evocation").cumuls);
                        touches.clear();
                        blesser(attaquant, cible, 10);
                        coupe[0] = premier(attaquant);
                    });
                    finir(20);
                    faire(() -> {
                        final double n = d.v("cumuls:0");
                        d.egal("durée (s)", d.v("temps:0|s"), vu(attaquant, "wizards:arcane_evocation").duree / 20.0, 0.2);
                        d.egal("dégâts subis en plus (%)", n * d.v("effet:0:damage_taken|%"), (coupe[0] / 10 - 1) * 100, 1);
                        d.egal("vitesse d'incantation en plus (%)", n * d.v("effet:0:haste|%"), part("wizards:arcane_evocation", "spell_power:haste", (int) n), 0.1);
                        d.egal("chance de critique en plus (%)", n * d.v("effet:0:critical_chance|%"), sommeEffet("wizards:arcane_evocation", "spell_power:critical_chance", (int) n), 0.1);
                        immobile(d);
                    });
                }
                case "wizards:arcane_explosion" ->
                {
                    debut(3, () -> autre = new Vec3(0, 0, -4));
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts", d.v("d:0"), premier(cible));
                        d.egal("dégâts à un ennemi derrière soi", d.v("d:0"), premier(porteur));
                        d.vrai("repousse", de(cible).recul > 0.1, dire(de(cible).recul));
                    });
                    if (deux)
                    {
                        debut(3);
                        tirages(d, "recharge aussitôt", d.v("chance:m|%"), 250, () -> {
                            enRecharge(d.id);
                            touche(d.id, false);
                        }, () -> !recharge(d.id));
                        // Never twice in its own cooldown
                        final int[] fois = new int[1];
                        faire(this::recharger);
                        etapes.add(t -> {
                            enRecharge(d.id);
                            touche(d.id, false);
                            fois[0] += recharge(d.id) ? 0 : 1;
                            // Its inner limit is as long as the spell's own cooldown: « jamais d'affilée »
                            return t >= 20 * (int) d.v("recharge") - 10;
                        });
                        faire(() -> d.egal("recharges pendant " + (int) d.v("recharge") + " s de coups sans arrêt", 1, fois[0]));
                    }
                }
                case "wizards:arcane_beam" ->
                {
                    debut(8, () -> attaquant.addEffect(new MobEffectInstance(effet("wizards:arcane_charge"), 200, 2)));
                    lancer(d.id);
                    faire(() -> d.vrai("consomme les charges arcaniques", !porte(attaquant, "wizards:arcane_charge"), porte(attaquant, "wizards:arcane_charge") ? "encore là" : "plus aucune"));
                    debut(8);
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts par seconde", d.v("d:0"), somme(cible) / secondes(d));
                        if (deux)
                        {
                            final double n = d.v("cumuls:m.0");
                            d.egal("charges de vitesse", n, vu(attaquant, "skill_tree_rpgs:arcane_speed").cumuls);
                            d.egal("vitesse en plus (%)", n * d.v("effet:m.0:movement_speed|%"), plus(attaquant, VITESSE), 1);
                            d.egal("saut en plus (%)", n * d.v("effet:m.0:movement_speed|%"), plus(attaquant, "minecraft:generic.jump_strength"), 1);
                            d.duree("durée de la vitesse", d.v("temps:m.0|s"), vu(attaquant, "skill_tree_rpgs:arcane_speed").duree);
                        }
                    });
                }
                case "wizards:arcane_blink" ->
                {
                    debut(30, () -> libre = true);
                    lancer(d.id);
                    faire(() -> {
                        d.egal("blocs parcourus", d.v("saut"), attaquant.getZ() - centre.z, 1);
                        d.egal("recharge (s)", d.v("recharge"), ((SpellCaster.Player) attaquant).getCooldownManager().getCooldownDuration(sort(d.id)) / 20.0, 0.15);
                    });
                }
                case "wizards:fire_blast" ->
                {
                    debut(6, () -> autre = new Vec3(1.8, 0, 6));
                    lancer(d.id);
                    finir(40);
                    faire(() -> {
                        d.egal("dégâts au centre", d.v("d:0"), premier(cible));
                        d.vrai("moins au bord", premier(porteur) > 0 && premier(porteur) < d.v("d:0") - 0.5, dire(premier(porteur)));
                    });
                    debut(6, () -> autre = new Vec3(d.v("rayon") + 1.2, 0, 6));
                    lancer(d.id);
                    finir(40);
                    faire(() -> d.vrai("rien hors du rayon", coups(porteur).isEmpty(), coups(porteur)));
                }
                case "wizards:fire_slash" ->
                {
                    debut(4, () -> autre = new Vec3(0, 0, 7));
                    lancer(d.id);
                    final int[] reste = new int[1];
                    faire(() -> reste[0] = ((SpellCaster.Player) attaquant).getCooldownManager().getCooldownDuration(sort(d.id)));
                    attendre(30);
                    final double[] apres = new double[1];
                    faire(() -> apres[0] = ((SpellCaster.Player) attaquant).getCooldownManager().getCooldownProgress(sort(d.id), 0));
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts à pleine charge", d.v("d:0"), premier(cible));
                        d.egal("traverse : dégâts au deuxième", d.v("d:0"), premier(porteur));
                        d.duree("enflamme", d.v("temps:1|s"), de(cible).feu);
                    });
                    demiCharge(d, 4, true);
                    if (deux)
                    {
                        // Two hits, two seconds less: compared with the same cast that hits nobody
                        final int[] avec = new int[1];
                        final int[] sans = new int[1];
                        debut(4, () -> autre = new Vec3(0, 0, 7));
                        recharges(d, avec);
                        debut(30);
                        faire(() -> distance = -30);
                        recharges(d, sans);
                        faire(() -> d.egal("recharge en moins par ennemi touché (s)", d.v("reduction:m.0|s"), (sans[0] - avec[0]) / 40.0, 0.1));
                    }
                }
                case "wizards:fire_meteor" ->
                {
                    debut(6);
                    lancer(d.id);
                    finir(40);
                    faire(() -> {
                        d.egal("météores", d.v("tirs"), nombre("spell_engine:spell_projectile"));
                        d.egal("coups reçus par la cible", d.v("tirs"), coups(cible).size());
                        d.vrai("au plus les dégâts du centre, le premier presque tous", fort(cible) <= d.v("d:0") + 0.1 && premier(cible) >= 0.9 * d.v("d:0"), coupsDits(cible));
                    });
                }
                case "wizards:fire_hydra" -> invocations(d, "wizards:fire_hydra", "têtes", "dégâts par boule de feu");
                case "wizards:fire_breath" ->
                {
                    debut(1.3);
                    lancer(d.id);
                    finir(20);
                    final double[] pres = new double[1];
                    faire(() -> {
                        pres[0] = somme(cible) / secondes(d);
                        d.egal("dégâts par seconde de près", d.v("d:0"), pres[0], 0.04 * d.v("d:0"));
                        d.vrai("enflamme", de(cible).feu > 0, de(cible).feu + " ticks");
                    });
                    debut(d.v("portee") - 1);
                    lancer(d.id);
                    finir(20);
                    faire(() -> d.vrai("touche encore à " + dire(d.v("portee") - 1) + " blocs, moins fort", somme(cible) > 0 && somme(cible) / secondes(d) < pres[0] * 0.8,
                      dire(somme(cible) / secondes(d)) + " par seconde"));
                }
                case "wizards:fire_storm" ->
                {
                    debut(2, () -> autre = new Vec3(0, 0, -3));
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts par seconde", d.v("d:0"), somme(cible) / secondes(d));
                        d.egal("dégâts par seconde derrière soi", d.v("d:0"), somme(porteur) / secondes(d));
                        d.vrai("enflamme", de(cible).feu > 0, de(cible).feu + " ticks");
                        immobile(d);
                        if (deux)
                        {
                            d.vrai("attire", de(cible).attire > 0.05, dire(de(cible).attire));
                            d.vrai("ralentit", moins(cible, VITESSE) > 10, dire(moins(cible, VITESSE)) + " %");
                        }
                    });
                }
                case "wizards:fire_wall" ->
                {
                    debut(2);
                    lancer(d.id);
                    finir(40);
                    faire(() -> {
                        d.egal("colonnes", d.v("pieces"), nombre("spell_engine:spell_area_effect") + nombre("spell_engine:spell_cloud"));
                        d.egal("dégâts à chaque brûlure", d.v("d:0"), premier(cible));
                        d.vrai("enflamme", de(cible).feu > 0, de(cible).feu + " ticks");
                        d.egal("durée du mur (s)", d.v("temps:nuage|s"), (touches.stream().filter(Touche::direct).mapToInt(Touche::tick).max().orElse(0)
                          - touches.stream().filter(Touche::direct).mapToInt(Touche::tick).min().orElse(0)) / 20.0, 0.8);
                    });
                }
                case "wizards:frostbolt" ->
                {
                    final Mob[] autres = new Mob[2];
                    debut(6, () -> {
                        autres[0] = mannequin(3, 7);
                        autres[1] = mannequin(-1, 9);
                    });
                    lancer(d.id);
                    finir(60);
                    faire(() -> {
                        d.egal("dégâts", d.v("d:0"), premier(cible));
                        d.egal("rebonds", d.v("rebonds"), coups(autres[0]).size() + coups(autres[1]).size());
                        d.egal("ralentit de (%)", d.v("effet:1:movement_speed|%"), moins(cible, VITESSE), 0.5);
                        d.duree("ralentit pendant", d.v("temps:1|s"), vu(cible, "wizards:frost_slowness").duree);
                    });
                    debut(6);
                    lancer(d.id);
                    faire(this::recharger);
                    lancer(d.id);
                    faire(this::recharger);
                    lancer(d.id);
                    attendre(10);
                    faire(() -> d.constat("ralentissement après trois coups (%)", dire(moins(cible, VITESSE))));
                }
                case "wizards:frost_nova" ->
                {
                    debut(3, () -> autre = new Vec3(0, 0, -3));
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts", d.v("d:0"), premier(cible));
                        d.egal("dégâts derrière soi", d.v("d:0"), premier(porteur));
                        gele(d, deux ? null : cible, d.v("temps:1|s"));
                        if (deux)
                        {
                            // Each burst spares the one it comes from: two enemies side by side hit one another
                            d.constat("explosions reçues, ennemis de part et d'autre", coupsDits(cible));
                        }
                    });
                    critiqueGele(d, 3);
                    if (deux)
                    {
                        debut(3, () -> autre = new Vec3(1, 0, 3));
                        lancer(d.id);
                        finir(20);
                        faire(() -> {
                            d.constat("coups sur un ennemi et son voisin", coupsDits(cible) + " et " + coupsDits(porteur));
                            final double c = critique("spell_power:critical_damage");
                            d.vrai("chaque ennemi touché explose", coups(cible).size() >= 2 && coups(cible).stream().skip(1).allMatch(x -> x <= d.v("d:m.0") * c + 0.1), coupsDits(cible));
                        });
                    }
                }
                case "wizards:frost_shield" ->
                {
                    debut(6);
                    lancer(d.id);
                    final List<String> passes = new ArrayList<>();
                    etapes.add(t -> {
                        attaquant.invulnerableTime = 0;
                        if (t == 0)
                        {
                            attaquant.hurt(coup(cible), 5);
                        }
                        else if (t == 2)
                        {
                            fleche(cible, attaquant);
                        }
                        else if (t == 12)
                        {
                            attaquant.hurt(level.damageSources().onFire(), 5);
                        }
                        return t > 14;
                    });
                    faire(() -> {
                        touches.stream().filter(c -> c.qui() == attaquant).forEach(c -> passes.add(c.type()));
                        d.vrai("bloque un coup, une flèche et le feu", passes.isEmpty(), passes.isEmpty() ? "aucun ne passe" : passes);
                        attaquant.hurt(SpellDamageSource.create(SpellSchools.ARCANE, cible), 5);
                        d.constat("un sort direct", touches.stream().anyMatch(c -> c.qui() == attaquant) ? "passe" : "bloqué");
                    });
                    finir(20);
                    faire(() -> {
                        d.duree("durée", d.v("temps:0|s"), vu(attaquant, "wizards:frost_shield").duree);
                        d.egal("ralenti de (%)", d.v("effet:0:movement_speed|%"), moins(attaquant, VITESSE), 0.5);
                        touches.clear();
                        blesser(attaquant, cible, 5);
                        d.vrai("plus rien ensuite : le coup passe", !coups(attaquant).isEmpty(), coupsDits(attaquant));
                    });
                }
                case "wizards:frost_blizzard" ->
                {
                    debut(8);
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.vrai("chaque éclat au plus les dégâts du centre", fort(cible) <= d.v("d:0:tir") + 0.05 && fort(cible) > 0.75 * d.v("d:0:tir"),
                          dire(fort(cible)) + " au plus sur " + coups(cible).size() + " éclats, centre " + dire(d.v("d:0:tir")));
                        d.constat("ralentit de (%)", dire(moins(cible, VITESSE)) + ", " + vu(cible, "wizards:frost_slowness").cumuls + " cumuls");
                        d.duree("ralentit pendant", d.v("temps:1|s"), vu(cible, "wizards:frost_slowness").duree);
                    });
                }
                case "wizards:frost_spikes" ->
                {
                    debut(4.5);
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts", d.v("d:0"), premier(cible));
                        gele(d, cible, d.v("temps:1|s"));
                    });
                    for (double loin = 1; loin <= 8; loin += 0.5)
                    {
                        final double x = loin;
                        debut(loin);
                        lancer(d.id);
                        attendre(25);
                        faire(() -> d.constat("pics reçus à " + x + " blocs", coupsDits(cible) + (porte(cible, "wizards:frozen") ? ", reste gelé" : ", plus gelé")));
                    }
                    debut(d.v("allonge"));
                    lancer(d.id);
                    attendre(25);
                    faire(() -> d.vrai("touche à " + dire(d.v("allonge")) + " blocs", !coups(cible).isEmpty(), coupsDits(cible)));
                    debut(d.v("allonge") + 1.6);
                    lancer(d.id);
                    attendre(25);
                    faire(() -> d.vrai("rien plus loin", coups(cible).isEmpty(), coupsDits(cible)));
                    critiqueGele(d, 4.5);
                }
                case "wizards:frost_lance" ->
                {
                    debut(4, () -> autre = new Vec3(0, 0, 8));
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts à pleine charge", d.v("d:0"), premier(cible));
                        d.vrai("traverse : touche le deuxième", !coups(porteur).isEmpty(), coupsDits(porteur));
                        d.egal("ralentit de (%)", d.v("effet:1:movement_speed|%"), moins(cible, VITESSE), 0.5);
                        d.constat("vitesse de la cible", dire(1000 * de(cible).avant.get(VITESSE)) + " puis " + dire(1000 * de(cible).bornes.get(VITESSE)[0]) + " à " + dire(1000 * de(cible).bornes.get(VITESSE)[1]) + " millièmes, " + de(cible).effets.keySet());
                        d.duree("ralentit pendant", d.v("temps:1|s"), vu(cible, "wizards:frost_slowness").duree);
                    });
                    demiCharge(d, 4, true);
                    if (deux)
                    {
                        debut(6, () -> autre = new Vec3(1.8, 0, 6));
                        lancer(d.id);
                        finir(20);
                        faire(() -> d.vrai("explose : touche aussi à moins de " + dire(d.v("rayon:m")) + " blocs", !coups(porteur).isEmpty(), coupsDits(porteur)));
                    }
                }
                case "wizards:frost_elemental" ->
                {
                    debut(7);
                    lancer(d.id);
                    attendre(120);
                    engager(d);
                    finir(60);
                    faire(() -> {
                        d.egal("élémentaires", d.v("invocations"), nombre("wizards:frost_elemental"));
                        d.egal("durée (s)", d.v("temps:0|s"), vie("wizards:frost_elemental") / 20.0, 2.6);
                        d.vrai("éclats à la valeur dite", coups(cible).stream().anyMatch(c -> Math.abs(c - d.v("d:invoc")) < 0.05), coupsDits(cible) + ", attendu " + dire(d.v("d:invoc")));
                        d.constat("gèle la cible restée où elle était, en 30 s", vu(cible, "wizards:frozen").ticks + " ticks gelé");
                    });
                    // Someone who stands against it
                    final Mob[] monstre = new Mob[1];
                    debut(1, () -> {
                        autre = new Vec3(2, 0, 0.5);
                        monstre[0] = mannequin(-2, 0.5);
                    });
                    lancer(d.id);
                    attendre(30);
                    final boolean[] gele = new boolean[3];
                    etapes.add(t -> {
                        gele[0] |= porte(cible, "wizards:frozen");
                        gele[1] |= porte(porteur, "wizards:frozen");
                        gele[2] |= monstre[0].hasEffect(effet("wizards:frozen"));
                        monstre[0].setHealth(monstre[0].getMaxHealth());
                        return t > 400;
                    });
                    faire(() -> d.vrai("frappe de près", touches.stream().anyMatch(c -> c.type().equals("minecraft:mob_attack")), touches.stream().map(Touche::type).distinct().toList()));
                    faire(() -> d.constat("gèle qui est contre lui, en 20 s", "joueurs : " + (gele[0] || gele[1]) + ", monstre : " + gele[2]));
                    faire(() -> level.getEntitiesOfClass(Entity.class, new AABB(centre, centre).inflate(48), e -> !(e instanceof Player)).forEach(Entity::discard));
                }
                case "archers:power_shot" ->
                {
                    debut(8);
                    lancer(d.id);
                    faire(() -> d.egal("flèches chargées", d.v("cumuls:reserve"), vu(attaquant, "archers:hunters_mark_stash").cumuls));
                    final int fleches = (int) d.v("cumuls:reserve");
                    final int[] marques = new int[1];
                    tirer(fleches - 1, 36);
                    faire(() -> d.vrai("il reste une flèche chargée", porte(attaquant, "archers:hunters_mark_stash"), porte(attaquant, "archers:hunters_mark_stash")));
                    tirer(1, 36);
                    faire(() -> {
                        d.vrai("plus aucune ensuite", !porte(attaquant, "archers:hunters_mark_stash"), !porte(attaquant, "archers:hunters_mark_stash"));
                        d.duree("durée des marques", d.v("temps:0|s"), vu(cible, "archers:hunters_mark").duree);
                        d.egal("marques", d.v("cumuls:0"), vu(cible, "archers:hunters_mark").cumuls);
                        marques[0] = cible.hasEffect(effet("archers:hunters_mark")) ? cible.getEffect(effet("archers:hunters_mark")).getAmplifier() + 1 : 0;
                        touches.clear();
                        blesser(cible, attaquant, 10);
                        d.egal("dégâts subis en plus par marque (%)", d.v("effet:0|%"), marques[0] == 0 ? 0 : (premier(cible) / 10 - 1) * 100 / marques[0], 0.5);
                    });
                }
                case "archers:barrage" ->
                {
                    debut(8);
                    // Each arrow is a point or two off and may miss at eight blocks: twenty volleys
                    final List<Integer> parSalve = new ArrayList<>();
                    final List<Double> degats = new ArrayList<>();
                    for (int i = 0; i < 20; i++)
                    {
                        faire(() -> {
                            recharger();
                            touches.clear();
                            attaquant.getInventory().items.stream().filter(stack -> stack.is(Items.ARROW)).forEach(stack -> stack.setCount(64));
                        });
                        lancer(d.id);
                        attendre(25);
                        faire(() -> {
                            parSalve.add(coups(cible).size());
                            degats.addAll(coups(cible));
                        });
                    }
                    faire(() -> {
                        d.egal("flèches", d.v("tirs"), parSalve.stream().mapToInt(x -> x).max().orElse(0));
                        d.egal("dégâts par flèche, en moyenne", d.v("d:fleche"), degats.stream().mapToDouble(x -> x).average().orElse(0), 1.5);
                        d.constat("flèches qui touchent à 8 blocs, par salve", parSalve.toString());
                        d.constat("chaque flèche", degats.stream().collect(java.util.stream.Collectors.groupingBy(x -> x, java.util.TreeMap::new, java.util.stream.Collectors.counting())).toString());
                    });
                }
                case "archers:magic_arrow" ->
                {
                    debut(5, () -> autre = new Vec3(0, 0, 9));
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts à pleine charge", d.v("d:0"), premier(cible));
                        d.egal("traverse : dégâts au deuxième", d.v("d:0"), premier(porteur));
                        d.vrai("repousse", de(cible).recul > 0.2, dire(de(cible).recul));
                    });
                    demiCharge(d, 5, true);
                    if (deux)
                    {
                        debut(8);
                        tirages(d, "recharge aussitôt", d.v("chance:m|%"), 200, () -> {
                            enRecharge(d.id);
                            lancement(d.id);
                        }, () -> !recharge(d.id));
                        faire(this::recharger);
                        final int[] fois = new int[2];
                        for (int i = 0; i < 16; i++)
                        {
                            faire(() -> attaquant.getInventory().items.stream().filter(stack -> stack.is(Items.ARROW)).forEach(stack -> stack.setCount(64)));
                            lancer(d.id);
                            faire(() -> {
                                fois[0]++;
                                fois[1] += recharge(d.id) ? 0 : 1;
                                recharger();
                            });
                        }
                        faire(() -> d.vrai("recharge aussitôt, en lançant vraiment le sort", fois[1] > 0 && fois[1] < fois[0], fois[1] + " sur " + fois[0]));
                    }
                }
                case "archers:entangling_roots" ->
                {
                    debut(d.v("rayon:nuage") - 0.4);
                    lancer(d.id);
                    finir(40);
                    faire(() -> {
                        d.egal("ralentit de (%)", d.v("effet:0:movement_speed|%"), moins(cible, VITESSE) >= 99 && deux ? d.v("effet:0:movement_speed|%") : moins(cible, VITESSE), 0.5);
                        d.vrai("réduit le saut", moins(cible, "minecraft:generic.jump_strength") > 20, dire(moins(cible, "minecraft:generic.jump_strength")) + " %");
                        d.egal("durée des racines (s)", d.v("temps:nuage|s"), vu(cible, "archers:entangling_roots").ticks / 20.0, 1.3);
                        if (deux)
                        {
                            d.constat("immobilisé, ticks", String.valueOf(de(cible).fige));
                        }
                    });
                    debut(d.v("rayon:nuage") + 1);
                    lancer(d.id);
                    finir(40);
                    faire(() -> d.vrai("rien hors du rayon", !de(cible).effets.containsKey("archers:entangling_roots"), de(cible).effets.keySet()));
                    if (deux)
                    {
                        // Ten beats a cast, and the hold forgotten after each
                        debut(2);
                        final int[] compte = new int[2];
                        for (int i = 0; i < 12; i++)
                        {
                            faire(this::recharger);
                            lancer(d.id);
                            etapes.add(t -> {
                                if (t % 15 == 14)
                                {
                                    compte[0]++;
                                    if (porte(cible, "skill_tree_rpgs:natures_grasp"))
                                    {
                                        compte[1]++;
                                        cible.removeEffect(effet("skill_tree_rpgs:natures_grasp"));
                                    }
                                }
                                return t >= 149;
                            });
                            attendre(25);
                        }
                        faire(() -> {
                            d.chance("immobilise à chaque battement", d.v("chance:m.0|%"), compte[0], compte[1]);
                            d.duree("immobilise pendant", d.v("temps:m.0|s"), vu(cible, "skill_tree_rpgs:natures_grasp").duree);
                            d.vrai("il ne bouge plus", moins(cible, VITESSE) >= 99, dire(moins(cible, VITESSE)) + " %");
                        });
                    }
                }
                case "archers:spirit_wolf" -> invocations(d, "archers:spirit_wolf", "loups", "dégâts par morsure");
                case "archers:rain_of_arrows" ->
                {
                    debut(8);
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("flèches", d.v("tirs"), nombre("spell_engine:spell_projectile"));
                        d.egal("dégâts par flèche", d.v("d:0"), premier(cible));
                        d.constat("flèches reçues par une cible qui ne bouge pas", String.valueOf(coups(cible).size()));
                    });
                    for (final double x : new double[] {0.5, 1, 1.5, 2, 2.5, 3, 3.5, 4, 5})
                    {
                        debut(8, () -> autre = new Vec3(x, 0, 8));
                        lancer(d.id);
                        attendre(130);
                        faire(() -> d.constat("flèches reçues à " + x + " blocs de la cible", String.valueOf(coups(porteur).size())));
                    }
                    debut(8, () -> autre = new Vec3(d.v("zone"), 0, 8));
                    lancer(d.id);
                    attendre(170);
                    faire(() -> d.vrai("un ennemi à " + dire(d.v("zone")) + " blocs de la cible en reçoit", coups(porteur).size() > 0, coups(porteur).size()));
                }
                case "rpg_series:flurry" ->
                {
                    debut(2);
                    lancer(d.id);
                    attendre(20);
                    faire(() -> {
                        d.egal("coups", d.v("cumuls:canal"), coups(cible).size());
                        d.egal("dégâts par coup", d.v("d:coup"), premier(cible));
                    });
                }
                case "paladins:flash_heal" ->
                {
                    debut(20);
                    lancer(d.id);
                    attendre(5);
                    faire(() -> d.egal("points rendus à soi sans allié visé", d.v("h:0"), de(attaquant).rendu));
                    debut(5, this::visePorteur);
                    lancer(d.id);
                    finir(5);
                    faire(() -> {
                        d.egal("points rendus à l'allié visé", d.v("h:0"), de(porteur).rendu);
                        if (deux)
                        {
                            d.egal("dégâts d'attaque de la cible soignée (%)", d.v("effet:m.0|%"), plus(porteur, DEGATS), 0.5);
                            d.duree("pendant", d.v("temps:m.0|s"), vu(porteur, "skill_tree_rpgs:divine_strength").duree);
                        }
                    });
                }
                case "paladins:divine_protection" ->
                {
                    debut(3);
                    lancer(d.id);
                    final int n = (int) d.v("cumuls:0");
                    etapes.add(t -> {
                        if (t % 12 == 0)
                        {
                            blesser(attaquant, cible, 5);
                        }
                        return t >= 12 * (n + 2);
                    });
                    faire(() -> {
                        d.duree("durée", d.v("temps:0|s"), vu(attaquant, "paladins:divine_protection").duree);
                        d.egal("attaques annulées sur " + (n + 3), n, n + 3 - coups(attaquant).size());
                    });
                }
                case "paladins:battle_banner" ->
                {
                    debut(20, () -> {
                        allie(true);
                        autre = new Vec3(-2, 0, 5);
                    });
                    lancer(d.id);
                    finir(60);
                    faire(() -> {
                        final double v = d.v("effet:0:attack_speed|%");
                        d.egal("vitesse d'attaque (%)", v, plus(attaquant, "minecraft:generic.attack_speed"), 0.5);
                        d.egal("vitesse de tir (%)", v, plus(attaquant, "ranged_weapon:haste"), 0.5);
                        d.egal("vitesse d'incantation (%)", v, plus(attaquant, "spell_power:haste"), 0.5);
                        d.egal("vitesse d'attaque de l'allié (%)", v, plus(porteur, "minecraft:generic.attack_speed"), 0.5);
                        d.egal("durée (s)", d.v("temps:nuage|s"), vu(attaquant, "paladins:battle_banner").ticks / 20.0, 2.6);
                        d.vrai("rien pour l'ennemi", de(cible).effets.isEmpty(), de(cible).effets.keySet());
                        if (deux)
                        {
                            d.egal("dégâts subis en moins (%)", d.v("effet:m.0|%"), moins(attaquant, "spell_engine:damage_taken"), 0.5);
                            d.egal("dégâts subis en moins par l'allié (%)", d.v("effet:m.0|%"), moins(porteur, "spell_engine:damage_taken"), 0.5);
                        }
                    });
                    debut(20, () -> {
                        allie(true);
                        autre = new Vec3(0, 0, 2 + d.v("rayon:nuage") + 1);
                    });
                    lancer(d.id);
                    attendre(120);
                    faire(() -> d.vrai("rien pour un allié hors du rayon", !de(porteur).effets.containsKey("paladins:battle_banner"), de(porteur).effets.keySet()));
                }
                case "paladins:blessed_strikes" ->
                {
                    debut(2);
                    lancer(d.id);
                    final int n = (int) d.v("cumuls:canal");
                    faire(() -> {
                        d.egal("bénédictions", n, vu(attaquant, "paladins:blessed_strikes").cumuls);
                        d.egal("durée (s)", d.v("temps:reserve|s"), vu(attaquant, "paladins:blessed_strikes").duree / 20.0, 0.4);
                        touches.clear();
                    });
                    frappes(n + 2);
                    faire(() -> {
                        final List<Double> sacres = touches.stream().filter(c -> c.qui() == cible && c.type().startsWith("spell_power")).map(Touche::brut).toList();
                        d.egal("coups bénis", n, sacres.size());
                        d.egal("dégâts en plus par coup", d.v("d:0"), sacres.isEmpty() ? 0 : sacres.getFirst());
                        if (deux)
                        {
                            d.egal("points de vie par coup béni", d.v("h:m.0"), de(attaquant).soins == 0 ? 0 : de(attaquant).rendu / de(attaquant).soins);
                            d.egal("soins", n, de(attaquant).soins);
                        }
                    });
                }
                case "paladins:judgement" ->
                {
                    debut(8, () -> autre = new Vec3(4, 0, 8));
                    lancer(d.id);
                    finir(40);
                    faire(() -> {
                        d.vrai("au plus les dégâts du centre, la cible presque tous", premier(cible) <= d.v("d:0") + 0.05 && premier(cible) >= 0.9 * d.v("d:0"),
                          dire(premier(cible)) + " sur " + dire(d.v("d:0")));
                        d.vrai("touche autour, moins fort", premier(porteur) > 0 && premier(porteur) < premier(cible), dire(premier(porteur)));
                        etourdi(d, cible, d.v("temps:1|s"));
                    });
                }
                case "paladins:immolation" ->
                {
                    debut(3, () -> {
                        allie(true);
                        autre = new Vec3(0, 0, -3);
                    });
                    lancer(d.id);
                    finir(40);
                    faire(() -> {
                        d.egal("dégâts", d.v("d:0"), premier(cible));
                        d.duree("enflamme", d.v("temps:1|s"), de(cible).feu);
                        d.egal("points rendus à soi", d.v("h:2"), de(attaquant).rendu);
                        d.egal("points rendus à l'allié proche", d.v("h:2"), de(porteur).rendu);
                        d.vrai("ne blesse pas l'allié", coups(porteur).isEmpty(), coupsDits(porteur));
                        if (deux)
                        {
                            d.vrai("attire", de(cible).attire > 0.2, dire(de(cible).attire));
                        }
                    });
                }
                case "paladins:holy_shock" ->
                {
                    simple(d, 6, "d:1", () -> { });
                    debut(20);
                    lancer(d.id);
                    attendre(5);
                    faire(() -> d.egal("points rendus à soi", d.v("h:0"), de(attaquant).rendu));
                    debut(6, this::visePorteur);
                    lancer(d.id);
                    attendre(5);
                    faire(() -> {
                        d.egal("points rendus à l'allié visé", d.v("h:0"), de(porteur).rendu);
                        d.vrai("ne le blesse pas", coups(porteur).isEmpty(), coupsDits(porteur));
                    });
                }
                case "paladins:levitate" ->
                {
                    debut(20);
                    lancer(d.id);
                    final double[] coupe = new double[1];
                    faire(() -> {
                        touches.clear();
                        blesser(attaquant, cible, 10);
                        coupe[0] = premier(attaquant);
                    });
                    finir(20);
                    faire(() -> {
                        d.vrai("élève dans les airs", de(attaquant).monte > 0.1, dire(de(attaquant).monte) + " bloc par tick");
                        d.duree("descend lentement pendant", d.v("temps:1|s"), vu(attaquant, "paladins:levitate").duree);
                        immobile(d);
                        if (deux)
                        {
                            d.egal("charges", d.v("cumuls:m.0"), vu(attaquant, "skill_tree_rpgs:serenity").cumuls);
                            d.egal("dégâts subis en moins avec toutes (%)", d.v("cumuls:m.0") * d.v("effet:m.0|%"), (1 - coupe[0] / 10) * 100, 1);
                            d.duree("pendant", d.v("temps:m.0|s"), vu(attaquant, "skill_tree_rpgs:serenity").duree);
                        }
                    });
                }
                case "paladins:circle_of_healing" ->
                {
                    debut(20, () -> {
                        allie(true);
                        autre = new Vec3(0, 0, -6);
                    });
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("points rendus à soi", d.v("h:0"), de(attaquant).rendu);
                        d.egal("points rendus à l'allié", d.v("h:0"), de(porteur).rendu);
                        if (deux)
                        {
                            d.egal("bouclier", d.v("absorption:m.0"), de(attaquant).bouclier, 0.05);
                            d.egal("bouclier de l'allié", d.v("absorption:m.0"), de(porteur).bouclier, 0.05);
                            d.duree("pendant", d.v("temps:m.0|s"), vu(attaquant, "paladins:priest_absorption").duree);
                        }
                    });
                }
                case "paladins:lightwell" ->
                {
                    // Oneself first
                    debut(30);
                    lancer(d.id);
                    final List<Double> rendus = new ArrayList<>();
                    etapes.add(t -> {
                        final double deja = rendus.stream().mapToDouble(x -> x).sum();
                        if (de(attaquant).rendu > deja + 0.01)
                        {
                            rendus.add(de(attaquant).rendu - deja);
                        }
                        attaquant.setHealth(5);
                        return t > 320;
                    });
                    faire(() -> {
                        // One in ten or so is a critical
                        d.egal("points rendus à la fois au lanceur blessé", d.v("h:invoc"), rendus.stream().mapToDouble(x -> x).min().orElse(0));
                        d.vrai("plusieurs soins au lanceur", de(attaquant).soins >= 3, de(attaquant).soins);
                        recharger();
                    });
                    debut(30, () -> {
                        allie(true);
                        autre = new Vec3(0, 0, 8);
                        porteur.setHealth(5);
                        attaquant.setHealth(attaquant.getMaxHealth());
                    });
                    final double[] moindre = {1000};
                    final double[] total = new double[1];
                    final Lance lance = new Lance();
                    etapes.add(t -> {
                        final boolean fini = incanter(d.id, lance, t);
                        attaquant.setHealth(attaquant.getMaxHealth());
                        final double donne = de(porteur).rendu - total[0];
                        if (donne > 0)
                        {
                            moindre[0] = Math.min(moindre[0], donne);
                            total[0] = de(porteur).rendu;
                        }
                        return fini && t > 320;
                    });
                    faire(() -> {
                        d.egal("puits", 1, nombre("paladins:lightwell"));
                        d.egal("durée (s)", d.v("temps:0|s"), vie("paladins:lightwell") / 20.0, 2.6);
                        d.egal("points rendus à la fois à un coéquipier blessé", d.v("h:invoc"), moindre[0]);
                        d.vrai("plusieurs soins au coéquipier", de(porteur).soins >= 3, de(porteur).soins);
                        d.vrai("rien au lanceur en pleine forme", de(attaquant).soins == 0, de(attaquant).soins);
                        recharger();
                    });
                    // A wounded enemy closer to the well than the wounded ally, then alone with it, then right in front of the ally
                    for (int i = 0; i < 3; i++)
                    {
                        final int essai = i;
                        debut(4, () -> {
                            allie(true);
                            autre = essai == 2 ? new Vec3(0, 0, 8) : new Vec3(6, 0, 4);
                        });
                        final Lance avecEnnemi = new Lance();
                        etapes.add(t -> {
                            final boolean fini = incanter(d.id, avecEnnemi, t);
                            attaquant.setHealth(attaquant.getMaxHealth());
                            porteur.setHealth(essai == 1 ? porteur.getMaxHealth() : 5);
                            cible.setHealth(5);
                            return fini && t > 320;
                        });
                        faire(() -> {
                            final String ou = List.of("plus près du puits qu'un allié blessé", "seul blessé", "entre le puits et un allié blessé").get(essai);
                            d.egal("puits, un ennemi " + ou, 1, nombre("paladins:lightwell"));
                            d.vrai("aucun soin à un ennemi " + ou, de(cible).soins == 0, de(cible).soins);
                            if (essai == 0)
                            {
                                d.vrai("l'allié plus loin que l'ennemi est soigné", de(porteur).soins >= 3, de(porteur).soins);
                            }
                            else if (essai == 2)
                            {
                                // The heal is a ray: whoever stands in its way takes it, for nothing if an enemy
                                d.constat("soins à l'allié caché derrière un ennemi", String.valueOf(de(porteur).soins));
                            }
                            recharger();
                        });
                    }
                }
                case "paladins:holy_beam" ->
                {
                    debut(8, () -> {
                        allie(true);
                        autre = new Vec3(0, 0, 5);
                    });
                    lancer(d.id);
                    finir(10);
                    faire(() -> {
                        d.egal("points rendus par seconde à l'allié", d.v("h:0"), de(porteur).rendu / secondes(d));
                        d.vrai("ne le blesse pas", coups(porteur).isEmpty(), coupsDits(porteur));
                    });
                    debut(8);
                    lancer(d.id);
                    finir(10);
                    faire(() -> {
                        d.egal("dégâts par seconde", d.v("d:1"), somme(cible) / secondes(d));
                        if (deux)
                        {
                            d.vrai("enflamme", de(cible).feu > 0, de(cible).feu + " ticks");
                        }
                    });
                }
                case "paladins:penance" ->
                {
                    debut(6);
                    lancer(d.id);
                    final double[] coupe = new double[1];
                    attendre(15);
                    faire(() -> {
                        final List<Double> c = List.copyOf(coups(cible));
                        d.egal("projectiles qui touchent", d.v("cumuls:canal"), c.size());
                        d.egal("dégâts du premier", d.v("d:0:tir"), premier(cible));
                        d.egal("bouclier", d.v("absorption:1"), de(attaquant).bouclier, 0.05);
                        d.duree("pendant", d.v("temps:1|s"), vu(attaquant, "paladins:priest_absorption").duree);
                        touches.clear();
                        blesser(cible, attaquant, 10);
                        coupe[0] = premier(cible);
                        if (deux)
                        {
                            d.egal("dégâts subis en plus (%)", d.v("cumuls:m.0") * d.v("effet:m.0|%"), (coupe[0] / 10 - 1) * 100, 0.5);
                            d.egal("charges", d.v("cumuls:m.0"), vu(cible, "skill_tree_rpgs:chastise").cumuls);
                            d.duree("pendant (marque)", d.v("temps:m.0|s"), vu(cible, "skill_tree_rpgs:chastise").duree);
                        }
                    });
                }
                case "paladins:barrier" -> dome(d);
                case "rpg_series:fan_of_knives" ->
                {
                    debut(12);
                    lancer(d.id);
                    finir(20);
                    faire(() -> d.egal("lames", d.v("tirs"), nombre("spell_engine:spell_projectile")));
                    debut(2);
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts par lame", d.v("d:0"), premier(cible));
                        d.egal("lames reçues à 2 blocs", d.v("tirs"), coups(cible).size());
                    });
                    mur(d);
                }
                case "rogues:slice_and_dice" ->
                {
                    debut(2);
                    lancer(d.id);
                    final int n = (int) d.v("cumuls:0");
                    faire(() -> {
                        d.egal("durée (s)", d.v("temps:reserve|s"), vu(attaquant, "rogues:slice_and_dice").duree / 20.0, 0.2);
                        d.constat("cumuls donnés au lancement", String.valueOf(vu(attaquant, "rogues:slice_and_dice").cumuls));
                        touches.clear();
                    });
                    frappes(n + 2);
                    faire(() -> {
                        d.egal("cumuls au plus", n, vu(attaquant, "rogues:slice_and_dice").cumuls);
                        d.egal("dégâts d'attaque en plus avec tous (%)", n * d.v("effet:0|%"), plus(attaquant, DEGATS), 1);
                    });
                }
                case "rogues:shadow_step" ->
                {
                    debut(8, () -> libre = true);
                    lancer(d.id);
                    faire(() -> {
                        final double z = attaquant.getZ() - centre.z;
                        d.vrai("derrière la cible", z > 8 && z < 11, dire(z - 8) + " blocs derrière");
                        if (deux)
                        {
                            d.egal("dégâts en plus sur la prochaine attaque (%)", d.v("effet:m.0|%"), plus(attaquant, DEGATS), 0.5);
                            d.duree("dans les", d.v("temps:m.0|s"), vu(attaquant, "skill_tree_rpgs:ambush").duree);
                            libre = false;
                            distance = 2;
                            placer();
                            frapper();
                            d.vrai("une seule attaque", !porte(attaquant, "skill_tree_rpgs:ambush"), !porte(attaquant, "skill_tree_rpgs:ambush"));
                        }
                    });
                }
                case "rogues:vanish" ->
                {
                    debut(3);
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.duree("invisible pendant", d.v("temps:0|s"), vu(attaquant, "rogues:stealth").ticks + 1);
                        d.egal("ralenti de (%)", deux ? 0 : d.v("effet:0:movement_speed|%"), moins(attaquant, VITESSE), 0.5);
                    });
                    revele(d, "attaquer", this::frapper);
                    revele(d, "subir des dégâts", () -> blesser(attaquant, cible, 5));
                    debut(3);
                    lancer(d.id);
                    lancer("rpg_series:fan_of_knives");
                    faire(() -> d.vrai("lancer un sort révèle", !porte(attaquant, "rogues:stealth"), !porte(attaquant, "rogues:stealth")));
                }
                case "rogues:shock_powder" ->
                {
                    debut(3, () -> autre = new Vec3(0, 0, -3));
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        etourdi(d, cible, d.v("temps:0|s"));
                        d.vrai("l'ennemi derrière aussi", de(porteur).etourdi > 20, de(porteur).etourdi + " ticks");
                    });
                    if (deux)
                    {
                        final int[] fois = new int[2];
                        debut(3);
                        for (int i = 0; i < 40; i++)
                        {
                            faire(() -> {
                                recharger();
                                touches.clear();
                            });
                            lancer(d.id);
                            faire(() -> {
                                fois[0]++;
                                fois[1] += coups(cible).isEmpty() ? 0 : 1;
                                if (fois[1] == 1 && !coups(cible).isEmpty())
                                {
                                    d.egal("dégâts de l'explosion au centre", d.v("d:m.0"), premier(cible), 0.1 * d.v("d:m.0"));
                                }
                            });
                        }
                        faire(() -> d.chance("explose", d.v("chance:m|%"), fois[0], fois[1]));
                    }
                }
                case "rogues:bear_trap" ->
                {
                    debut(2);
                    lancer(d.id);
                    attendre(100);
                    faire(() -> {
                        d.egal("pièges", d.v("pieces"), nombre("rogues:bear_trap"));
                        d.egal("dégâts", d.v("d:0"), premier(cible));
                        d.egal("un seul coup par piège", 1, coups(cible).size());
                        d.egal("immobilise pendant (s)", d.v("temps:1|s"), de(cible).fige / 20.0, 0.2);
                    });
                    debut(20);
                    lancer(d.id);
                    finir(60);
                    faire(() -> d.egal("durée des pièges (s)", d.v("temps:nuage|s"), vie("rogues:bear_trap") / 20.0, 2));
                }
                case "rogues:mutilate" ->
                {
                    debut(2);
                    lancer(d.id);
                    attendre(10);
                    faire(() -> {
                        d.egal("dégâts", d.v("d:coup"), premier(cible));
                        if (deux)
                        {
                            d.duree("empoisonne pendant", d.v("temps:m.0|s"), vu(cible, "minecraft:poison").duree);
                        }
                    });
                }
                case "rpg_series:whirlwind" ->
                {
                    debut(2, () -> autre = new Vec3(0, 0, -2));
                    lancer(d.id);
                    attendre(5);
                    faire(() -> {
                        d.egal("dégâts par seconde", d.v("d:0"), somme(cible) / secondes(d));
                        d.egal("dégâts par seconde derrière soi", d.v("d:0"), somme(porteur) / secondes(d));
                        d.vrai("reste mobile", sort(d.id).value().active.cast.movement_speed >= 1, dire(sort(d.id).value().active.cast.movement_speed) + " fois sa vitesse");
                    });
                }
                case "rogues:throw" ->
                {
                    debut(6, () -> cible.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE)));
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.egal("dégâts à pleine charge", d.v("d:0"), premier(cible));
                        d.egal("armure en moins (%)", d.v("effet:1|%"), moins(cible, "minecraft:generic.armor"), 0.5);
                        d.duree("pendant", d.v("temps:1|s"), vu(cible, "rogues:shatter").duree);
                        cible.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                    });
                    demiCharge(d, 6, true);
                    if (deux)
                    {
                        debut(6, () -> autre = new Vec3(2, 0, 8));
                        lancer(d.id);
                        finir(20);
                        faire(() -> d.vrai("rebondit sur un autre ennemi", !coups(porteur).isEmpty(), coupsDits(porteur)));
                    }
                }
                case "rogues:charge" ->
                {
                    debut(20);
                    lancer(d.id);
                    finir(10);
                    faire(() -> {
                        d.egal("vitesse (%)", d.v("effet:0:movement_speed|%"), plus(attaquant, VITESSE), 0.5);
                        d.duree("pendant", d.v("temps:0|s"), vu(attaquant, "rogues:charge").duree);
                    });
                }
                case "rogues:mortal_strike" ->
                {
                    debut(2);
                    lancer(d.id);
                    finir(30);
                    faire(() -> {
                        final List<Double> c = coups(cible);
                        d.vrai("dégâts du coup", c.stream().anyMatch(x -> Math.abs(x - d.v("d:coup")) < 0.3), coupsDits(cible) + ", attendu " + dire(d.v("d:coup")));
                        d.duree("fait saigner pendant", d.v("temps:0|s"), vu(cible, "spell_engine:bleed").duree);
                        d.vrai("le saignement blesse", touches.stream().anyMatch(x -> x.type().equals("minecraft:magic")), touches.stream().filter(x -> !x.direct()).map(Touche::type).distinct().toList());
                        if (deux)
                        {
                            d.vrai("pointes à la valeur dite", c.stream().anyMatch(x -> Math.abs(x - d.v("d:m.0")) < 0.1), coupsDits(cible) + ", attendu " + dire(d.v("d:m.0")));
                            d.vrai("projette en l'air", de(cible).monte > 0.5, dire(de(cible).monte));
                        }
                    });
                }
                case "rogues:throw_net" ->
                {
                    debut(6);
                    lancer(d.id);
                    finir(20);
                    faire(() -> {
                        d.constat("dégâts à pleine charge (tus par la fiche)", dire(premier(cible)));
                        d.egal("immobilise pendant (s)", d.v("temps:1|s"), de(cible).fige / 20.0, 0.2);
                    });
                    if (deux)
                    {
                        final Mob[] autres = new Mob[2];
                        debut(6, () -> {
                            autres[0] = mannequin(3, 7);
                            autres[1] = mannequin(-1, 9);
                        });
                        lancer(d.id);
                        attendre(40);
                        faire(() -> d.egal("rebonds", d.v("rebonds:m"), coups(autres[0]).size() + coups(autres[1]).size()));
                    }
                }
                case "rogues:shout" ->
                {
                    debut(5, () -> {
                        allie(true);
                        autre = new Vec3(0, 0, -5);
                    });
                    lancer(d.id);
                    finir(10);
                    faire(() -> {
                        d.constat("dégâts (tus par la fiche)", dire(premier(cible)));
                        d.egal("dégâts d'attaque de l'ennemi en moins (%)", d.v("effet:0|%"), moins(cible, DEGATS), 0.5);
                        d.duree("pendant", d.v("temps:0|s"), vu(cible, "rogues:demoralize").duree);
                        if (deux)
                        {
                            d.egal("dégâts d'attaque en plus (%)", d.v("effet:m.0|%"), plus(attaquant, DEGATS), 0.5);
                            d.egal("dégâts d'attaque de l'allié sans armure en plus (%)", sommeEffet("skill_tree_rpgs:battle_shout", DEGATS, 1), plus(porteur, DEGATS), 0.5);
                            d.duree("pendant (soi)", d.v("temps:m.0|s"), vu(attaquant, "skill_tree_rpgs:battle_shout").duree);
                        }
                    });
                }
                case "rogues:last_stand" ->
                {
                    debut(20);
                    lancer(d.id);
                    final double[] coupe = new double[1];
                    faire(() -> {
                        touches.clear();
                        blesser(attaquant, cible, 10);
                        coupe[0] = premier(attaquant);
                    });
                    finir(10);
                    faire(() -> {
                        final double n = d.v("cumuls:0");
                        d.egal("charges", n, vu(attaquant, "rogues:last_stand").cumuls);
                        d.egal("vie maximum en plus avec toutes (%)", n * d.v("effet:0:max_health|%"), plus(attaquant, "minecraft:generic.max_health"), 1);
                        d.duree("pendant", d.v("temps:0|s"), vu(attaquant, "rogues:last_stand").duree);
                        d.vrai("rend au moins la vie dite par seconde", de(attaquant).rendu / secondes(d) >= d.v("h:1") - 0.05, dire(de(attaquant).rendu / secondes(d)) + ", dit " + dire(d.v("h:1")));
                        immobile(d);
                        if (deux)
                        {
                            d.egal("dégâts subis en moins avec toutes (%)", n * d.v("effet:m.0:damage_taken|%"), (1 - coupe[0] / 10) * 100, 1);
                            d.vrai("grandit", plus(attaquant, "minecraft:generic.scale") > 5, dire(plus(attaquant, "minecraft:generic.scale")) + " %");
                        }
                    });
                }
                default -> faire(() -> d.vrai("essai écrit", false, "aucun"));
            }
        }

        // -----------------------------------------------------------------------------------------------------------
        // Pieces shared by several spells

        private String coupsDits(final LivingEntity qui)
        {
            return coups(qui).stream().limit(12).map(Essais::dire).toList() + (coups(qui).size() > 12 ? " et " + (coups(qui).size() - 12) + " autres" : "");
        }

        private void visePorteur()
        {
            allie(true);
            visee = porteur;
            autre = LOIN;
        }

        /** Said by the client to the player's legs: read in the spell, no server moves a player. */
        private void immobile(final Dite d)
        {
            final float vitesse = sort(d.id).value().active.cast.movement_speed;
            d.vrai("immobile en canalisant (lu dans le sort)", vitesse == 0, dire(vitesse) + " fois sa vitesse");
        }

        /** The same, against what the outfit already gives. */
        private double part(final String effet, final String attribut, final int cumuls)
        {
            return sommeEffet(effet, attribut, cumuls) * instance(attaquant, attribut).getBaseValue() / de(attaquant).avant.get(attribut);
        }

        private double sommeEffet(final String effet, final String attribut, final int cumuls)
        {
            final double[] somme = new double[1];
            effet(effet).value().createModifiers(cumuls - 1, (a, m) -> somme[0] += a.getRegisteredName().equals(attribut) ? 100 * m.amount() : 0);
            return somme[0];
        }

        private void gele(final Dite d, final ServerPlayer qui, final double secondes)
        {
            if (qui == null)
            {
                return;
            }
            d.egal("gèle : ne bouge plus pendant (s)", secondes, de(qui).fige / 20.0, 0.25);
        }

        private void etourdi(final Dite d, final ServerPlayer qui, final double secondes)
        {
            d.egal("étourdit : ni bouger, ni frapper, ni lancer pendant (s)", secondes, de(qui).etourdi / 20.0, 0.25);
        }

        /** A frozen target takes a critical from the next frost spell, and thaws. */
        private void critiqueGele(final Dite d, final double loin)
        {
            debut(loin);
            lancer(d.id);
            attendre(15);
            final double[] seul = new double[1];
            faire(() -> {
                d.constat("gelée avant le coup suivant", String.valueOf(porte(cible, "wizards:frozen")));
                cible.addEffect(new MobEffectInstance(effet("wizards:frozen"), 100));
                touches.clear();
                recharger();
            });
            lancer("wizards:frostbolt");
            attendre(8);
            faire(() -> {
                seul[0] = fiche.entrees().stream().filter(e -> e.sort().equals("wizards:frostbolt")).flatMap(e -> e.valeurs().stream()).filter(v -> v.jeton().equals("d:0"))
                  .mapToDouble(v -> d.niveau == 1 ? v.niveau1() : v.niveau2()).findFirst().orElse(0);
                d.egal("coup de givre suivant : critique", seul[0] * critique("spell_power:critical_damage"), fort(cible), 0.1);
                d.vrai("et dégèle", !porte(cible, "wizards:frozen"), !porte(cible, "wizards:frozen"));
            });
        }

        private void demiCharge(final Dite d, final double loin, final boolean moinsFort)
        {
            debut(loin);
            lancer(d.id, 0.4);
            finir(20);
            faire(() -> d.vrai("lâché trop tôt, fait moins mal", !moinsFort || premier(cible) < d.v("d:0") * 0.95, dire(premier(cible)) + " contre " + dire(d.v("d:0"))));
        }

        /** The cooldown really lived through, from the end of the cast. */
        private void recharges(final Dite d, final int[] ticks)
        {
            lancer(d.id);
            etapes.add(t -> {
                ticks[0] = t;
                return !recharge(d.id) || t > 400;
            });
        }

        private void invocations(final Dite d, final String type, final String quoi, final String frappe)
        {
            debut(7);
            lancer(d.id);
            attendre(120);
            engager(d);
            finir(60);
            faire(() -> {
                d.egal(quoi, d.v("invocations"), nombre(type));
                d.egal("durée (s)", d.v("temps:0|s"), vie(type) / 20.0, 2.6);
                final double[] moindre = coups(cible).stream().mapToDouble(x -> x).toArray();
                d.vrai(frappe, Arrays.stream(moindre).filter(x -> Math.abs(x - d.v("d:invoc")) < 0.05).count() > moindre.length / 2,
                  coupsDits(cible) + ", attendu " + dire(d.v("d:invoc")));
            });
        }

        /** Does a summon go for a player nobody has hit? Then the caster hits him. */
        private void engager(final Dite d)
        {
            faire(() -> {
                d.constat("coups sur un joueur que personne n'a encore touché, en 6 s", String.valueOf(coups(cible).size()));
                frapper();
                touches.clear();
            });
        }

        /** Blows at full strength, one every 12 ticks. */
        private void frappes(final int n)
        {
            etapes.add(t -> {
                if (t % 12 == 1)
                {
                    frapper();
                }
                return t >= 12 * n;
            });
        }

        private void tirer(final int n)
        {
            tirer(n, 60);
        }

        private void tirer(final int n, final int bande)
        {
            final IntPredicate gestes = gestes(build, n, bande);
            etapes.add(gestes::test);
        }

        private void revele(final Dite d, final String quoi, final Runnable geste)
        {
            debut(2);
            lancer(d.id);
            faire(() -> {
                final boolean cache = porte(attaquant, "rogues:stealth");
                geste.run();
                d.vrai(quoi + " révèle", cache && !porte(attaquant, "rogues:stealth"), "caché avant : " + cache + ", après : " + porte(attaquant, "rogues:stealth"));
            });
        }

        /** A wall behind: what hits it comes back. */
        private void mur(final Dite d)
        {
            final List<BlockPos> blocs = new ArrayList<>();
            final boolean[] retour = new boolean[1];
            debut(4, () -> {
                visee = cible;
                distance = 30;
                final BlockPos pied = BlockPos.containing(centre.x, centre.y, centre.z + 8);
                for (final BlockPos pos : BlockPos.betweenClosed(pied.offset(-9, 0, 0), pied.offset(9, 4, 0)))
                {
                    blocs.add(pos.immutable());
                    level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
                }
            });
            final Lance lance = new Lance();
            etapes.add(t -> {
                final boolean fini = incanter(d.id, lance, t);
                retour[0] |= level.getEntitiesOfClass(SpellProjectile.class, new AABB(centre, centre).inflate(40)).stream().anyMatch(p -> p.getDeltaMovement().z < -0.1);
                return fini && t > lance.fin + 30;
            });
            faire(() -> {
                d.vrai("rebondit sur un mur", retour[0], retour[0]);
                blocs.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2));
            });
        }

        private void missiles(final Dite d, final boolean deux)
        {
            debut(8);
            lancer(d.id);
            finir(20);
            final int[] seuls = new int[1];
            faire(() -> {
                seuls[0] = nombre("spell_engine:spell_projectile");
                // At level 2 one shot in three comes with another, which the sheet says apart
                final double parTir = d.v("d:0") * secondes(d) / 12;
                d.egal("dégâts par projectile", parTir, premier(cible));
                d.egal("projectiles", deux ? 12 + Math.floor(12 / d.v("un_sur:m")) : 12, seuls[0]);
                d.constat("projectiles qui touchent à 8 blocs", coups(cible).size() + " sur " + seuls[0]);
            });
            debut(8, () -> {
                mannequin(0, 11);
                mannequin(0, 14);
            });
            lancer(d.id);
            finir(20);
            faire(() -> d.vrai("traverse", mannequins.stream().anyMatch(m -> !coups(m).isEmpty()), mannequins.stream().map(m -> coups(m).size()).toList() + " coups derrière la cible"));
            mur(d);
            // The distance where the last turn of a bolt ends within the margin of its target
            debut(4.5);
            lancer(d.id);
            attendre(60);
            faire(() -> {
                final int tires = nombre("spell_engine:spell_projectile");
                d.vrai("les projectiles touchent à 4,5 blocs", coups(cible).size() == tires, coups(cible).size() + " sur " + tires);
                d.egal("dégâts par projectile à 4,5 blocs", d.v("d:0") * secondes(d) / 12, premier(cible));
            });
            debut(4.5, () -> {
                allie(true);
                autre = new Vec3(1, 0, 4.5);
            });
            lancer(d.id);
            attendre(60);
            faire(() -> {
                d.vrai("aucun coup à l'allié collé à la cible", coups(porteur).isEmpty(), coupsDits(porteur));
                // A bolt that brushes an ally on its way stops following its target: Spell Engine's rule, at any distance
                d.constat("projectiles qui touchent à 4,5 blocs, un allié collé à la cible", coups(cible).size() + " sur " + nombre("spell_engine:spell_projectile"));
            });
            abri(d);
            for (double loin = 2; defauts && loin <= 12; loin += 0.5)
            {
                final double x = loin;
                debut(loin);
                lancer(d.id);
                attendre(60);
                faire(() -> d.constat("projectiles qui touchent à " + x + " blocs", coups(cible).size() + " sur " + nombre("spell_engine:spell_projectile")));
            }
            if (defauts)
            {
                final List<String> trajet = new ArrayList<>();
                debut(4.5);
                final Lance lance = new Lance();
                etapes.add(t -> {
                    incanter(d.id, lance, t);
                    level.getEntitiesOfClass(SpellProjectile.class, new AABB(centre, centre).inflate(40)).stream().filter(p -> p.tickCount < 12).limit(1)
                      .forEach(p -> trajet.add(String.format(Locale.ROOT, "%d:(%.2f %.2f %.2f)v(%.2f %.2f %.2f)", p.tickCount, p.getX() - centre.x, p.getY() - centre.y, p.getZ() - centre.z,
                        p.getDeltaMovement().x, p.getDeltaMovement().y, p.getDeltaMovement().z)));
                    return t > 40;
                });
                faire(() -> d.constat("trajet des projectiles à 4,5 blocs", String.join(" ", trajet)));
            }
        }

        /** A wall raised in front of the target once it is aimed at: still a shelter at 4.5 blocks. */
        private void abri(final Dite d)
        {
            final List<BlockPos> blocs = new ArrayList<>();
            debut(4.5);
            final Lance lance = new Lance();
            etapes.add(t -> {
                final boolean fini = incanter(d.id, lance, t);
                if (t == 2)
                {
                    final BlockPos pied = BlockPos.containing(centre.x, centre.y, centre.z + 3);
                    for (final BlockPos pos : BlockPos.betweenClosed(pied.offset(-9, 0, 0), pied.offset(9, 9, 0)))
                    {
                        blocs.add(pos.immutable());
                        level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
                    }
                }
                return fini && t > lance.fin + 30;
            });
            faire(() -> {
                d.vrai("un mur protège la cible à 4,5 blocs", coups(cible).isEmpty(), coups(cible).size() + " sur " + nombre("spell_engine:spell_projectile"));
                blocs.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2));
            });
        }

        private void dome(final Dite d)
        {
            final int[] avant = new int[1];
            debut(9);
            etapes.add(t -> {
                if (t == 0)
                {
                    fleche(cible, attaquant);
                }
                return t > 12;
            });
            faire(() -> {
                avant[0] = coups(attaquant).size();
                d.vrai("sans le dôme, la flèche touche", avant[0] == 1, avant[0]);
                d.vrai("sans le dôme, la cible peut viser le lanceur", vise(cible), vise(cible));
                touches.clear();
            });
            lancer(d.id);
            attendre(3);
            faire(() -> d.egal("dôme", 1, nombre("paladins:barrier")));
            // From the four sides and a little further each time: an arrow moves two and a half blocks at a time
            final int[][] passees = new int[4][1];
            final List<Arrow> tirees = new ArrayList<>();
            etapes.add(t -> {
                final int cote = t / 8 % 4;
                if (t % 8 == 0)
                {
                    touches.clear();
                    final Vec3 dir = COTES[cote];
                    final Arrow fleche = new Arrow(level, cible, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
                    final Vec3 depart = dir.scale(7 + t / 32 * 0.4);
                    fleche.setPos(attaquant.getX() + depart.x, attaquant.getEyeY() - 0.3, attaquant.getZ() + depart.z);
                    fleche.shoot(-depart.x, 0, -depart.z, 2.5F, 0);
                    attaquant.invulnerableTime = 0;
                    level.addFreshEntity(fleche);
                    tirees.add(fleche);
                }
                if (t % 8 == 7)
                {
                    passees[cote][0] += coups(attaquant).isEmpty() ? 0 : 1;
                    tirees.forEach(Entity::discard);
                    tirees.clear();
                }
                return t >= 159;
            });
            faire(() -> {
                d.egal("flèches qui passent sur vingt, des quatre côtés", 0, Arrays.stream(passees).mapToInt(p -> p[0]).sum());
                distance = 9;
                touches.clear();
            });
            attendre(1);
            etapes.add(t -> {
                if (t == 2)
                {
                    final Holder<Spell> boule = sort("wizards:fire_blast");
                    SpellExecution.performSpell(level, cible, boule, SpellTarget.findTargets(cible, boule, SpellTarget.SearchResult.empty(), true), SpellCast.Action.RELEASE, 1);
                }
                return t > 30;
            });
            faire(() -> {
                d.vrai("un projectile magique ne passe pas", coups(attaquant).isEmpty(), coupsDits(attaquant));
                d.constat("un sort direct vise à travers", String.valueOf(vise(cible)));
                touches.clear();
                final Holder<Spell> direct = sort("wizards:arcane_blast");
                SpellExecution.performSpell(level, cible, direct, SpellTarget.SearchResult.of(List.of(attaquant)), SpellCast.Action.RELEASE, 1);
                d.vrai("un sort direct ne blesse pas à travers", coups(attaquant).isEmpty(), coupsDits(attaquant));
                d.vrai("un ennemi ne passe pas", !entre(cible), entre(cible) ? "entre" : "arrêté");
                allie(true);
                d.vrai("un allié passe", entre(porteur), entre(porteur) ? "entre" : "arrêté");
                allie(false);
            });
            finir(20);
            faire(() -> d.egal("durée (s)", d.v("temps:0|s"), vie("paladins:barrier") / 20.0, 1.2));
            // The game keeps each thing in the cube of sixteen where its centre is, and looks for it two blocks further only:
            // just before the edge of a cube, or in its middle, the dome must stop the same
            for (final double bord : new double[] {0.1, 0.5, 8})
            {
                domeA(d, bord, 1);
                domeA(d, bord, -1);
            }
        }

        /** @param cote the side everything comes from, and that edge of the cube: 1 the east, -1 the west */
        private void domeA(final Dite d, final double bord, final int cote)
        {
            final String ou = (cote > 0 ? " de l'est" : " de l'ouest") + ", dôme à " + dire(bord) + " bloc du bord d'un cube de 16";
            final int[] passees = new int[2];
            debut(20);
            lancer(d.id);
            attendre(3);
            faire(() -> libre = true);
            etapes.add(t -> {
                final double x = 16 * Math.floor(centre.x / 16) + (cote > 0 ? 16 - bord : bord);
                attaquant.teleportTo(x, centre.y, centre.z);
                attaquant.setDeltaMovement(Vec3.ZERO);
                level.getEntities((Entity) null, new AABB(centre, centre).inflate(30), e -> EntityType.getKey(e.getType()).toString().equals("paladins:barrier"))
                  .forEach(e -> e.setPos(x, centre.y, centre.z));
                // A ball of fire takes longer than an arrow to get there
                final boolean fleches = t < 97;
                if (fleches ? t % 8 == 2 : t % 24 == 2)
                {
                    touches.clear();
                    attaquant.invulnerableTime = 0;
                    if (fleches)
                    {
                        final Arrow fleche = new Arrow(level, cible, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
                        fleche.setPos(x + cote * (7 + t / 8 * 0.2), attaquant.getEyeY() - 0.3, centre.z);
                        fleche.shoot(-cote, 0, 0, 2.5F, 0);
                        level.addFreshEntity(fleche);
                    }
                    else
                    {
                        // The enemy is put back in its place by the bench after this tick: cast from where it stands now
                        cible.absMoveTo(x + cote * 9, centre.y, centre.z, cote > 0 ? 90 : -90, 0);
                        final Holder<Spell> boule = sort("wizards:fire_blast");
                        SpellExecution.performSpell(level, cible, boule, SpellTarget.SearchResult.of(List.of(attaquant)), SpellCast.Action.RELEASE, 1);
                    }
                }
                if (t > 8 && (t < 98 ? t % 8 == 1 : t % 24 == 1))
                {
                    passees[t < 98 ? 0 : 1] += coups(attaquant).isEmpty() ? 0 : 1;
                }
                return t >= 169;
            });
            faire(() -> {
                d.egal("flèches qui passent sur douze" + ou, 0, passees[0]);
                d.egal("boules de feu qui blessent sur trois" + ou, 0, passees[1]);
                d.egal("dôme toujours seul" + ou, 1, nombre("paladins:barrier"));
                final boolean ennemi = entre(cible, attaquant.getX(), cote);
                d.vrai("un ennemi ne passe pas" + ou, !ennemi, ennemi ? "entre" : "arrêté");
                allie(true);
                final boolean ami = entre(porteur, attaquant.getX(), cote);
                d.vrai("un allié passe" + ou, ami, ami ? "entre" : "arrêté");
                allie(false);
                placer();
                libre = false;
                touches.clear();
            });
        }

        private boolean vise(final ServerPlayer qui)
        {
            return SpellTarget.findTargets(qui, sort("wizards:arcane_blast"), SpellTarget.SearchResult.empty(), true).entities().contains(attaquant);
        }

        /** Walks straight at the caster from nine blocks away: does it get within two? */
        private boolean entre(final ServerPlayer qui)
        {
            final boolean dedans = entre(qui, centre.x, 1);
            placer();
            return dedans;
        }

        private boolean entre(final ServerPlayer qui, final double dome, final int cote)
        {
            qui.absMoveTo(dome + cote * 9, centre.y + 0.01, centre.z, 90, 0);
            for (int i = 0; i < 80; i++)
            {
                qui.move(MoverType.SELF, new Vec3(-0.1 * cote, 0, 0));
            }
            return Math.abs(qui.getX() - dome) < 2;
        }

        // -----------------------------------------------------------------------------------------------------------
        // The bonuses

        private void bonus(final Dite d)
        {
            final String nom = d.id.substring(d.id.indexOf(':') + 1).replace("arene/", "").replaceAll("_n\\d$", "");
            final String tir = build.sorts().getFirst();
            switch (nom)
            {
                case "arcane_tier_1_passive_1" ->
                {
                    debut(6, () -> autre = new Vec3(1, 0, 6));
                    tirages(d, "explose", d.v("chance|%"), 250, () -> touche(tir, false), () -> !coups(porteur).isEmpty());
                    jusqua(d, "explose en lançant vraiment", 1, 1500, pas -> {
                        recharger();
                        relancer(tir);
                    }, () -> !coups(porteur).isEmpty());
                    faire(() -> {
                        d.vrai("au plus les dégâts dits, aux autres ennemis", fort(porteur) > 0 && fort(porteur) <= d.v("d:0") + 0.05, dire(fort(porteur)) + " sur " + dire(d.v("d:0")));
                        stopper();
                    });
                    debut(6, () -> autre = new Vec3(d.v("rayon") + 1.2, 0, 6));
                    etapes.add(t -> {
                        recharger();
                        touche(tir, false);
                        return t > 40;
                    });
                    faire(() -> {
                        d.vrai("rien hors du rayon", coups(porteur).isEmpty(), coupsDits(porteur));
                        d.vrai("rien de plus à la cible touchée", coups(cible).isEmpty(), coupsDits(cible));
                    });
                }
                case "arcane_tier_3_passive_1" ->
                {
                    debut(6);
                    tirages(d, "sort instantané", d.v("chance|%"), 200, () -> lancement("wizards:arcane_evocation"), () -> porte(attaquant, "skill_tree_rpgs:presence_of_mind"));
                    instantane(d, "wizards:arcane_evocation", "skill_tree_rpgs:presence_of_mind", tir);
                }
                case "arcane_tier_1_passive_2" ->
                {
                    debut(6);
                    final int[] avant = new int[1];
                    tirages(d, "rend de la vie", d.v("chance|%"), 300, () -> {
                        avant[0] = de(attaquant).soins;
                        touche(tir, false);
                    }, () -> de(attaquant).soins > avant[0]);
                    faire(() -> d.egal("points rendus", d.v("h:0"), de(attaquant).soins == 0 ? 0 : de(attaquant).rendu / de(attaquant).soins));
                }
                case "arcane_tier_2_passive_2" ->
                {
                    debut(3);
                    faire(this::roulade);
                    attendre(2);
                    faire(() -> {
                        blesser(attaquant, cible, 10);
                        d.vrai("invulnérable aux coups", somme(attaquant) < 0.01, coupsDits(attaquant));
                        attaquant.invulnerableTime = 0;
                        attaquant.hurt(SpellDamageSource.create(SpellSchools.FIRE, cible), 10);
                        d.vrai("invulnérable aux sorts", somme(attaquant) < 0.01, coupsDits(attaquant));
                    });
                    finir(5);
                    faire(() -> {
                        d.duree("pendant", d.v("temps:0|s"), vu(attaquant, "skill_tree_rpgs:phase_shift").duree);
                        touches.clear();
                        blesser(attaquant, cible, 10);
                        d.vrai("plus ensuite", somme(attaquant) > 9, coupsDits(attaquant));
                    });
                }
                case "arcane_tier_3_passive_2" -> bouclier(d, tir, "skill_tree_rpgs:arcane_ward", "absorption:0", "temps:0|s");
                case "fire_tier_3_passive_2" -> bouclier(d, tir, "skill_tree_rpgs:fire_ward", "absorption:reserve", "temps:reserve|s");
                case "frost_tier_3_passive_2" -> bouclier(d, tir, "skill_tree_rpgs:frost_ward", "absorption:reserve", "temps:reserve|s");
                case "arcane_tier_2_passive_1", "fire_tier_2_passive_1", "frost_tier_2_passive_1" -> piege(d, nom);
                case "fire_tier_1_passive_2" ->
                {
                    debut(6);
                    tirages(d, "étourdit", d.v("chance|%"), 250, () -> touche(tir, false), () -> porte(cible, "spell_engine:stun"));
                    enLancant(d, tir, "spell_engine:stun");
                    finir(20);
                    faire(() -> etourdi(d, cible, d.v("temps:0|s")));
                }
                case "frost_tier_1_passive_2" ->
                {
                    debut(6);
                    tirages(d, "gèle", d.v("chance|%"), 500, () -> touche(tir, false), () -> porte(cible, "wizards:frozen"));
                    enLancant(d, tir, "wizards:frozen");
                    faire(() -> d.egal("gèle pendant (s)", d.v("temps:0|s"), vu(cible, "wizards:frozen").duree / 20.0, 0.2));
                    faire(() -> d.vrai("ne bouge plus", valeur(cible, VITESSE) <= 1e-6, dire(valeur(cible, VITESSE))));
                }
                case "fire_tier_1_passive_1", "frost_tier_1_passive_1" ->
                {
                    final boolean feu = nom.startsWith("fire");
                    final String faible = "skill_tree_rpgs:" + (feu ? "fire" : "frost") + "_vulnerability";
                    debut(6);
                    tirages(d, "fragilise", d.v("chance|%"), 200, () -> touche(tir, false), () -> porte(cible, faible));
                    enLancant(d, tir, faible);
                    faire(() -> d.duree("pendant", d.v("temps:0|s"), vu(cible, faible).duree));
                    etapes.add(t -> {
                        touche(tir, false);
                        return t > 60;
                    });
                    final double[] nu = new double[1];
                    faire(() -> {
                        d.egal("fois au plus", d.v("cumuls:0"), vu(cible, faible).cumuls);
                        nu[0] = fiche.entrees().stream().filter(e -> e.sort().equals(tir)).flatMap(e -> e.valeurs().stream()).filter(v -> v.jeton().equals("d:0"))
                          .mapToDouble(v -> d.niveau == 1 ? v.niveau1() : v.niveau2()).findFirst().orElseThrow();
                        touches.clear();
                        recharger();
                        critiques(!feu);
                    });
                    lancer(tir);
                    attendre(10);
                    faire(() -> {
                        final double base = feu ? 1 : critique("spell_power:critical_damage");
                        final double attendu = feu ? 1 + d.v("cumuls:0") * d.v("faiblesse:0|%") / 100 : base + d.v("cumuls:0") * d.v("faiblesse:0|%") / 100;
                        d.constat("coup sur une cible fragilisée au plus", dire(premier(cible)) + ", sans : " + dire(nu[0] * base));
                        d.egal(feu ? "dégâts de feu subis, tous cumuls" : "dégâts d'un critique de givre subi, tous cumuls", nu[0] * attendu, premier(cible), 0.02 * nu[0] * attendu);
                        critiques(false);
                    });
                }
                case "fire_tier_2_passive_2" ->
                {
                    debut(6);
                    tirages(d, "accélère", d.v("chance|%"), 200, this::roulade, () -> porte(attaquant, "skill_tree_rpgs:blazing_speed"));
                    jusqua(d, "accélère", 2, 60, pas -> roulade(), () -> porte(attaquant, "skill_tree_rpgs:blazing_speed"));
                    finir(5);
                    faire(() -> {
                        d.egal("vitesse (%)", d.v("effet:0|%"), plus(attaquant, VITESSE), 0.5);
                        d.duree("pendant", d.v("temps:0|s"), vu(attaquant, "skill_tree_rpgs:blazing_speed").duree);
                    });
                }
                case "fire_tier_3_passive_1" ->
                {
                    debut(2);
                    tirages(d, "explose", d.v("chance|%"), 200, () -> blesser(attaquant, cible, 1), () -> !coups(cible).isEmpty());
                    faire(() -> touches.clear());
                    jusqua(d, "explose", 3, 60, pas -> {
                        if (pas == 0)
                        {
                            recharger();
                            blesser(attaquant, cible, 1);
                        }
                    }, () -> !coups(cible).isEmpty());
                    faire(() -> d.vrai("au plus les dégâts dits, moins au bord", fort(cible) <= d.v("d:0") + 0.05 && fort(cible) > 0.5 * d.v("d:0"), dire(fort(cible)) + " à 2 blocs, centre " + dire(d.v("d:0"))));
                }
                case "frost_tier_2_passive_2" ->
                {
                    debut(6);
                    tirages(d, "sort instantané", d.v("chance|%"), 250, this::roulade, () -> porte(attaquant, "skill_tree_rpgs:arctic_reflex"));
                    instantane(d, null, "skill_tree_rpgs:arctic_reflex", tir);
                    // A roll every tick for a minute and a half: never twice within its cooldown
                    final List<Integer> quand = new ArrayList<>();
                    debut(6);
                    etapes.add(t -> {
                        oublierEffets(attaquant);
                        roulade();
                        if (porte(attaquant, "skill_tree_rpgs:arctic_reflex"))
                        {
                            quand.add(t);
                        }
                        return t > 1800;
                    });
                    faire(() -> {
                        int serre = Integer.MAX_VALUE;
                        for (int i = 1; i < quand.size(); i++)
                        {
                            serre = Math.min(serre, quand.get(i) - quand.get(i - 1));
                        }
                        d.vrai("jamais deux fois en moins de " + dire(d.v("recharge")) + " s, une roulade par tick", quand.size() > 3 && serre >= 20 * d.v("recharge") - 1,
                          quand.size() + " fois, au plus près " + serre + " ticks");
                    });
                }
                case "frost_tier_3_passive_1" ->
                {
                    debut(2);
                    tirages(d, "recharge les sorts", d.v("chance|%"), 400, () -> {
                        build.sorts().stream().skip(1).forEach(this::enRecharge);
                        blesser(attaquant, cible, 1);
                    }, () -> build.sorts().stream().skip(1).noneMatch(this::recharge));
                }
                case "archer_tier_1_passive_1" ->
                {
                    debut(8);
                    tirages(d, "étourdit", d.v("chance|%"), 250, () -> SpellTriggers.onArrowImpact(null, attaquant, cible, coup(attaquant), 1), () -> porte(cible, "spell_engine:stun"));
                    flechesJusqua(d, () -> porte(cible, "spell_engine:stun"));
                    finir(20);
                    faire(() -> etourdi(d, cible, d.v("temps:0|s")));
                }
                case "archer_tier_1_passive_2" ->
                {
                    debut(8);
                    tirer(1);
                    faire(() -> d.vrai("rien sans la marque", !porte(attaquant, "skill_tree_rpgs:rhythm"), de(attaquant).effets.keySet()));
                    faire(() -> cible.addEffect(new MobEffectInstance(effet("archers:hunters_mark"), 1000)));
                    tirer(1);
                    faire(() -> {
                        d.egal("vitesse de tir, une charge (%)", d.v("effet:0|%"), plus(attaquant, "ranged_weapon:haste"), 0.5);
                        d.egal("pendant (s)", d.v("temps:0|s"), de(attaquant).effets.values().stream().mapToInt(v -> v.duree).max().orElse(0) / 20.0, 0.2);
                    });
                    etapes.add(t -> {
                        SpellTriggers.onArrowImpact(null, attaquant, cible, coup(attaquant), 1);
                        return t > 10;
                    });
                    attendre(2);
                    faire(() -> d.egal("vitesse de tir, toutes les charges (%)", d.v("cumuls:0") * d.v("effet:0|%"), plus(attaquant, "ranged_weapon:haste"), 1));
                }
                case "archer_tier_2_passive_1" ->
                {
                    debut(8);
                    faire(this::roulade);
                    attendre(3);
                    faire(() -> {
                        d.egal("vitesse de tir, une charge (%)", d.v("effet:0|%"), plus(attaquant, "ranged_weapon:haste"), 0.5);
                        d.egal("pendant (s)", d.v("temps:0|s"), de(attaquant).effets.values().stream().mapToInt(v -> v.duree).max().orElse(0) / 20.0, 0.2);
                    });
                    // Its own cooldown kept: is the highest count within reach of a real player?
                    etapes.add(t -> {
                        roulade();
                        return t > 1000;
                    });
                    faire(() -> d.egal("charges au plus, en roulant sans arrêt", d.v("cumuls:0"), de(attaquant).effets.values().stream().mapToInt(v -> v.cumuls).max().orElse(0)));
                }
                case "archer_tier_3_passive_1" ->
                {
                    debut(8);
                    tirages(d, "surcharge", d.v("chance|%"), 250, () -> SpellTriggers.onArrowImpact(null, attaquant, cible, coup(attaquant), 1), () -> porte(attaquant, "skill_tree_rpgs:supercharge"));
                    flechesJusqua(d, () -> porte(attaquant, "skill_tree_rpgs:supercharge"));
                    attendre(2);
                    final double[] nu = new double[1];
                    faire(() -> {
                        d.egal("dans les (s)", d.v("temps:reserve|s"), vu(attaquant, "skill_tree_rpgs:supercharge").duree / 20.0, 0.2);
                        d.vrai("plus lent à bander", moins(attaquant, "ranged_weapon:haste") > 5, dire(moins(attaquant, "ranged_weapon:haste")) + " % de vitesse de tir en moins");
                        oublierEffets(attaquant);
                    });
                    // The same bow, without then with: the arrow's own spread is one point either way
                    final double[] avec = new double[2];
                    final List<String> reculs = new ArrayList<>();
                    etapes.add(t -> t >= 100);
                    faire(() -> touches.clear());
                    tirer(6);
                    faire(() -> {
                        nu[0] = coups(cible).stream().mapToDouble(x -> x).min().orElse(0);
                        touches.clear();
                        oublierEffets(attaquant);
                        suivis.get(cible).recul = 0;
                    });
                    for (int i = 0; i < 4; i++)
                    {
                        faire(() -> {
                            attaquant.addEffect(new MobEffectInstance(effet("skill_tree_rpgs:supercharge"), 400));
                            suivis.get(cible).poussee = Vec3.ZERO;
                        });
                        tirer(1);
                        // The push is read on the tick after the blow
                        attendre(2);
                        faire(() -> {
                            avec[0] += premier(cible);
                            avec[1] += de(cible).poussee.horizontalDistance() > 0.1 ? 1 : 0;
                            reculs.add(dire(de(cible).poussee.z) + " vers l'arrière, " + dire(de(cible).poussee.x) + " de côté");
                            touches.clear();
                        });
                    }
                    final double[] sans = new double[1];
                    faire(() -> oublierEffets(attaquant));
                    etapes.add(t -> {
                        enRecharge(d.prete);
                        return true;
                    });
                    for (int i = 0; i < 4; i++)
                    {
                        faire(() -> {
                            enRecharge(d.prete);
                            touches.clear();
                        });
                        tirer(1);
                        faire(() -> sans[0] += premier(cible));
                    }
                    faire(() -> {
                        d.egal("dégâts de la flèche surchargée (%)", d.v("fleche|%"), 100 * avec[0] / sans[0], 45);
                        d.egal("repousse : flèches sur quatre", 4, avec[1]);
                        d.constat("recul après chaque flèche", reculs.toString());
                    });
                }
                case "archer_tier_2_passive_2" ->
                {
                    debut(8);
                    tirages(d, "accélère les roulades", d.v("chance|%"), 200, this::roulade, () -> porte(attaquant, "skill_tree_rpgs:tactical_maneuver"));
                    jusqua(d, "accélère", 2, 60, pas -> roulade(), () -> porte(attaquant, "skill_tree_rpgs:tactical_maneuver"));
                    finir(5);
                    faire(() -> {
                        d.egal("recharge de la roulade (fois plus vite)", d.v("fois:0"), 1 + plus(attaquant, "combat_roll:recharge") / 100, 0.01);
                        d.duree("pendant", d.v("temps:0|s"), vu(attaquant, "skill_tree_rpgs:tactical_maneuver").duree);
                    });
                }
                case "archer_tier_3_passive_2" ->
                {
                    debut(3, () -> attaquant.setHealth(attaquant.getMaxHealth()));
                    faire(() -> {
                        blesser(attaquant, cible, 1);
                        d.vrai("rien au-dessus du seuil", !porte(attaquant, "skill_tree_rpgs:deflection"), porte(attaquant, "skill_tree_rpgs:deflection"));
                        attaquant.setHealth((float) (attaquant.getMaxHealth() * (d.v("sous|%") / 100 - 0.05)));
                        blesser(attaquant, cible, 1);
                        touches.clear();
                    });
                    final int n = (int) d.v("cumuls:0");
                    attendre(2);
                    faire(() -> {
                        d.egal("coups parés d'avance", n, vu(attaquant, "skill_tree_rpgs:deflection").cumuls);
                        d.duree("pendant", d.v("temps:0|s"), vu(attaquant, "skill_tree_rpgs:deflection").duree);
                    });
                    etapes.add(t -> {
                        if (t % 12 == 0)
                        {
                            blesser(attaquant, cible, 5);
                        }
                        return t >= 12 * (n + 2);
                    });
                    faire(() -> d.egal("coups parés sur " + (n + 3), n, n + 3 - coups(attaquant).size()));
                }
                case "warrior_tier_1_passive_1" ->
                {
                    debut(20);
                    tuer(1);
                    attendre(2);
                    faire(() -> {
                        d.egal("dégâts d'attaque, un ennemi tué (%)", d.v("effet:0|%"), plus(attaquant, DEGATS), 0.5);
                        d.egal("pendant (s)", d.v("temps:0|s"), de(attaquant).effets.values().stream().mapToInt(v -> v.duree).max().orElse(0) / 20.0, 0.2);
                    });
                    for (int i = 0; i < 4; i++)
                    {
                        attendre(22);
                        tuer(1);
                    }
                    attendre(2);
                    faire(() -> d.egal("dégâts d'attaque, toutes les charges (%)", d.v("cumuls:0") * d.v("effet:0|%"), plus(attaquant, DEGATS), 1));
                }
                case "warrior_tier_3_passive_1" ->
                {
                    debut(3);
                    tirages(d, "enrage", d.v("chance|%"), 250, () -> blesser(attaquant, cible, 1), () -> porte(attaquant, "skill_tree_rpgs:enrage"));
                    faire(() -> {
                        oublierEffets(attaquant);
                        suivis.put(attaquant, neuf(attaquant));
                    });
                    jusqua(d, "enrage", 3, 90, pas -> {
                        if (pas == 0)
                        {
                            recharger();
                            blesser(attaquant, cible, 1);
                        }
                    }, () -> porte(attaquant, "skill_tree_rpgs:enrage"));
                    attendre(1);
                    faire(() -> {
                        d.duree("pendant", d.v("temps:reserve|s"), vu(attaquant, "skill_tree_rpgs:enrage").duree);
                        d.constat("charges dès le premier coup", String.valueOf(vu(attaquant, "skill_tree_rpgs:enrage").cumuls));
                        d.egal("vitesse d'attaque par charge (%)", d.v("effet:0:attack_speed|%"), plus(attaquant, "minecraft:generic.attack_speed") / vu(attaquant, "skill_tree_rpgs:enrage").cumuls, 0.5);
                    });
                    etapes.add(t -> {
                        if (t % 12 == 0)
                        {
                            blesser(attaquant, cible, 1);
                        }
                        return t > 70;
                    });
                    faire(() -> {
                        d.egal("charges au plus", d.v("cumuls:0"), vu(attaquant, "skill_tree_rpgs:enrage").cumuls);
                        touches.clear();
                        blesser(attaquant, cible, 10);
                        d.egal("dégâts subis en plus, toutes les charges (%)", d.v("cumuls:0") * d.v("effet:0:damage_taken|%"), (premier(attaquant) / 10 - 1) * 100, 1);
                    });
                }
                case "warrior_tier_2_passive_1" -> rouladeRecharge(d, "rogues:charge");
                case "paladin_tier_2_passive_1" -> rouladeRecharge(d, build.sorts().contains("paladins:flash_heal") ? "paladins:flash_heal" : "paladins:blessed_strikes");
                case "warrior_tier_2_passive_2" ->
                {
                    debut(20);
                    final int[] avant = new int[1];
                    tirages(d, "rend de la vie", d.v("chance|%"), 200, () -> {
                        avant[0] = de(attaquant).soins;
                        roulade();
                    }, () -> de(attaquant).soins > avant[0]);
                    faire(() -> d.egal("points rendus", d.v("h:0"), de(attaquant).soins == 0 ? 0 : de(attaquant).rendu / de(attaquant).soins));
                }
                case "warrior_tier_3_passive_2" ->
                {
                    debut(3, () -> {
                        autre = new Vec3(0, 0, -4);
                        attaquant.setHealth(attaquant.getMaxHealth());
                    });
                    faire(() -> {
                        blesser(attaquant, cible, 1);
                        d.vrai("rien au-dessus du seuil", !porte(cible, "spell_engine:stun"), porte(cible, "spell_engine:stun"));
                        attaquant.setHealth((float) (attaquant.getMaxHealth() * (d.v("sous|%") / 100 - 0.05)));
                        blesser(attaquant, cible, 1);
                    });
                    finir(20);
                    faire(() -> {
                        etourdi(d, cible, d.v("temps:0|s"));
                        d.vrai("l'ennemi derrière aussi", de(porteur).etourdi > 20, de(porteur).etourdi + " ticks");
                    });
                }
                case "paladin_tier_2_passive_2" ->
                {
                    debut(3);
                    for (final String gene : List.of("minecraft:slowness", "rogues:bear_trap", "rogues:net_trap", "wizards:frozen", "wizards:frost_slowness", "archers:entangling_roots",
                      "skill_tree_rpgs:natures_grasp", "skill_tree_rpgs:arcane_slowness", "skill_tree_rpgs:blizzard_slow"))
                    {
                        faire(() -> {
                            recharger();
                            oublierEffets(attaquant);
                            attaquant.addEffect(new MobEffectInstance(effet(gene), 400));
                            final boolean mis = porte(attaquant, gene);
                            roulade();
                            d.vrai("retire " + gene, mis && !porte(attaquant, gene), mis ? porte(attaquant, gene) ? "reste" : "retiré" : "jamais posé");
                        });
                    }
                    for (final String gene : List.of("spell_engine:stun", "rogues:shock", "paladins:judgement"))
                    {
                        faire(() -> {
                            recharger();
                            oublierEffets(attaquant);
                            attaquant.addEffect(new MobEffectInstance(effet(gene), 400));
                            roulade();
                            d.constat("étourdissement " + gene + " (la roulade y est impossible)", porte(attaquant, gene) ? "reste" : "retiré");
                        });
                    }
                }
                case "paladin_tier_3_passive_1" ->
                {
                    debut(3, () -> attaquant.setHealth(attaquant.getMaxHealth()));
                    faire(() -> {
                        blesser(attaquant, cible, 1);
                        d.vrai("rien au-dessus du seuil", !porte(attaquant, "skill_tree_rpgs:ardent_defender"), porte(attaquant, "skill_tree_rpgs:ardent_defender"));
                        attaquant.setHealth((float) (attaquant.getMaxHealth() * (d.v("sous|%") / 100 - 0.05)));
                        blesser(attaquant, cible, 1);
                    });
                    finir(10);
                    faire(() -> {
                        d.egal("vie maximum (%)", d.v("effet:0|%"), plus(attaquant, "minecraft:generic.max_health"), 1);
                        d.duree("pendant", d.v("temps:0|s"), vu(attaquant, "skill_tree_rpgs:ardent_defender").duree);
                        d.egal("points de vie rendus", d.v("h:1"), de(attaquant).rendu);
                    });
                    debut(3);
                    faire(() -> {
                        attaquant.setHealth((float) (attaquant.getMaxHealth() * 0.6));
                        reel = true;
                        // Before armour, far beyond a life
                        blesser(attaquant, cible, 30);
                        d.constat("coup de 30 à 60 % de vie", "vie après " + dire(attaquant.getHealth()) + ", " + (porte(attaquant, "skill_tree_rpgs:ardent_defender") ? "bonus déclenché" : "bonus absent"));
                        d.vrai("se déclenche sur un coup mortel", porte(attaquant, "skill_tree_rpgs:ardent_defender"), porte(attaquant, "skill_tree_rpgs:ardent_defender"));
                        revivre(attaquant);
                        oublierEffets(attaquant);
                        recharger();
                        attaquant.setHealth(8);
                        blesser(attaquant, cible, 12);
                        d.vrai("sauve d'un coup mortel de 12 à 8 points de vie", attaquant.getHealth() > 0, "vie après " + dire(attaquant.getHealth()));
                        reel = false;
                        revivre(attaquant);
                    });
                }
                case "paladin_tier_1_passive_2" ->
                {
                    debut(2);
                    frappes(2);
                    faire(() -> {
                        d.vrai("rien sans critique", de(attaquant).effets.isEmpty(), de(attaquant).effets.keySet());
                        critiques(true);
                        suivis.put(attaquant, neuf(attaquant));
                    });
                    frappes(1);
                    faire(() -> {
                        d.egal("dégâts d'attaque, un critique (%)", d.v("effet:0|%"), plus(attaquant, DEGATS), 0.5);
                        d.egal("pendant (s)", d.v("temps:0|s"), de(attaquant).effets.values().stream().mapToInt(v -> v.duree).max().orElse(0) / 20.0, 0.2);
                    });
                    frappes(5);
                    faire(() -> {
                        d.egal("dégâts d'attaque, toutes les charges (%)", d.v("cumuls:0") * d.v("effet:0|%"), plus(attaquant, DEGATS), 1);
                        critiques(false);
                    });
                }
                case "paladin_tier_3_passive_2" ->
                {
                    debut(1, () -> {
                        // Close together, yet out of the blow's own sweep: the hammer stops after five blocks, bounces included
                        mannequin(1.75, 1.7);
                        mannequin(1.75, 3.2);
                        mannequin(0.3, 3.2);
                        mannequin(-1.2, 3.2);
                    });
                    frappes(1);
                    attendre(120);
                    faire(() -> {
                        final List<Double> marteau = touches.stream().filter(c -> c.source().getDirectEntity() != attaquant || Math.abs(c.brut() - d.v("d:0")) < 0.05).map(Touche::brut).toList();
                        d.constat("tout ce qui blesse", touches.stream().map(c -> c.tick() + " " + (c.qui() == cible ? "cible" : "autre " + mannequins.indexOf(c.qui())) + " " + dire(c.brut())).toList().toString());
                        d.egal("dégâts du marteau", d.v("d:0"), marteau.isEmpty() ? 0 : marteau.getFirst());
                        d.egal("touches : la première et les rebonds", 1 + d.v("rebonds"), marteau.size());
                    });
                }
                case "priest_tier_1_passive_1" ->
                {
                    debut(5, this::visePorteur);
                    lancer("paladins:holy_shock");
                    attendre(3);
                    faire(() -> {
                        d.egal("soins reçus en plus, une charge (%)", d.v("effet:0|%"), plus(porteur, "spell_engine:healing_taken"), 0.5);
                        d.egal("pendant (s)", d.v("temps:0|s"), de(porteur).effets.values().stream().mapToInt(v -> v.duree).max().orElse(0) / 20.0, 0.2);
                    });
                    etapes.add(t -> {
                        soigne("paladins:holy_shock", porteur);
                        return t > 10;
                    });
                    final double[] avant = new double[1];
                    attendre(2);
                    faire(() -> {
                        d.egal("soins reçus en plus, toutes les charges (%)", d.v("cumuls:0") * d.v("effet:0|%"), plus(porteur, "spell_engine:healing_taken"), 1);
                        avant[0] = de(porteur).rendu;
                        porteur.heal(10);
                        d.egal("un soin de 10", 10 + 0.1 * d.v("cumuls:0") * d.v("effet:0|%"), de(porteur).rendu - avant[0], 0.1);
                    });
                }
                case "priest_tier_3_passive_1" ->
                {
                    debut(5, this::visePorteur);
                    lancer("paladins:holy_shock");
                    faire(() -> {
                        d.vrai("rien au-dessus du seuil", !porte(porteur, "skill_tree_rpgs:pain_suppression"), de(porteur).effets.keySet());
                        porteur.setHealth((float) (porteur.getMaxHealth() * (d.v("sous|%") / 100 - 0.05)));
                        recharger();
                    });
                    lancer("paladins:holy_shock");
                    attendre(2);
                    faire(() -> {
                        d.duree("pendant", d.v("temps:0|s"), vu(porteur, "skill_tree_rpgs:pain_suppression").duree);
                        touches.clear();
                        blesser(porteur, cible, 10);
                        d.egal("dégâts subis en moins (%)", d.v("effet:0|%"), (1 - premier(porteur) / 10) * 100, 0.5);
                    });
                }
                case "priest_tier_1_passive_2" ->
                {
                    debut(5);
                    tirages(d, "accélère l'incantation", d.v("chance|%"), 200, () -> touche("paladins:holy_shock", false), () -> porte(attaquant, "skill_tree_rpgs:incanter_cadence"));
                    faire(() -> {
                        oublierEffets(attaquant);
                        suivis.put(attaquant, neuf(attaquant));
                    });
                    jusqua(d, "accélère", 2, 60, pas -> touche("paladins:holy_shock", false), () -> porte(attaquant, "skill_tree_rpgs:incanter_cadence"));
                    attendre(1);
                    faire(() -> {
                        final int n = vu(attaquant, "skill_tree_rpgs:incanter_cadence").cumuls;
                        d.egal("vitesse d'incantation par charge (%)", d.v("effet:0|%"), part("skill_tree_rpgs:incanter_cadence", "spell_power:haste", 1), 0.1);
                        d.vrai("la vitesse d'incantation monte", plus(attaquant, "spell_power:haste") > 3 * n, dire(plus(attaquant, "spell_power:haste")) + " %, " + n + " charge");
                        d.duree("pendant", d.v("temps:0|s"), vu(attaquant, "skill_tree_rpgs:incanter_cadence").duree);
                    });
                    etapes.add(t -> {
                        touche("paladins:holy_shock", false);
                        return t > 40;
                    });
                    faire(() -> d.egal("fois au plus", d.v("cumuls:0"), vu(attaquant, "skill_tree_rpgs:incanter_cadence").cumuls));
                }
                case "priest_tier_2_passive_2" ->
                {
                    debut(6);
                    tirages(d, "prochain sort critique", d.v("chance|%"), 250, this::roulade, () -> porte(attaquant, "skill_tree_rpgs:divine_favor"));
                    jusqua(d, "prochain sort critique", 2, 90, pas -> {
                        recharger();
                        roulade();
                    }, () -> porte(attaquant, "skill_tree_rpgs:divine_favor"));
                    // The tries take the odds of a critical away; the bonus alone must bring them back
                    faire(() -> {
                        instance(attaquant, "spell_power:critical_chance").removeModifier(SANS_HASARD);
                        touches.clear();
                    });
                    lancer("paladins:holy_shock");
                    attendre(3);
                    faire(() -> {
                        d.egal("dans les (s)", d.v("temps:reserve|s"), vu(attaquant, "skill_tree_rpgs:divine_favor").duree / 20.0, 0.2);
                        d.egal("coup critique", coupDe("paladins:holy_shock", "d:1", d.niveau) * critique("spell_power:critical_damage"), premier(cible), 0.1);
                        d.vrai("un seul sort", !porte(attaquant, "skill_tree_rpgs:divine_favor"), !porte(attaquant, "skill_tree_rpgs:divine_favor"));
                        sansHasard(attaquant);
                    });
                }
                case "priest_tier_3_passive_2" ->
                {
                    debut(3);
                    lancer("paladins:holy_shock");
                    faire(() -> {
                        d.vrai("rien sans critique", !porte(attaquant, "skill_tree_rpgs:celestial_orb"), de(attaquant).effets.keySet());
                        recharger();
                        critiques(true);
                    });
                    lancer("paladins:holy_shock");
                    final int n = (int) d.v("cumuls:reserve");
                    attendre(2);
                    faire(() -> {
                        critiques(false);
                        d.egal("orbes", n, vu(attaquant, "skill_tree_rpgs:celestial_orb").cumuls);
                        d.egal("pendant (s)", d.v("temps:reserve|s"), vu(attaquant, "skill_tree_rpgs:celestial_orb").duree / 20.0, 0.2);
                        touches.clear();
                    });
                    etapes.add(t -> {
                        if (t % 12 == 0)
                        {
                            blesser(attaquant, cible, 1);
                            cible.invulnerableTime = 0;
                        }
                        return t >= 12 * (n + 1);
                    });
                    faire(() -> {
                        d.egal("coups rendus sur " + (n + 2), n, coups(cible).size());
                        d.egal("dégâts subis par l'attaquant", d.v("d:0"), premier(cible));
                    });
                }
                case "rogue_tier_2_passive_2" ->
                {
                    debut(2);
                    tirages(d, "prochain coup critique", d.v("chance|%"), 200, this::roulade, () -> porte(attaquant, "skill_tree_rpgs:opportunist"));
                    frappes(1);
                    final double[] nu = new double[1];
                    faire(() -> {
                        oublierEffets(attaquant);
                        touches.clear();
                        frapper();
                        nu[0] = premier(cible);
                    });
                    jusqua(d, "prochain coup critique", 2, 60, pas -> {
                        recharger();
                        roulade();
                    }, () -> porte(attaquant, "skill_tree_rpgs:opportunist"));
                    attendre(1);
                    faire(() -> {
                        instance(attaquant, "critical_strike:chance").removeModifier(SANS_HASARD);
                        touches.clear();
                        frapper();
                        d.egal("coup critique", nu[0] * critique("critical_strike:damage"), premier(cible), 0.1);
                        d.egal("dans les (s)", d.v("temps:reserve|s"), vu(attaquant, "skill_tree_rpgs:opportunist").duree / 20.0, 0.2);
                        sansHasard(attaquant);
                    });
                    attendre(2);
                    faire(() -> d.vrai("un seul coup", !porte(attaquant, "skill_tree_rpgs:opportunist"), !porte(attaquant, "skill_tree_rpgs:opportunist")));
                }
                case "rogue_tier_3_passive_1" ->
                {
                    debut(3);
                    final float[] vie = new float[1];
                    faire(() -> {
                        attaquant.setHealth(6);
                        reel = true;
                        blesser(attaquant, cible, 60);
                        vie[0] = attaquant.getHealth();
                        d.egal("vie après un coup mortel", 6, vie[0], 0.01);
                    });
                    attendre(2);
                    faire(() -> {
                        blesser(attaquant, cible, 60);
                        d.egal("vie après un deuxième coup aussitôt", 6, attaquant.getHealth(), 0.01);
                        reel = false;
                        if (attaquant.isDeadOrDying())
                        {
                            revivre(attaquant);
                        }
                    });
                    finir(5);
                    faire(() -> d.duree("invulnérable pendant", d.v("temps:0|s"), vu(attaquant, "skill_tree_rpgs:cheat_death").duree));
                    attendre(80);
                    faire(() -> {
                        touches.clear();
                        blesser(attaquant, cible, 2);
                        d.vrai("plus ensuite", somme(attaquant) > 1.5, coupsDits(attaquant));
                    });
                }
                case "rogue_tier_2_passive_1" ->
                {
                    debut(3, () -> {
                        instance(attaquant, "spell_engine:evasion_chance").removeModifier(SANS_HASARD);
                    });
                    etapes.add(t -> {
                        if (t % 10 == 0)
                        {
                            roulade();
                        }
                        return t > 70;
                    });
                    faire(() -> {
                        d.egal("fois au plus", d.v("cumuls:reserve"), vu(attaquant, "skill_tree_rpgs:side_step").cumuls);
                        d.duree("pendant", d.v("temps:reserve|s"), vu(attaquant, "skill_tree_rpgs:side_step").duree);
                        d.egal("esquive en plus, toutes les charges (points de %)", d.v("cumuls:reserve") * d.v("effet:reserve|%"),
                          100 * (de(attaquant).bornes.get("spell_engine:evasion_chance")[1] - de(attaquant).avant.get("spell_engine:evasion_chance")) / (valeur(attaquant, "spell_engine:evasion_chance") > 50 ? 100 : 1), 1.5);
                    });
                    final int[] compte = new int[2];
                    etapes.add(t -> {
                        if (t % 2 == 0)
                        {
                            oublierEffets(attaquant);
                            for (int i = 0; i < d.v("cumuls:reserve"); i++)
                            {
                                roulade();
                            }
                            touches.clear();
                            blesser(attaquant, cible, 1);
                            compte[0]++;
                            compte[1] += coups(attaquant).isEmpty() ? 1 : 0;
                        }
                        return t >= 400;
                    });
                    faire(() -> d.constat("coups esquivés avec toutes les charges", compte[1] + " sur " + compte[0]));
                    jusqua(d, "perdu dès que tu subis des dégâts", 12, 30, pas -> {
                        if (pas == 0)
                        {
                            roulade();
                        }
                        if (pas == 4)
                        {
                            touches.clear();
                            blesser(attaquant, cible, 1);
                        }
                        if (pas == 7 && !coups(attaquant).isEmpty())
                        {
                            d.vrai("perdu dès que tu subis des dégâts", !porte(attaquant, "skill_tree_rpgs:side_step"), !porte(attaquant, "skill_tree_rpgs:side_step"));
                            fini = true;
                        }
                    }, () -> fini);
                    faire(() -> {
                        fini = false;
                        sansHasard(attaquant);
                    });
                }
                case "rogue_tier_1_passive_1" ->
                {
                    debut(2);
                    tirages(d, "empoisonne", d.v("chance|%"), 300, this::frapper, () -> porte(cible, "minecraft:poison"));
                    jusqua(d, "empoisonne", 3, 90, pas -> {
                        if (pas == 0)
                        {
                            frapper();
                        }
                    }, () -> porte(cible, "minecraft:poison"));
                    attendre(1);
                    faire(() -> d.duree("pendant", d.v("temps:0|s"), vu(cible, "minecraft:poison").duree));
                }
                case "rogue_tier_3_passive_2" ->
                {
                    final List<String> rendus = List.of("rogues:shock_powder", "rogues:bear_trap", "rogues:mutilate");
                    debut(3);
                    tirages(d, "recharge les sorts", d.v("chance|%"), 300, () -> {
                        build.sorts().forEach(this::enRecharge);
                        SpellTriggers.onEvasion(attaquant, 1, coup(cible));
                    }, () -> rendus.stream().noneMatch(this::recharge));
                    // A true evasion, the attribute forced: the blow itself must set the bonus off
                    faire(() -> {
                        final var esquive = instance(attaquant, "spell_engine:evasion_chance");
                        esquive.removeModifier(SANS_HASARD);
                        esquive.addTransientModifier(new AttributeModifier(SANS_HASARD, 1000, AttributeModifier.Operation.ADD_VALUE));
                        recharger();
                        build.sorts().forEach(this::enRecharge);
                        touches.clear();
                    });
                    jusqua(d, "recharge sur une vraie esquive", 3, 120, pas -> {
                        if (pas == 0)
                        {
                            blesser(attaquant, cible, 1);
                        }
                    }, () -> rendus.stream().noneMatch(this::recharge));
                    faire(() -> {
                        d.vrai("les coups sont esquivés", coups(attaquant).isEmpty(), coupsDits(attaquant));
                        d.vrai("Poudre de choc, Pièges et Mutilation rechargés", rendus.stream().noneMatch(this::recharge), rendus.stream().filter(this::recharge).toList());
                        d.vrai("Pluie de lames ne l'est pas", recharge("rpg_series:fan_of_knives"), recharge("rpg_series:fan_of_knives"));
                        sansHasard(attaquant);
                    });
                }
                case "rogue_tier_1_passive_2" ->
                {
                    debut(2, () -> cible.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE)));
                    tirages(d, "frappe en plus", d.v("chance|%"), 250, this::frapper, () -> porte(cible, "skill_tree_rpgs:fracture"));
                    faire(() -> {
                        touches.clear();
                        oublierEffets(cible);
                        suivis.put(cible, neuf(cible));
                    });
                    jusqua(d, "frappe en plus", 4, 90, pas -> {
                        if (pas == 0)
                        {
                            recharger();
                            touches.clear();
                            frapper();
                        }
                    }, () -> porte(cible, "skill_tree_rpgs:fracture"));
                    attendre(1);
                    faire(() -> {
                        d.egal("dégâts de plus", d.v("d:0"), coups(cible).size() < 2 ? 0 : coups(cible).get(1));
                        d.egal("armure en moins (%)", d.v("effet:1|%"), moins(cible, "minecraft:generic.armor"), 0.5);
                        d.duree("pendant", d.v("temps:1|s"), vu(cible, "skill_tree_rpgs:fracture").duree);
                        cible.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                    });
                }
                default -> faire(() -> d.vrai("essai écrit", false, "aucun pour " + nom));
            }
        }

        private boolean fini;

        private Suivi neuf(final ServerPlayer joueur)
        {
            final Suivi s = new Suivi();
            ATTRIBUTS.forEach(a -> s.avant.put(a, valeur(joueur, a)));
            return s;
        }

        private double coupDe(final String sort, final String jeton, final int niveau)
        {
            return fiche.entrees().stream().filter(e -> e.genre() == Genre.SORT && e.sort().equals(sort)).flatMap(e -> e.valeurs().stream()).filter(v -> v.jeton().equals(jeton))
              .mapToDouble(v -> niveau == 1 ? v.niveau1() : v.niveau2()).findFirst().orElseThrow();
        }

        private static void revivre(final ServerPlayer joueur)
        {
            joueur.setHealth(joueur.getMaxHealth());
            joueur.deathTime = 0;
            joueur.setPose(net.minecraft.world.entity.Pose.STANDING);
            champ(LivingEntity.class, "dead", joueur, false);
        }

        private static void champ(final Class<?> classe, final String nom, final Object objet, final boolean valeur)
        {
            try
            {
                final java.lang.reflect.Field field = classe.getDeclaredField(nom);
                field.setAccessible(true);
                field.setBoolean(objet, valeur);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IllegalStateException(e);
            }
        }

        private Lance encore = new Lance();
        private int pasEncore;

        /** Casts the same spell over and over, one tick at a time. */
        private void relancer(final String id)
        {
            if (incanter(id, encore, pasEncore++) && pasEncore > encore.fin + 6)
            {
                stopper();
            }
        }

        private void stopper()
        {
            ((SpellCaster.Player) attaquant).getInteractor().requestClear();
            encore = new Lance();
            pasEncore = 0;
        }

        /** The bonus seen after a real cast, not after its event alone. */
        private void enLancant(final Dite d, final String sort, final String effet)
        {
            jusqua(d, effet + " en lançant vraiment", 1, 6000, pas -> {
                recharger();
                relancer(sort);
            }, () -> porte(cible, effet));
            faire(() -> suivis.put(cible, neuf(cible)));
            faire(this::stopper);
            attendre(1);
        }

        private void instantane(final Dite d, final String cause, final String effet, final String sort)
        {
            final int[] normale = new int[1];
            debut(6);
            final Lance lente = lancer(sort);
            faire(() -> {
                normale[0] = lente.fin;
                recharger();
                oublierEffets(attaquant);
            });
            jusqua(d, "se déclenche", 1, 3000, pas -> {
                recharger();
                if (cause == null)
                {
                    roulade();
                }
                else
                {
                    relancer(cause);
                }
            }, () -> porte(attaquant, effet));
            faire(() -> {
                stopper();
                d.egal("dans les (s)", d.v("temps:reserve|s"), attaquant.hasEffect(effet(effet)) ? attaquant.getEffect(effet(effet)).getDuration() / 20.0 : 0, 0.2);
                recharger();
                touches.clear();
            });
            final Lance vive = lancer(sort);
            attendre(10);
            faire(() -> {
                d.vrai("le sort suivant part aussitôt", vive.fin <= 1 && !coups(cible).isEmpty(), "incanté en " + vive.fin + " ticks au lieu de " + normale[0] + ", " + coupsDits(cible));
                d.vrai("un seul sort", !porte(attaquant, effet), !porte(attaquant, effet));
            });
        }

        /** The three wards: absorbs, and answers the one who strikes. */
        private void bouclier(final Dite d, final String tir, final String effet, final String combien, final String temps)
        {
            debut(3);
            tirages(d, "bouclier", d.v("chance|%"), 250, () -> lancement(tir), () -> porte(attaquant, effet));
            jusqua(d, "bouclier en lançant vraiment", 1, 3000, pas -> {
                recharger();
                // Arcane charges would make the shield bigger than the sheet says
                attaquant.removeEffect(effet("wizards:arcane_charge"));
                relancer(tir);
            }, () -> porte(attaquant, effet));
            faire(() -> {
                stopper();
                oublierEffets(attaquant);
            });
            // Measured without the charges that Explosion arcanique gives, which make it bigger
            jusqua(d, "bouclier", 3, 100, pas -> {
                if (pas == 0)
                {
                    recharger();
                    lancement(tir);
                }
            }, () -> porte(attaquant, effet));
            attendre(2);
            faire(() -> {
                d.egal("dégâts absorbés", d.v(combien), attaquant.getAbsorptionAmount(), 0.05);
                d.duree("pendant", d.v(temps), vu(attaquant, effet).duree);
                touches.clear();
                oublierEffets(cible);
                cible.invulnerableTime = 0;
                suivis.put(cible, neuf(cible));
                blesser(attaquant, cible, 1);
            });
            attendre(2);
            faire(() -> {
                if (effet.endsWith("fire_ward"))
                {
                    d.egal("dégâts subis par qui frappe", d.v("d:0"), premier(cible));
                }
                else if (effet.endsWith("frost_ward"))
                {
                    d.vrai("qui frappe est ralenti", moins(cible, VITESSE) > 10, dire(moins(cible, VITESSE)) + " %");
                    d.duree("ralenti pendant", d.v("temps:0|s"), vu(cible, "wizards:frost_slowness").duree);
                }
            });
        }

        private void piege(final Dite d, final String nom)
        {
            debut(20);
            faire(this::roulade);
            attendre(10);
            faire(() -> {
                d.vrai("laisse un piège", entites.keySet().stream().anyMatch(n -> n.startsWith("spell_engine:")), entites.keySet());
                distance = 0.5;
            });
            attendre(6);
            faire(() -> {
                if (!nom.startsWith("frost"))
                {
                    d.egal("dégâts en y marchant", d.v("d:0"), premier(cible));
                    // Both the cloud and the spell it carries strike an area: once each
                    d.egal("coups reçus en y marchant", d.v("coups:nuage"), coups(cible).size());
                }
                if (nom.startsWith("fire"))
                {
                    d.egal("fragilise : charges", d.v("coups:nuage"), vu(cible, "skill_tree_rpgs:fire_vulnerability").cumuls);
                    d.duree("fragilise pendant", d.v("temps:1|s"), vu(cible, "skill_tree_rpgs:fire_vulnerability").duree);
                    touches.clear();
                    recharger();
                    oublierEffets(cible);
                    cible.addEffect(new MobEffectInstance(effet("skill_tree_rpgs:fire_vulnerability"), 200));
                    distance = 6;
                }
                if (nom.startsWith("frost"))
                {
                    d.egal("gèle pendant (s)", d.v("temps:0|s"), vu(cible, "wizards:frozen").duree / 20.0, 0.2);
                    d.vrai("ne bouge plus", valeur(cible, VITESSE) <= 1e-6, dire(valeur(cible, VITESSE)));
                }
            });
            if (nom.startsWith("fire"))
            {
                lancer("wizards:fire_blast");
                attendre(10);
                faire(() -> d.egal("dégâts de feu subis en plus (%)", d.v("faiblesse:1|%"), 100 * (premier(cible) / coupDe("wizards:fire_blast", "d:0", d.niveau) - 1), 0.5));
            }
            debut(20);
            faire(this::roulade);
            finir(20);
            faire(() -> d.egal("durée du piège (s)", d.v("temps:nuage|s"), entites.keySet().stream().filter(n -> n.startsWith("spell_engine:")).mapToInt(this::vie).max().orElse(0) / 20.0, 1));
        }

        private void rouladeRecharge(final Dite d, final String sort)
        {
            debut(20);
            tirages(d, "recharge aussitôt " + sort, d.v("chance|%"), 250, () -> {
                enRecharge(sort);
                roulade();
            }, () -> !recharge(sort));
        }

        private void flechesJusqua(final Dite d, final BooleanSupplier arrive)
        {
            final boolean[] vu = new boolean[1];
            final IntPredicate gestes = gestes(build, 60);
            etapes.add(t -> {
                recharger();
                vu[0] = arrive.getAsBoolean();
                return vu[0] || gestes.test(t);
            });
            faire(() -> {
                attaquant.stopUsingItem();
                suivis.put(cible, neuf(cible));
                if (!vu[0])
                {
                    d.vrai("en tirant vraiment", false, "jamais en 60 flèches");
                }
            });
        }

        /** An enemy with half a heart, struck for good. */
        private void tuer(final int n)
        {
            faire(() -> {
                for (int i = 0; i < n; i++)
                {
                    final Mob proie = mannequin(0, 1.5);
                    mannequins.remove(proie);
                    proie.setHealth(1);
                    champ(LivingEntity.class, "attackStrengthTicker", attaquant, 100);
                    attaquant.attack(proie);
                }
            });
        }
    }
}
