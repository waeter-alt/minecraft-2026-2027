package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildLoan;
import fr.kodistan.interregne.arena.build.ArenaBuilds;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.SpellParameters;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCastInteractor;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.container.SpellContainerSource;
import net.spell_engine.internals.delivery.melee.Melee;
import net.spell_engine.internals.target.SpellTarget;
import net.spell_power.api.SpellDamageSource;
import net.spell_power.api.SpellSchools;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * What every build does to every other, measured, never judged (docs/oneshot/arenes-combat-conception.md, 9). Not part of
 * the suite: {@code ./gradlew runGameTestServer -Ptests=arenabuilddamage} only. Writes {@code arene-builds-degats.tsv} in
 * the GameTest folder, which {@code tools/essais_builds/tableau.py} turns into the report.
 * <p>
 * Each spell is cast through the very path of a player's key ({@code SpellCastInteractor.requestCast}, then the ticks of the
 * cast) by a player wearing the build, on a player wearing nothing who does not move; each blow is noted before armour and
 * takes no life. The same blows, same source and same strength, are then dealt to a player wearing each of the 32 outfits.
 * For each attacker one spell is also cast straight at a dressed target, as a check of that second step.
 * <p>
 * Chance is out: critical hits and evasion are neutralised (their odds are written down), and the builds' bonuses are
 * measured one by one in a part of their own. The swing of a melee spell is normally found by the caster's client: here
 * every strike of it is dealt.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBuildDamageTests
{
    private static final String NOM = "arenabuilddamagetests.coupspoureliminer";
    private static final Path SORTIE = Path.of("arene-builds-degats.tsv");

    private ArenaBuildDamageTests()
    {
    }

    @GameTestGenerator
    public static Collection<TestFunction> mesures()
    {
        final String voulus = System.getProperty("interregne.gametests", "");
        if (voulus.isEmpty() || !Pattern.compile(voulus, Pattern.CASE_INSENSITIVE).matcher(NOM).find())
        {
            return List.of();
        }
        return List.of(new TestFunction("arene_builds_degats", NOM, InterregneMod.MODID + ":empty", 2_000_000, 0L, true, helper -> new Banc(helper).partir()));
    }

    /** One blow: when, by what, its strength before armour, and what it takes from the life of the one it hits. */
    record Coup(int tick, DamageSource source, float brut, float net)
    {
        String type()
        {
            final String type = source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("?");
            return source.getDirectEntity() == source.getEntity() || source.getDirectEntity() == null ? type
              : type + "/" + BuiltInRegistries.ENTITY_TYPE.getKey(source.getDirectEntity().getType());
        }
    }

    /** Blows to deal again to every outfit; {@code fois}: how many times the gesture was made, to bring it back to one. */
    private record Mesure(ArenaBuild build, int niveau, String quoi, double distance, int fois, List<Coup> coups)
    {
        double brut()
        {
            return coups.stream().mapToDouble(Coup::brut).sum() / fois;
        }
    }

    interface Etape
    {
        /** @return true when over */
        boolean tick(int t);
    }

    /** Two players who fight and a third who stands by, on a platform of their own: {@link ArenaBuildEssaisTests} works on it too. */
    static class Banc
    {
        static final double[] DISTANCES = {2, 4.5, 8};
        static final int LIMITE = 1000;
        static final double[] FORCES = {0.75, 0.8, 0.9, 1, 1.2, 1.25, 1.4};
        static final ResourceLocation SANS_HASARD = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "essai_sans_hasard");
        static final List<String> HASARD = List.of("critical_strike:chance", "spell_power:critical_chance", "spell_engine:evasion_chance");
        /** Spells that act through the blows or the arrows that follow. */
        static final Set<String> SUITE = Set.of("archers:power_shot", "paladins:blessed_strikes", "paladins:battle_banner", "rogues:slice_and_dice", "rogues:shadow_step",
          "rogues:vanish", "rogues:charge", "rogues:shout", "rogues:throw", "rogues:last_stand");
        static final Set<String> PROTECTIONS = Set.of("wizards:frost_shield", "paladins:divine_protection", "rogues:last_stand", "paladins:levitate",
          "paladins:penance", "paladins:barrier");

        final GameTestHelper helper;
        final MinecraftServer server;
        final ServerLevel level;
        final Deque<Etape> etapes = new ArrayDeque<>();
        final List<String> lignes = new ArrayList<>();
        final List<Coup> coups = new ArrayList<>();
        final List<String> soins = new ArrayList<>();
        /** attacker, level, gesture → the distance that hurts most. */
        final Map<String, Mesure> meilleures = new LinkedHashMap<>();
        final Consumer<LivingIncomingDamageEvent> arrivee = this::arrivee;
        final Consumer<LivingDamageEvent.Pre> blessure = this::blessure;
        final Consumer<LivingHealEvent> soin = this::soin;
        final Consumer<ServerTickEvent.Post> tick = event -> avancer();
        final Vec3 centre;
        final ServerPlayer attaquant;
        final ServerPlayer cible;
        final ServerPlayer porteur;
        ServerPlayer visee;
        double distance = 4.5;
        float arrive;
        int horloge;
        int t;

        /** The names of the two teams: no two benches at work together may share them. */
        final String equipes;

        Banc(final GameTestHelper helper)
        {
            this(helper, "essai", 0);
        }

        /** @param ecart how far east of the test's place the platform stands */
        Banc(final GameTestHelper helper, final String equipes, final int ecart)
        {
            this.helper = helper;
            this.equipes = equipes;
            level = helper.getLevel();
            server = level.getServer();
            final BlockPos sol = helper.absolutePos(BlockPos.ZERO).atY(level.getMinBuildHeight() + 150).east(ecart);
            for (final BlockPos pos : BlockPos.betweenClosed(sol.offset(-34, 0, -34), sol.offset(34, 0, 34)))
            {
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
            }
            centre = Vec3.atBottomCenterOf(sol.above());
            attaquant = player(helper);
            cible = player(helper);
            porteur = player(helper);
            visee = cible;
            // Held awake: a few chunks away from the tests, arrows, traps and summons would stand still
            animer(true);
            List.of(attaquant, cible, porteur).forEach(joueur -> joueur.teleportTo(level, centre.x, centre.y, centre.z, 0, 0));
            equipe(equipes + "_a", attaquant);
            equipe(equipes + "_b", cible, porteur);
            server.setPvpAllowed(true);
            level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, server);
        }

        void equipe(final String nom, final ServerPlayer... joueurs)
        {
            final ServerScoreboard scores = server.getScoreboard();
            final PlayerTeam equipe = scores.getPlayerTeam(nom) != null ? scores.getPlayerTeam(nom) : scores.addPlayerTeam(nom);
            // As the camps of an arena: Spell Engine treats them as allies, not only as friends
            equipe.setAllowFriendlyFire(false);
            for (final ServerPlayer joueur : joueurs)
            {
                scores.addPlayerToTeam(joueur.getScoreboardName(), equipe);
                champ(ServerPlayer.class, "spawnInvulnerableTime", joueur, 0);
            }
        }

        static void champ(final Class<?> classe, final String nom, final Object objet, final int valeur)
        {
            try
            {
                final Field field = classe.getDeclaredField(nom);
                field.setAccessible(true);
                field.setInt(objet, valeur);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IllegalStateException(e);
            }
        }

        // -----------------------------------------------------------------------------------------------------------
        // The run

        void partir()
        {
            brancher();
            attaques();
        }

        /** Null while at work, empty when all went well. Said to the test at its own tick: thrown from an event it stops the server. */
        String fin;

        private void animer(final boolean oui)
        {
            final ChunkPos milieu = new ChunkPos(BlockPos.containing(centre));
            ChunkPos.rangeClosed(milieu, 4).forEach(pos -> level.setChunkForced(pos.x, pos.z, oui));
        }

        private boolean anime()
        {
            final ChunkPos milieu = new ChunkPos(BlockPos.containing(centre));
            return ChunkPos.rangeClosed(milieu, 3).allMatch(pos -> level.isPositionEntityTicking(pos.getMiddleBlockPosition(0)));
        }

        void brancher()
        {
            helper.startSequence().thenWaitUntil(() -> helper.assertTrue(fin != null, "pas fini")).thenExecute(() -> helper.assertTrue(fin.isEmpty(), fin)).thenSucceed();
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingIncomingDamageEvent.class, arrivee);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingDamageEvent.Pre.class, blessure);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingHealEvent.class, soin);
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, tick);
        }

        void attaques()
        {
            for (int niveau = 1; niveau <= ArenaBuild.NIVEAU_MAX; niveau++)
            {
                for (final ArenaBuild build : ArenaBuilds.all())
                {
                    attaquer(build, niveau);
                }
            }
            for (int niveau = 1; niveau <= ArenaBuild.NIVEAU_MAX; niveau++)
            {
                for (final ArenaBuild build : ArenaBuilds.all())
                {
                    habiller(porteur, build, niveau, List.of());
                    final int porte = niveau;
                    faire(() -> rejouer(build, porte));
                }
            }
            controler();
            for (int niveau = 1; niveau <= ArenaBuild.NIVEAU_MAX; niveau++)
            {
                for (final ArenaBuild build : ArenaBuilds.all())
                {
                    proteger(build, niveau);
                    bonus(build, niveau);
                }
            }
        }

        /** What the last tick of the server left, before everyone is put back in their place. */
        void observer()
        {
        }

        void avancer()
        {
            if (horloge == 0 && !anime())
            {
                return;
            }
            try
            {
                horloge++;
                observer();
                placer();
                for (final ServerPlayer joueur : List.of(attaquant, cible, porteur))
                {
                    joueur.doTick();
                    if (horloge % 20 == 0 && joueur.connection.getConnection().channel() instanceof EmbeddedChannel tuyau)
                    {
                        tuyau.releaseOutbound();
                    }
                }
                placer();
                while (!etapes.isEmpty())
                {
                    if (!etapes.getFirst().tick(t++))
                    {
                        return;
                    }
                    etapes.removeFirst();
                    t = 0;
                }
                finir();
                fin = "";
            }
            catch (final Exception | AssertionError e)
            {
                InterregneMod.LOGGER.error("Banc des builds", e);
                finir();
                fin = e.toString();
            }
        }

        void finir()
        {
            NeoForge.EVENT_BUS.unregister(arrivee);
            NeoForge.EVENT_BUS.unregister(blessure);
            NeoForge.EVENT_BUS.unregister(soin);
            NeoForge.EVENT_BUS.unregister(tick);
            // Nothing left above the ground: a town founded nearby levels what it finds there
            final BlockPos pied = BlockPos.containing(centre).below();
            for (final BlockPos pos : BlockPos.betweenClosed(pied.offset(-34, 0, -34), pied.offset(34, 12, 34)))
            {
                if (!level.getBlockState(pos).isAir())
                {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
            }
            animer(false);
            level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(true, server);
            for (final ServerPlayer joueur : List.of(attaquant, cible, porteur))
            {
                ArenaBuildLoan.clear(joueur);
                leave(joueur);
            }
            for (final String nom : List.of(equipes + "_a", equipes + "_b"))
            {
                server.getScoreboard().removePlayerTeam(server.getScoreboard().getPlayerTeam(nom));
            }
            ecrire();
        }

        void ecrire()
        {
            try
            {
                Files.write(SORTIE, lignes);
                InterregneMod.LOGGER.info("Banc des builds : {} lignes dans {}, {} ticks", lignes.size(), SORTIE.toAbsolutePath(), horloge);
            }
            catch (final IOException e)
            {
                throw new IllegalStateException(e);
            }
        }

        void noter(final Object... valeurs)
        {
            lignes.add(Arrays.stream(valeurs).map(v -> v instanceof Double || v instanceof Float ? String.format(Locale.ROOT, "%.3f", ((Number) v).doubleValue())
              : String.valueOf(v)).collect(Collectors.joining("\t")));
        }

        // -----------------------------------------------------------------------------------------------------------
        // What happens to the players

        boolean suivi(final Entity entity)
        {
            return entity == attaquant || entity == cible || entity == porteur;
        }

        void arrivee(final LivingIncomingDamageEvent event)
        {
            if (suivi(event.getEntity()))
            {
                arrive = event.getAmount();
            }
        }

        /** After armour, before the absorption hearts: noted, and no life taken. */
        void blessure(final LivingDamageEvent.Pre event)
        {
            if (suivi(event.getEntity()))
            {
                final float deja = event.getContainer().getReduction(DamageContainer.Reduction.INVULNERABILITY);
                coups.add(new Coup(t, event.getSource(), arrive - deja, event.getNewDamage()));
                event.setNewDamage(0);
            }
        }

        void soin(final LivingHealEvent event)
        {
            if (suivi(event.getEntity()))
            {
                soins.add((event.getEntity() == attaquant ? "soi:" : "cible:") + String.format(Locale.ROOT, "%.3f", event.getAmount()));
                event.setCanceled(true);
            }
        }

        /** Nobody moves: a mock player would fall, be pushed or teleported, with no client to answer. */
        void placer()
        {
            poser(attaquant, 0, 0, 0);
            poser(visee, 0, distance, 180);
            poser(visee == cible ? porteur : cible, 30, 0, 180);
        }

        void poser(final ServerPlayer joueur, final double x, final double z, final float angle)
        {
            joueur.absMoveTo(centre.x + x, centre.y, centre.z + z, angle, 0);
            joueur.setYHeadRot(angle);
            joueur.setYBodyRot(angle);
            joueur.setDeltaMovement(Vec3.ZERO);
            joueur.setOnGround(true);
            joueur.fallDistance = 0;
            joueur.getFoodData().setFoodLevel(20);
        }

        void faire(final Runnable geste)
        {
            etapes.add(t -> {
                geste.run();
                return true;
            });
        }

        void attendre(final int ticks)
        {
            etapes.add(t -> t >= ticks);
        }

        /** Nothing left of what came before: entities, effects, fire, cooldowns, cast in progress. */
        void nettoyer()
        {
            level.getEntitiesOfClass(Entity.class, new AABB(centre, centre).inflate(64), entity -> !(entity instanceof Player)).forEach(Entity::discard);
            for (final ServerPlayer joueur : List.of(attaquant, cible, porteur))
            {
                // Not removeAllEffects: the end of an effect (stealth) ends another one, which breaks its loop
                List.copyOf(joueur.getActiveEffects()).forEach(effet -> joueur.removeEffect(effet.getEffect()));
                sansHasard(joueur);
                joueur.clearFire();
                joueur.setAbsorptionAmount(0);
                joueur.setHealth(joueur == attaquant ? 10 : joueur.getMaxHealth());
                joueur.invulnerableTime = 0;
                joueur.stopUsingItem();
                final SpellCaster.Player lanceur = (SpellCaster.Player) joueur;
                lanceur.getInteractor().requestClear();
                lanceur.getCooldownManager().spellsOnCooldown().stream().toList().forEach(lanceur.getCooldownManager()::reset);
            }
            coups.clear();
            soins.clear();
        }

        static double valeur(final LivingEntity joueur, final String id)
        {
            final Holder<Attribute> attribut = BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(id)).orElse(null);
            return attribut == null || joueur.getAttribute(attribut) == null ? Double.NaN : joueur.getAttributeValue(attribut);
        }

        /** The build worn with these passives only, and chance put aside. */
        void habiller(final ServerPlayer joueur, final ArenaBuild build, final int niveau, final List<String> passifs)
        {
            faire(() -> {
                ArenaBuildLoan.apply(joueur, build, niveau);
                // The key stays there: ArenaBuildLoan.tick does not put the build's own list back
                ((SpellContainerSource.Owner) joueur).serverSideSpellContainers()
                  .put(ArenaBuildLoan.CLE, new SpellContainer(SpellContainer.ContentType.NONE, "", "", 0, passifs));
                SpellContainerSource.setDirtyServerSide(joueur);
                for (final String id : HASARD)
                {
                    instance(joueur, id).removeModifier(SANS_HASARD);
                }
            });
            attendre(3);
            faire(() -> sansHasard(joueur));
        }

        /** Critical hits and evasion back to none, whatever the outfit gives. */
        static void sansHasard(final ServerPlayer joueur)
        {
            for (final String id : HASARD)
            {
                final AttributeInstance instance = instance(joueur, id);
                instance.removeModifier(SANS_HASARD);
                instance.addTransientModifier(new AttributeModifier(SANS_HASARD, instance.getAttribute().value().getDefaultValue() / instance.getValue() - 1,
                  AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }

        static AttributeInstance instance(final ServerPlayer joueur, final String id)
        {
            return joueur.getAttribute(BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(id)).orElseThrow(() -> new GameTestAssertException("attribut absent : " + id)));
        }

        /** The improvements of the spells, without the bonuses. */
        static List<String> modificateurs(final ArenaBuild build, final int niveau)
        {
            final List<String> prets = new ArrayList<>(build.prets(niveau));
            prets.removeAll(passifs(build, niveau));
            return prets;
        }

        static List<String> passifs(final ArenaBuild build, final int niveau)
        {
            return build.prets(niveau).stream().filter(id -> id.contains("_passive_")).toList();
        }

        Holder<Spell> sort(final String id)
        {
            return SpellRegistry.from(level).getHolder(ResourceLocation.parse(id)).orElseThrow(() -> new GameTestAssertException("sort absent : " + id));
        }

        // -----------------------------------------------------------------------------------------------------------
        // Blows, arrows, spells

        void frapper()
        {
            champ(LivingEntity.class, "attackStrengthTicker", attaquant, 100);
            visee.invulnerableTime = 0;
            attaquant.attack(visee);
        }

        /** {@code fois} arrows at full draw, or blows at full strength; true when the last one has landed. */
        IntPredicate gestes(final ArenaBuild build, final int fois)
        {
            return gestes(build, fois, 60);
        }

        /** @param bande how long the bow is drawn */
        IntPredicate gestes(final ArenaBuild build, final int fois, final int bande)
        {
            final boolean arc = build.classe().fleches > 0;
            final int pas = arc ? bande + 20 : 12;
            return t -> {
                if (t / pas >= fois)
                {
                    return true;
                }
                if (arc && t % pas == 0)
                {
                    if (attaquant.getInventory().items.stream().noneMatch(stack -> stack.is(Items.ARROW)))
                    {
                        throw new GameTestAssertException(build.id() + " : plus de flèches");
                    }
                    attaquant.getInventory().items.stream().filter(stack -> stack.is(Items.ARROW)).forEach(stack -> stack.setCount(64));
                    attaquant.startUsingItem(InteractionHand.MAIN_HAND);
                }
                else if (arc && t % pas == bande)
                {
                    attaquant.releaseUsingItem();
                }
                else if (!arc && t % pas == 1)
                {
                    frapper();
                }
                return false;
            };
        }

        void attaquer(final ArenaBuild build, final int niveau)
        {
            faire(() -> {
                visee = cible;
                attaquant.getInventory().clearContent();
            });
            // The odds first, as the build gives them
            faire(() -> {
                ArenaBuildLoan.apply(attaquant, build, niveau);
                HASARD.forEach(id -> instance(attaquant, id).removeModifier(SANS_HASARD));
            });
            attendre(3);
            faire(() -> noter("TENUE", build.id(), niveau, valeur(attaquant, "minecraft:generic.armor"), valeur(attaquant, "minecraft:generic.armor_toughness"),
              (double) attaquant.getMaxHealth(), valeur(attaquant, "minecraft:generic.attack_damage"), valeur(attaquant, "minecraft:generic.attack_speed"),
              valeur(attaquant, "critical_strike:chance"), valeur(attaquant, "critical_strike:damage"), valeur(attaquant, "spell_power:critical_chance"),
              valeur(attaquant, "spell_power:critical_damage"), valeur(attaquant, "spell_engine:evasion_chance")));
            habiller(attaquant, build, niveau, modificateurs(build, niveau));
            final int fois = build.classe().fleches > 0 ? 20 : 3;
            faire(() -> {
                distance = build.classe().fleches > 0 ? 8 : 2;
                nettoyer();
            });
            final IntPredicate gestes = gestes(build, fois);
            etapes.add(gestes::test);
            faire(() -> garder(new Mesure(build, niveau, "arme", distance, fois, List.copyOf(coups))));
            for (final String id : build.sorts())
            {
                for (final double loin : DISTANCES)
                {
                    lancer(build, id, loin, () -> cible, lance -> {
                        final Mesure mesure = new Mesure(build, niveau, id, loin, 1, List.copyOf(coups));
                        noter("SORT", build.id(), niveau, id, loin, lance.parti ? "parti" : "PAS PARTI", lance.fin, lance.recharge, coups.size(), mesure.brut(),
                          liste(coups), String.join(" ", soins), lance.effets);
                        garder(mesure);
                    });
                }
                if (SUITE.contains(id))
                {
                    suite(build, niveau, id);
                }
            }
        }

        void garder(final Mesure mesure)
        {
            final String cle = mesure.build().id() + " " + mesure.niveau() + " " + mesure.quoi();
            if (!meilleures.containsKey(cle) || mesure.brut() > meilleures.get(cle).brut() + 1e-3)
            {
                meilleures.put(cle, mesure);
            }
        }

        static String liste(final List<Coup> coups)
        {
            return coups.stream().map(coup -> String.format(Locale.ROOT, "%d:%s:%.3f:%.3f", coup.tick(), coup.type(), coup.brut(), coup.net())).collect(Collectors.joining(" "));
        }

        static final class Lance
        {
            boolean parti;
            /** How full a charged spell is when let go. */
            double relache = 1;
            /** Tick when the cast was over. */
            int fin = -1;
            double recharge;
            int dernier;
            String effets = "";
            List<Melee.AttackContext> frappes = List.of();
        }

        /** Casts a spell as its key does, at a target that stands still, and waits until nothing of it is left. */
        void lancer(final ArenaBuild build, final String id, final double loin, final Supplier<ServerPlayer> qui, final Consumer<Lance> apres)
        {
            final Lance lance = new Lance();
            faire(() -> {
                visee = qui.get();
                distance = loin;
            });
            attendre(1);
            faire(this::nettoyer);
            etapes.add(t -> incanter(id, lance, t) && calme(lance, t));
            faire(() -> {
                apres.accept(lance);
                nettoyer();
            });
        }

        /** @return true once the cast itself is over */
        boolean incanter(final String id, final Lance lance, final int t)
        {
            final Holder<Spell> sort = sort(id);
            final ResourceLocation nom = ResourceLocation.parse(id);
            final SpellCastInteractor geste = ((SpellCaster.Player) attaquant).getInteractor();
            attaquant.setHealth(10);
            if (t == 0)
            {
                lance.recharge = SpellParameters.getCooldownDuration(attaquant, sort);
                lance.frappes = frappes(sort);
                geste.requestCast(nom, vise(sort));
                lance.parti = geste.process() != null || SpellParameters.isInstantCast(sort, attaquant);
            }
            final SpellCast.Process process = geste.process();
            if (process != null && lance.fin < 0)
            {
                // The client says at each tick whom it aims at, and lets a charged spell go when it is full
                geste.submitTargets(nom, vise(sort));
                if (SpellCast.Mode.from(sort.value()) == SpellCast.Mode.CHARGED && process.progress(level.getGameTime()).ratio() >= lance.relache)
                {
                    geste.requestEnd(nom, vise(sort));
                }
                return false;
            }
            if (lance.fin < 0)
            {
                lance.fin = t;
                lance.dernier = t;
            }
            final int apres = t - lance.fin;
            if (apres == 2)
            {
                lance.effets = effets(attaquant) + " | " + effets(visee);
            }
            if (apres % 4 == 3 && apres / 4 < lance.frappes.size())
            {
                visee.invulnerableTime = 0;
                Melee.performAttackAgainstTargets(attaquant, lance.frappes.get(apres / 4), new int[] {visee.getId()});
                lance.dernier = t;
            }
            return true;
        }

        SpellCast.TargetSnapshot vise(final Holder<Spell> sort)
        {
            return SpellCast.TargetSnapshot.of(SpellTarget.findTargets(attaquant, sort, SpellTarget.SearchResult.empty(), true));
        }

        /** Every strike of a melee spell, channel included, in order. */
        List<Melee.AttackContext> frappes(final Holder<Spell> sort)
        {
            final Spell spell = sort.value();
            if (spell.deliver == null || spell.deliver.type != Spell.Delivery.Type.MELEE)
            {
                return List.of();
            }
            final List<Melee.AttackContext> frappes = new ArrayList<>();
            final boolean canalise = SpellParameters.isChanneled(spell);
            final int passes = canalise ? SpellParameters.channelTicks(attaquant, sort) : 1;
            for (int i = 0; i < passes; i++)
            {
                final List<Spell.Delivery.Melee.Attack> attaques = spell.deliver.melee.attacks;
                for (final Melee.Attack attaque : Melee.createMeleeAttacks(attaquant, canalise ? List.of(attaques.get(i % attaques.size())) : attaques, sort, 1, null))
                {
                    for (int j = 0; j <= (attaque.additional_hits_on_same_target() ? attaque.additional_strikes() : 0); j++)
                    {
                        frappes.add(attaque.context());
                    }
                }
            }
            return frappes;
        }

        static String effets(final LivingEntity joueur)
        {
            return joueur.getActiveEffects().stream().map(effet -> effet.getEffect().getRegisteredName() + "×" + (effet.getAmplifier() + 1) + "/" + effet.getDuration())
                     .sorted().collect(Collectors.joining(","));
        }

        /** Three seconds without a blow, no projectile, cloud nor summon left, nobody burning. */
        boolean calme(final Lance lance, final int t)
        {
            if (!coups.isEmpty())
            {
                lance.dernier = Math.max(lance.dernier, coups.getLast().tick());
            }
            if (t >= LIMITE)
            {
                lance.effets += " | LIMITE ATTEINTE";
                return true;
            }
            return t > lance.dernier + repos() && !visee.isOnFire() && visee.getActiveEffects().stream().noneMatch(Banc::blesse)
              && level.getEntitiesOfClass(Entity.class, new AABB(centre, centre).inflate(48), entity -> !(entity instanceof Player) && !(entity instanceof AbstractArrow) && !suivi(entity)).isEmpty();
        }

        int repos()
        {
            return 60;
        }

        static boolean blesse(final MobEffectInstance effet)
        {
            return List.of("spell_engine:bleed", "minecraft:poison").contains(effet.getEffect().getRegisteredName());
        }

        /** The blows or arrows that follow a spell which strengthens them. */
        void suite(final ArenaBuild build, final int niveau, final String id)
        {
            final Lance lance = new Lance();
            faire(() -> {
                visee = cible;
                distance = build.classe().fleches > 0 ? 8 : 2;
            });
            attendre(1);
            faire(this::nettoyer);
            etapes.add(t -> incanter(id, lance, t) && t > lance.fin + 25);
            faire(() -> {
                lance.effets = effets(attaquant) + " | " + effets(visee);
                coups.clear();
            });
            final IntPredicate gestes = gestes(build, build.classe().fleches > 0 ? 5 : 8);
            etapes.add(gestes::test);
            faire(() -> {
                noter("SUITE", build.id(), niveau, id, liste(coups), lance.effets);
                nettoyer();
            });
        }

        // -----------------------------------------------------------------------------------------------------------
        // The same blows on every outfit

        void rejouer(final ArenaBuild build, final int niveau)
        {
            sansHasard(porteur);
            for (final Mesure mesure : List.copyOf(meilleures.values()))
            {
                if (!mesure.coups().isEmpty())
                {
                    noter("DEGATS", mesure.build().id(), mesure.niveau(), mesure.quoi(), mesure.distance(), build.id(), niveau, recus(mesure), mesure.brut(),
                      mesure.coups().size() / (double) mesure.fois(), mortel);
                }
                if (mesure.quoi().equals("arme"))
                {
                    arme(mesure, build, niveau);
                }
            }
        }

        /** Each arrow as it was; for the other weapons one blow at every strength Better Combat gives the blows of a combo. */
        void arme(final Mesure mesure, final ArenaBuild build, final int niveau)
        {
            final boolean arc = mesure.build().classe().fleches > 0;
            final List<Coup> donnes = arc ? mesure.coups() : Arrays.stream(FORCES)
              .mapToObj(force -> new Coup(0, mesure.coups().getFirst().source(), (float) (mesure.coups().getFirst().brut() * force), 0)).toList();
            for (int i = 0; i < donnes.size(); i++)
            {
                coups.clear();
                porteur.invulnerableTime = 0;
                porteur.hurt(donnes.get(i).source(), donnes.get(i).brut());
                noter("ARME", mesure.build().id(), mesure.niveau(), build.id(), niveau, arc ? "fleche" : FORCES[i], donnes.get(i).brut(),
                  coups.stream().mapToDouble(Coup::net).sum());
            }
            coups.clear();
        }

        /** The blow of the cast and its tick at which a target with all its life, not healed, falls; "-" if one cast is not enough. */
        String mortel = "-";

        double recus(final Mesure mesure)
        {
            coups.clear();
            for (final Coup coup : mesure.coups())
            {
                porteur.invulnerableTime = 0;
                porteur.hurt(coup.source(), coup.brut());
            }
            if (coups.size() != mesure.coups().size())
            {
                noter("ECART", mesure.build().id(), mesure.niveau(), mesure.quoi(), "coups rejoués " + coups.size() + " sur " + mesure.coups().size());
            }
            mortel = "-";
            double cumul = 0;
            for (int i = 0; i < coups.size() && mesure.fois() == 1 && mortel.equals("-"); i++)
            {
                cumul += coups.get(i).net();
                if (cumul >= porteur.getMaxHealth())
                {
                    mortel = i + 1 + "/" + mesure.coups().get(i).tick();
                }
            }
            final double total = coups.stream().mapToDouble(Coup::net).sum() / mesure.fois();
            coups.clear();
            return total;
        }

        /** The strongest spell of each attacker cast for real at a dressed target: what it takes must be what was dealt again. */
        void controler()
        {
            final List<ArenaBuild> builds = List.copyOf(ArenaBuilds.all());
            for (int i = 0; i < builds.size(); i++)
            {
                final ArenaBuild build = builds.get(i);
                final ArenaBuild contre = builds.get((i + 5) % builds.size());
                habiller(attaquant, build, 1, modificateurs(build, 1));
                habiller(porteur, contre, 1, List.of());
                final Etape[] prochaines = new Etape[1];
                faire(() -> {
                    final Mesure forte = meilleures.values().stream().filter(m -> m.build() == build && m.niveau() == 1 && !m.quoi().equals("arme"))
                                           .max(Comparator.comparingDouble(Mesure::brut)).orElseThrow();
                    final double attendu = recus(forte);
                    final Lance lance = new Lance();
                    visee = porteur;
                    distance = forte.distance();
                    placer();
                    nettoyer();
                    prochaines[0] = t -> {
                        if (!(incanter(forte.quoi(), lance, t) && calme(lance, t)))
                        {
                            return false;
                        }
                        noter("CONTROLE", build.id(), forte.quoi(), contre.id(), attendu, coups.stream().mapToDouble(Coup::net).sum());
                        nettoyer();
                        visee = cible;
                        return true;
                    };
                });
                etapes.add(t -> prochaines[0].tick(t));
            }
        }

        // -----------------------------------------------------------------------------------------------------------
        // Protections and bonuses, apart

        /** Ten blows of 10 before armour on the build's player, a blow or a spell, one every 11 ticks. */
        IntPredicate encaisser(final boolean magie, final int fois)
        {
            return t -> {
                if (t % 11 == 1)
                {
                    attaquant.invulnerableTime = 0;
                    attaquant.hurt(magie ? SpellDamageSource.create(SpellSchools.ARCANE, visee) : visee.damageSources().playerAttack(visee), 10);
                }
                return t >= 11 * fois;
            };
        }

        void proteger(final ArenaBuild build, final int niveau)
        {
            habiller(attaquant, build, niveau, modificateurs(build, niveau));
            final List<String> essais = new ArrayList<>(List.of("sans"));
            build.sorts().stream().filter(PROTECTIONS::contains).forEach(essais::add);
            for (final String id : essais)
            {
                for (final boolean magie : new boolean[] {false, true})
                {
                    final Lance lance = new Lance();
                    faire(() -> {
                        visee = cible;
                        distance = 4.5;
                        placer();
                        nettoyer();
                    });
                    if (!id.equals("sans"))
                    {
                        etapes.add(t -> incanter(id, lance, t) && t > lance.fin + 20);
                    }
                    final float[] coeurs = new float[1];
                    faire(() -> {
                        coeurs[0] = attaquant.getAbsorptionAmount();
                        lance.effets = effets(attaquant);
                        coups.clear();
                    });
                    final IntPredicate coupsRecus = encaisser(magie, id.equals("sans") ? 1 : 10);
                    etapes.add(coupsRecus::test);
                    faire(() -> noter("PROTECTION", build.id(), niveau, id, magie ? "sort" : "coup", liste(coups.stream().filter(c -> c.type().equals(magie ? "spell_power:arcane" : "minecraft:player_attack")).toList()), coeurs[0], lance.effets));
                }
            }
        }

        /** Each bonus fired once, alone: what it does by itself, then to the next blow given and to the next three taken. */
        void bonus(final ArenaBuild build, final int niveau)
        {
            for (final String id : passifs(build, niveau))
            {
                habiller(attaquant, build, niveau, List.of(id));
                faire(() -> {
                    visee = cible;
                    distance = 1.5;
                    placer();
                    nettoyer();
                });
                final StringBuilder direct = new StringBuilder();
                etapes.add(t -> {
                    if (t == 0)
                    {
                        final Holder<Spell> sort = sort(id);
                        final Spell.Trigger declencheur = sort.value().passive.triggers.getFirst();
                        final boolean surEnnemi = declencheur.target_override == null
                          && Set.of(Spell.Trigger.Type.SPELL_IMPACT_SPECIFIC, Spell.Trigger.Type.MELEE_IMPACT, Spell.Trigger.Type.ARROW_IMPACT).contains(declencheur.type);
                        final SpellTarget.SearchResult vers = sort.value().target.type == Spell.Target.Type.FROM_TRIGGER ? SpellTarget.SearchResult.of(surEnnemi ? cible : attaquant)
                          : SpellTarget.findTargets(attaquant, sort, SpellTarget.SearchResult.empty(), true);
                        SpellExecution.performSpell(level, attaquant, sort, vers, SpellCast.Action.TRIGGER, 1);
                    }
                    return t >= 25;
                });
                faire(() -> {
                    direct.append(liste(coups)).append('\t').append(String.join(" ", soins)).append('\t').append(effets(attaquant)).append(" | ").append(effets(cible));
                    coups.clear();
                    if (build.classe().fleches == 0)
                    {
                        frapper();
                    }
                });
                attendre(2);
                faire(() -> {
                    direct.append('\t').append(liste(coups));
                    coups.clear();
                });
                final IntPredicate recus = encaisser(false, 3);
                etapes.add(recus::test);
                faire(() -> {
                    noter("BONUS", build.id(), niveau, id, direct, liste(coups), SpellParameters.getCooldownDuration(attaquant, sort(id)));
                    nettoyer();
                });
                // « Tromper la mort » protects a little longer than its effect
                attendre(60);
            }
        }
    }
}
