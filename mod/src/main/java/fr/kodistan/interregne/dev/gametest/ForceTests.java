package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.ai.combat.CombatAIStates;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateStateMachine;
import com.minecolonies.api.entity.mobs.RaiderMobUtils;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.entity.ai.workers.guard.KnightCombatAI;
import com.minecolonies.core.entity.ai.workers.guard.RangerCombatAI;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.garrison.GarrisonStats;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.AllyAid;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.DefenseVille;
import fr.kodistan.interregne.war.EntArcher;
import fr.kodistan.interregne.war.EntLegionnaire;
import fr.kodistan.interregne.war.Force;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Same level, same strength ({@link Force}): what a blow really takes from the other, both ways, at the five levels and for an
 * ally's contingent; and the level 3 and 5 bonuses, which reach the enemies and nobody else. The blows are those of the real
 * classes: {@code EntLegionnaire.doHurtTarget} on one side, MineColonies' guard AIs with our mixins on the other.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ForceTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final int FORCE = 12;
    private static final int LOIN = 240;
    /** An arrow's speed some ten blocks away. */
    private static final double VITESSE = 1.5;

    private ForceTests()
    {
    }

    /** One town, its tower and both schools, on flat ground kept loaded. */
    private static final class Terrain
    {
        final GameTestHelper helper;
        final ServerLevel level;
        final MinecraftServer server;
        final ServerPlayer defenseur;
        final IColony ville;
        final List<IBuilding> ecoles = new ArrayList<>();
        final List<IColony> autres = new ArrayList<>();
        final List<ServerPlayer> joueurs = new ArrayList<>();

        Terrain(final GameTestHelper helper, final String nom)
        {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(LOIN - 60, 1, -20)), helper.absolutePos(new BlockPos(LOIN + 20, 1, 60))))
            {
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
            defenseur = joueur("force_d", new BlockPos(LOIN - 2, 2, 39));
            ville = AdminTests.town(helper, defenseur, nom + " " + NEXT.get(), new BlockPos(LOIN, 2, 40));
            // A tower holds one guard
            for (int i = 0; i < 4; i++)
            {
                hutte(ModBlocks.blockHutGuardTower, "military/guardtower1.blueprint", new BlockPos(LOIN - 10 - 12 * i, 2, 44));
            }
            ecoles.add(hutte(ModBlocks.blockHutCombatAcademy, "military/combatacademy1.blueprint", new BlockPos(LOIN - 10, 2, 50)));
            ecoles.add(hutte(ModBlocks.blockHutArchery, "military/archery1.blueprint", new BlockPos(LOIN - 10, 2, 56)));
            forcer(true);
        }

        private IBuilding hutte(final AbstractBlockHut<?> bloc, final String plan, final BlockPos rel)
        {
            final BlockPos pos = helper.absolutePos(rel);
            level.setBlock(pos, bloc.defaultBlockState(), Block.UPDATE_ALL);
            final AbstractTileEntityColonyBuilding hutte = (AbstractTileEntityColonyBuilding) level.getBlockEntity(pos);
            hutte.setStructurePack(StructurePacks.getStructurePack("Minecolonies Original"));
            hutte.setBlueprintPath(plan);
            final IBuilding batiment = ville.getBuildingManager().addNewBuilding(hutte, level);
            batiment.setBuildingLevel(1);
            return batiment;
        }

        ServerPlayer joueur(final String nom, final BlockPos rel)
        {
            final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom + NEXT.incrementAndGet()));
            poser(player, rel);
            player.setGameMode(GameType.SURVIVAL);
            joueurs.add(player);
            return player;
        }

        void poser(final Entity qui, final BlockPos rel)
        {
            final BlockPos at = helper.absolutePos(rel);
            qui.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        }

        private void forcer(final boolean oui)
        {
            final int cx = ville.getCenter().getX() >> 4;
            final int cz = ville.getCenter().getZ() >> 4;
            for (int dx = -FORCE; dx <= FORCE; dx++)
            {
                for (int dz = -FORCE; dz <= FORCE; dz++)
                {
                    level.setChunkForced(cx + dx, cz + dz, oui);
                }
            }
        }

        void ranger()
        {
            for (final IColony[] camps : WarAssaults.running())
            {
                WarAssaults.recall(camps[0], camps[1].getID());
            }
            autres.add(ville);
            for (final IColony each : autres)
            {
                Wars.get(server).removeColony(each.getID());
                IColonyManager.getInstance().deleteColonyByWorld(each.getID(), false, level);
            }
            joueurs.forEach(ArenaSessionTests::leave);
            forcer(false);
        }

        void etape(final Runnable corps)
        {
            try
            {
                corps.run();
            }
            catch (final RuntimeException e)
            {
                ranger();
                throw e;
            }
        }

        EntityCitizen garde(final int arme, final int niveau)
        {
            final ICitizenData data = Garrison.enlistGuest(server, ville, arme, niveau);
            helper.assertTrue(data != null, "aucun garde recruté");
            return entite(data);
        }

        EntityCitizen entite(final ICitizenData data)
        {
            final EntityCitizen entite = (EntityCitizen) data.getEntity().orElse(null);
            helper.assertTrue(entite != null, "habitant absent du monde");
            entite.setNoAi(true);
            return entite;
        }

        /** Side by side in the open, {@code dx} blocks apart. */
        void face(final Entity un, final Entity autre, final int dx)
        {
            poser(un, new BlockPos(LOIN - 30, 2, 20));
            poser(autre, new BlockPos(LOIN - 30 + dx, 2, 20));
        }
    }

    @GameTest(template = "empty", batch = "force_egale", timeoutTicks = 800)
    public static void memeNiveauMemeForceDansLesDeuxSens(final GameTestHelper helper)
    {
        final Terrain t = new Terrain(helper, "Force");
        final EntityCitizen[] gardes = new EntityCitizen[2];
        final AssaultTroop[] troupes = new AssaultTroop[2];
        final IColony[] aidante = new IColony[1];
        helper.runAfterDelay(70, () -> t.etape(() -> {
            gardes[0] = t.garde(Garrison.LEGIONNAIRE, 1);
            gardes[1] = t.garde(Garrison.ARCHERE, 1);
            // The town against itself, like /war assault: no war to declare
            final String refus = WarAssaults.launch(t.level, t.ville, t.ville, null, 1, 1);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            for (final AssaultTroop troupe : WarAssaults.troopsOf(t.ville))
            {
                troupes[troupe instanceof EntArcher ? 1 : 0] = troupe;
            }
        }));
        helper.runAfterDelay(75, () -> t.etape(() -> {
            for (final AssaultTroop troupe : troupes)
            {
                troupe.setNoAi(true);
            }
        }));
        // A raider just come is invulnerable a moment (MineColonies)
        helper.runAfterDelay(200, () -> t.etape(() -> {
            for (int niveau = 1; niveau <= AssaultTroop.MAX_LEVEL; niveau++)
            {
                for (final IBuilding ecole : t.ecoles)
                {
                    ecole.setBuildingLevel(niveau);
                }
                for (int arme = 0; arme < 2; arme++)
                {
                    egaux(t, troupes[arme], gardes[arme], arme, niveau, "garde");
                }
            }
            // An ally's contingent, level 5, in a town whose schools are at level 1
            t.ecoles.forEach(ecole -> ecole.setBuildingLevel(1));
            aidante[0] = AdminTests.town(helper, t.joueur("force_a", new BlockPos(1, 2, 1)), "Aidante " + NEXT.get(), new BlockPos(2, 2, 2));
            t.autres.add(aidante[0]);
            final AllyAid aide = AllyAid.get(t.server);
            aide.refill(aidante[0].getID(), t.ville.getID(), true, prix -> true);
            final ICitizenData[] venus = new ICitizenData[2];
            aide.engage(t.ville.getID(), aidant -> aidant == aidante[0].getID(), (aidant, arme) -> {
                if (venus[arme] != null)
                {
                    return null;
                }
                venus[arme] = Garrison.enlistGuest(t.server, t.ville, arme, 5);
                return venus[arme] == null ? null : new AllyAid.Guest(aidant, venus[arme].getId(), venus[arme].getUUID(), arme);
            });
            for (int arme = 0; arme < 2; arme++)
            {
                helper.assertTrue(venus[arme] != null && AllyAid.isGuest(venus[arme]), "contingent non reconnu");
                egaux(t, troupes[arme], t.entite(venus[arme]), arme, 5, "contingent");
            }
            aide.forget(aidante[0].getID(), t.ville.getID());
            t.ranger();
            helper.succeed();
        }));
    }

    private static void egaux(final Terrain t, final AssaultTroop troupe, final EntityCitizen garde, final int arme, final int niveau, final String qui)
    {
        final GameTestHelper helper = t.helper;
        final String ou = (arme == Garrison.ARCHERE ? "archère" : "légionnaire") + " niveau " + niveau + " contre " + qui + " : ";
        GarrisonStats.pretAuCombat(t.server, t.ville, garde.getCitizenData());
        troupe.setTroopLevel(niveau);
        helper.assertTrue(Force.niveau(garde.getCitizenData()) == niveau, ou + "le garde se bat au niveau " + Force.niveau(garde.getCitizenData()));
        egal(helper, troupe.getMaxHealth(), garde.getMaxHealth(), ou + "PV");
        egal(helper, troupe.getAttributeValue(Attributes.ARMOR), garde.getAttributeValue(Attributes.ARMOR), ou + "armure");
        egal(helper, troupe.getAttributeValue(Attributes.ARMOR_TOUGHNESS), garde.getAttributeValue(Attributes.ARMOR_TOUGHNESS), ou + "robustesse");
        t.face(troupe, garde, arme == Garrison.ARCHERE ? 10 : 1);
        final float prisAuGarde;
        final float prisALaTroupe;
        if (arme == Garrison.LEGIONNAIRE)
        {
            prisAuGarde = perdu(garde, () -> ((EntLegionnaire) troupe).doHurtTarget(garde));
            prisALaTroupe = perdu(troupe, () -> frapper(garde, troupe));
        }
        else
        {
            final Force.Fleche aller = Force.fleche(troupe, garde, niveau);
            helper.assertTrue(aller.getBaseDamage() == troupe.getAttributeValue(RaiderMobUtils.MOB_ATTACK_DAMAGE), ou + "flèche de la troupe");
            final Force.Fleche retour = tirer(garde, troupe);
            helper.assertTrue(aller.isOnFire() == niveau >= 5 && retour.isOnFire() == niveau >= 5, ou + "flèches enflammées au niveau 5 seulement");
            prisAuGarde = perdu(garde, () -> arriver(aller, garde));
            prisALaTroupe = perdu(troupe, () -> arriver(retour, troupe));
            egal(helper, portee(garde, troupe), Force.portee(niveau, troupe, garde), ou + "portée");
            helper.assertTrue(garde.isOnFire() == niveau >= 5 && troupe.isOnFire() == niveau >= 5, ou + "brûlure d'un seul côté");
            if (niveau >= 5)
            {
                final var feu = t.level.damageSources().onFire();
                for (int i = 0; i < 3; i++)
                {
                    egal(helper, perdu(troupe, () -> troupe.hurt(feu, 1)), perdu(garde, () -> garde.hurt(feu, 1)), ou + "brûlure " + i);
                }
            }
            garde.clearFire();
            troupe.clearFire();
        }
        InterregneMod.LOGGER.info("[force] {}PV {}, armure {}, perdu par coup : garde {}, troupe {}", ou, garde.getMaxHealth(), garde.getAttributeValue(Attributes.ARMOR),
          prisAuGarde, prisALaTroupe);
        helper.assertTrue(prisAuGarde > 0, ou + "coup sans effet");
        egal(helper, prisALaTroupe, prisAuGarde, ou + "vie perdue par coup");
    }

    @GameTest(template = "empty", batch = "force_bonus", timeoutTicks = 1200)
    public static void lesBonusNAtteignentQueLesEnnemis(final GameTestHelper helper)
    {
        final Terrain t = new Terrain(helper, "Bonus");
        final ServerPlayer attaquant = t.joueur("force_a", new BlockPos(1, 2, 1));
        final ServerPlayer allie = t.joueur("force_c", new BlockPos(1, 2, 120));
        final IColony a = AdminTests.town(helper, attaquant, "Bonus A " + NEXT.get(), new BlockPos(2, 2, 2));
        final IColony c = AdminTests.town(helper, allie, "Bonus C " + NEXT.get(), new BlockPos(2, 2, 122));
        t.autres.add(a);
        t.autres.add(c);
        final EntityCitizen[] gens = new EntityCitizen[3];
        final List<AssaultTroop> troupes = new ArrayList<>();
        // Out of everyone's reach: with him, the guard sent home below is not half of the garrison, and the other one holds his ground
        final EntityCitizen[] tiers = new EntityCitizen[1];
        helper.runAfterDelay(70, () -> t.etape(() -> {
            gens[0] = t.garde(Garrison.LEGIONNAIRE, 1);
            gens[1] = t.garde(Garrison.LEGIONNAIRE, 1);
            tiers[0] = t.garde(Garrison.LEGIONNAIRE, 1);
            tiers[0].setNoAi(true);
            final ICitizenData habitant = t.ville.getCitizenManager().createAndRegisterCivilianData();
            t.ville.getCitizenManager().spawnOrCreateCivilian(habitant, t.level, helper.absolutePos(new BlockPos(LOIN - 4, 2, 44)), true);
            gens[2] = t.entite(habitant);
            t.ecoles.forEach(ecole -> ecole.setBuildingLevel(5));
            GuerreEssai.ouvrir(t.server, a, t.ville);
            final String refus = WarAssaults.launch(t.level, a, t.ville, null, 2);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            troupes.addAll(WarAssaults.troopsOf(t.ville));
        }));
        helper.runAfterDelay(75, () -> t.etape(() -> troupes.forEach(troupe -> {
            troupe.setNoAi(true);
            troupe.setTroopLevel(5);
        })));
        helper.runAfterDelay(200, () -> t.etape(() -> {
            final Alliances alliances = Alliances.get(t.server);
            GarrisonStats.pretAuCombat(t.server, t.ville, gens[0].getCitizenData());
            GarrisonStats.pretAuCombat(t.server, t.ville, gens[1].getCitizenData());
            final EntLegionnaire troupe = (EntLegionnaire) troupes.get(0);
            final EntityCitizen garde = gens[0];

            // The troop strikes: its own player, his ally, a townsman and the other troop stand as close as the two enemies
            alliances.doPropose(a.getID(), c.getID());
            alliances.doAccept(c.getID(), a.getID());
            helper.assertTrue(alliances.areAllied(a.getID(), c.getID()), "alliance de l'attaquante non signée");
            final List<LivingEntity> autour = List.of(gens[1], t.defenseur, attaquant, allie, gens[2], troupes.get(1));
            autour(t, troupe, garde, autour, () -> troupe.doHurtTarget(garde), 2, "troupe");
            // Level 2: the target alone
            troupe.setTroopLevel(2);
            autour(t, troupe, garde, autour, () -> troupe.doHurtTarget(garde), 0, "troupe de niveau 2");
            troupe.setTroopLevel(5);

            // The guard strikes: his players, their ally, a townsman and the other guard are spared
            alliances.doBreak(a.getID(), c.getID());
            alliances.doPropose(t.ville.getID(), c.getID());
            alliances.doAccept(c.getID(), t.ville.getID());
            helper.assertTrue(alliances.areAllied(t.ville.getID(), c.getID()), "alliance de la défenseure non signée");
            autour(t, garde, troupe, List.of(troupes.get(1), attaquant, t.defenseur, allie, gens[2], gens[1]), () -> frapper(garde, troupe), 2, "garde");

            // The charge: at an enemy only, from 4 to 10 blocks, once in 10 s, at level 5
            for (final Mob qui : new Mob[] {troupe, garde})
            {
                final LivingEntity ennemi = qui == troupe ? garde : troupe;
                for (final LivingEntity ami : qui == troupe ? List.of(attaquant, gens[2], troupes.get(1)) : List.of(t.defenseur, allie, gens[2], gens[1]))
                {
                    charge(t, qui, ami, 6, 5, false);
                }
                charge(t, qui, ennemi, 6, 4, false);
                charge(t, qui, ennemi, 2, 5, false);
                charge(t, qui, ennemi, 12, 5, false);
                charge(t, qui, ennemi, 6, 5, true);
            }
            t.poser(attaquant, new BlockPos(1, 2, 1));
            t.poser(allie, new BlockPos(1, 2, 120));
            troupes.get(1).remove(Entity.RemovalReason.DISCARDED);
            // Not only its entity: MineColonies would bring it back
            Garrison.dismiss(t.server, t.ville, gens[1].getCitizenData());
            // Then for real: the troop's own AI rushes at a guard standing still
            garde.setNoAi(true);
            t.face(troupe, garde, 7);
            garde.setHealth(garde.getMaxHealth());
            troupe.setNoAi(false);
            troupe.setTarget(garde);
        }));
        final boolean[] vu = new boolean[2];
        final boolean[] inverse = new boolean[1];
        final double[] recul = new double[1];
        final long[] reprise = new long[1];
        helper.onEachTick(() -> {
            final long tick = helper.getTick();
            if (tiers[0] != null)
            {
                t.poser(tiers[0], new BlockPos(LOIN - 30, 30, 20));
            }
            if (tick <= 205 || vu[1])
            {
                return;
            }
            t.etape(() -> {
                final AssaultTroop troupe = troupes.get(0);
                final EntityCitizen garde = gens[0];
                final Mob chargeur = inverse[0] ? garde : troupe;
                final LivingEntity cible = inverse[0] ? troupe : garde;
                if (inverse[0])
                {
                    troupe.setHealth(troupe.getMaxHealth());
                }
                if (tick <= reprise[0])
                {
                    // A citizen fights even without AI: he charged while the troop did, and has to get his breath back
                    // Out of reach of a charge meanwhile, or it would start and wear off on the spot
                    // Around the post the town gave him: he runs after nobody further than his leash
                    final DefenseVille.Poste poste = DefenseVille.ordre(garde);
                    helper.assertTrue(poste != null, "la ville attaquée n'a pas donné de poste au garde");
                    final BlockPos ici = poste.place().subtract(helper.absolutePos(BlockPos.ZERO));
                    t.poser(garde, ici);
                    t.poser(troupe, ici.offset(0, 0, tick == reprise[0] ? -7 : -12));
                    troupe.setDeltaMovement(Vec3.ZERO);
                    return;
                }
                vu[0] |= chargeur.hasEffect(MobEffects.MOVEMENT_SPEED);
                if (chargeur.hasEffect(MobEffects.MOVEMENT_SPEED))
                {
                    // MineColonies finds its paths on another thread, in real time: here the 2 s of a rush go by in some 40 ms, over before the path comes
                    java.util.concurrent.locks.LockSupport.parkNanos(5_000_000L);
                }
                recul[0] = Math.max(recul[0], cible.getDeltaMovement().horizontalDistance());
                helper.assertTrue(tick < 1100, (inverse[0] ? "le garde" : "la troupe") + " ne charge pas : élan " + vu[0] + ", recul " + recul[0]
                  + ", distance " + chargeur.distanceTo(cible) + ", cible en vie " + cible.isAlive());
                if (!vu[0] || recul[0] < 1)
                {
                    return;
                }
                if (!inverse[0])
                {
                    // The other way round
                    inverse[0] = true;
                    vu[0] = false;
                    recul[0] = 0;
                    troupe.setNoAi(true);
                    troupe.setDeltaMovement(Vec3.ZERO);
                    garde.setDeltaMovement(Vec3.ZERO);
                    reprise[0] = tick + 205;
                    troupe.setHealth(troupe.getMaxHealth());
                    garde.setNoAi(false);
                    garde.getThreatTable().addThreat(troupe, 50);
                    return;
                }
                vu[1] = true;
                t.ranger();
                helper.succeed();
            });
        });
    }

    /** At 23 blocks most arrows still land, and a flaming one leaves TNT alone. */
    @GameTest(template = "empty", batch = "force_fleches", timeoutTicks = 300)
    public static void lesFlechesPortentLoinEtNAllumentRien(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        // Above the tests' boxes: their barriers stop an arrow. Without AI nobody falls
        final BlockPos ici = helper.absolutePos(new BlockPos(1, 60, 1));
        for (int dx = -1; dx <= 3; dx++)
        {
            level.setChunkForced((ici.getX() >> 4) + dx, ici.getZ() >> 4, true);
        }
        final Runnable fin = () -> {
            for (int dx = -1; dx <= 3; dx++)
            {
                level.setChunkForced((ici.getX() >> 4) + dx, ici.getZ() >> 4, false);
            }
        };
        final Mob tireuse = EntityType.HUSK.create(level);
        final Mob cible = EntityType.HUSK.create(level);
        final BlockPos tnt = ici.offset(6, 0, 5);
        final int[] touchees = new int[1];
        helper.runAfterDelay(20, () -> {
            for (final Mob qui : List.of(tireuse, cible))
            {
                qui.setNoAi(true);
                qui.setPersistenceRequired();
                qui.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                qui.setHealth(1000);
                qui.moveTo(ici.getX() + (qui == cible ? 23.5 : 0.5), ici.getY(), ici.getZ() + 0.5, 0, 0);
                level.addFreshEntity(qui);
            }
            level.setBlock(tnt, Blocks.TNT.defaultBlockState(), Block.UPDATE_ALL);
            final Mob dessus = EntityType.HUSK.create(level);
            dessus.moveTo(tnt.getX() + 0.5, tnt.getY() - 0.9, tnt.getZ() + 0.5, 0, 0);
            final Force.Fleche fleche = Force.fleche(tireuse, dessus, 5);
            helper.assertTrue(fleche.isOnFire(), "flèche éteinte au départ");
            fleche.setPos(tnt.getX() - 2.5, tnt.getY() + 0.5, tnt.getZ() + 0.5);
            Force.tirer(fleche, dessus);
        });
        for (int i = 0; i < 20; i++)
        {
            helper.runAfterDelay(40 + 8L * i, () -> {
                cible.invulnerableTime = 0;
                touchees[0] += cible.getHealth() < 1000 ? 1 : 0;
                cible.setHealth(1000);
                Force.tirer(Force.fleche(tireuse, cible, 3), cible);
            });
        }
        helper.runAfterDelay(230, () -> {
            tireuse.discard();
            cible.discard();
            final boolean intact = level.getBlockState(tnt).is(Blocks.TNT);
            level.setBlock(tnt, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            fin.run();
            InterregneMod.LOGGER.info("[force] à 23 blocs, {} flèches sur 20 touchent une cible immobile", touchees[0]);
            helper.assertTrue(intact, "une flèche enflammée a allumé la TNT");
            helper.assertTrue(touchees[0] >= 8, "à 23 blocs, seulement " + touchees[0] + " flèches sur 20 touchent");
            helper.succeed();
        });
    }

    /** Who around {@code cible} loses health when {@code frappeur} strikes it: the first {@code touches} of the list, at 60 %. */
    private static void autour(final Terrain t, final LivingEntity frappeur, final LivingEntity cible, final List<LivingEntity> autres,
      final Runnable coup, final int touches, final String qui)
    {
        t.face(frappeur, cible, 1);
        final int[][] places = {{1, 0}, {1, 1}, {0, 1}, {0, -1}, {1, -1}, {2, 0}};
        for (int i = 0; i < autres.size(); i++)
        {
            t.poser(autres.get(i), new BlockPos(LOIN - 29 + places[i][0], 2, 20 + places[i][1]));
            remettre(autres.get(i));
        }
        remettre(cible);
        coup.run();
        t.helper.assertTrue(cible.getHealth() < cible.getMaxHealth(), qui + " : la cible n'a rien");
        for (int i = 0; i < autres.size(); i++)
        {
            final LivingEntity autre = autres.get(i);
            final boolean blesse = autre.getHealth() < autre.getMaxHealth();
            t.helper.assertTrue(blesse == i < touches, qui + " : " + autre.getName().getString() + " (" + i + ") " + (blesse ? "touché à tort" : "pas touché par le coup large"));
        }
    }

    private static void charge(final Terrain t, final Mob qui, final LivingEntity cible, final int distance, final int niveau, final boolean attendu)
    {
        final Force.Charge charge = new Force.Charge();
        t.face(qui, cible, distance);
        qui.setOnGround(true);
        final String quoi = qui.getName().getString() + " vers " + cible.getName().getString() + " à " + distance + " blocs, niveau " + niveau;
        t.helper.assertTrue(charge.lancer(qui, cible, niveau) == attendu, quoi + " : charge " + (attendu ? "refusée" : "partie à tort"));
        t.helper.assertTrue(qui.hasEffect(MobEffects.MOVEMENT_SPEED) == attendu, quoi + " : élan");
        cible.setDeltaMovement(Vec3.ZERO);
        charge.percuter(qui, cible);
        t.helper.assertTrue(cible.getDeltaMovement().horizontalDistance() > 1 == attendu, quoi + " : recul " + cible.getDeltaMovement());
        t.helper.assertTrue(!qui.hasEffect(MobEffects.MOVEMENT_SPEED) && !charge.lancer(qui, cible, niveau), quoi + " : une seconde charge avant 10 s");
        cible.setDeltaMovement(Vec3.ZERO);
    }

    private static void remettre(final LivingEntity qui)
    {
        if (qui instanceof ServerPlayer joueur)
        {
            ArenaSafeZoneTests.ready(joueur);
        }
        qui.invulnerableTime = 0;
        qui.setHealth(qui.getMaxHealth());
    }

    private static float perdu(final LivingEntity cible, final Runnable coup)
    {
        remettre(cible);
        coup.run();
        final float perdu = cible.getMaxHealth() - cible.getHealth();
        remettre(cible);
        return perdu;
    }

    private static void egal(final GameTestHelper helper, final double attaque, final double defense, final String quoi)
    {
        helper.assertTrue(Math.abs(attaque - defense) < 0.01, quoi + " : " + attaque + " en attaque, " + defense + " en défense");
    }

    /** The blow of a guard's own AI, mixins included. */
    private static void frapper(final EntityCitizen garde, final LivingEntity cible)
    {
        appeler(KnightCombatAI.class, new KnightCombatAI(garde, new TickRateStateMachine<>(CombatAIStates.NO_TARGET, e -> {}), null), "doAttack", cible);
    }

    private static Force.Fleche tirer(final EntityCitizen garde, final LivingEntity cible)
    {
        appeler(RangerCombatAI.class, new RangerCombatAI(garde, new TickRateStateMachine<>(CombatAIStates.NO_TARGET, e -> {}), null), "doAttack", cible);
        final List<Force.Fleche> fleches = garde.level().getEntitiesOfClass(Force.Fleche.class, new AABB(garde.blockPosition()).inflate(4), f -> f.getOwner() == garde);
        if (fleches.size() != 1)
        {
            throw new IllegalStateException(fleches.size() + " flèches tirées par le garde");
        }
        return fleches.get(0);
    }

    private static double portee(final EntityCitizen garde, final LivingEntity cible)
    {
        final RangerCombatAI ia = new RangerCombatAI(garde, new TickRateStateMachine<>(CombatAIStates.NO_TARGET, e -> {}), null);
        return (double) appeler(RangerCombatAI.class, ia, "getAttackDistance", null);
    }

    private static Object appeler(final Class<?> classe, final Object ia, final String nom, final LivingEntity cible)
    {
        try
        {
            final Method methode = cible == null ? classe.getDeclaredMethod(nom) : classe.getDeclaredMethod(nom, LivingEntity.class);
            methode.setAccessible(true);
            return cible == null ? methode.invoke(ia) : methode.invoke(ia, cible);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(classe.getSimpleName() + "." + nom, e);
        }
    }

    private static void arriver(final Force.Fleche fleche, final LivingEntity cible)
    {
        fleche.setDeltaMovement(VITESSE, 0, 0);
        fleche.onHitEntity(new EntityHitResult(cible));
        fleche.discard();
    }
}
