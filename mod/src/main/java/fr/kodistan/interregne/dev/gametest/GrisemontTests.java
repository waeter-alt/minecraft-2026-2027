package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.dev.RivaleControle;
import fr.kodistan.interregne.dev.gametest.RivaleTests.Monde;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.network.WarRecapPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.terrain.TerritoireLisse;
import fr.kodistan.interregne.tutorial.Effondrement;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.tutorial.RivaleData;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarAssaults;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static fr.kodistan.interregne.dev.gametest.RivaleTests.caserne;
import static fr.kodistan.interregne.dev.gametest.RivaleTests.etape;
import static fr.kodistan.interregne.dev.gametest.RivaleTests.monde;
import static fr.kodistan.interregne.dev.gametest.RivaleTests.rivale;

/**
 * The rival town is used once (Duncan, 2026-12-26: « bâtiments enfoncés dans le sol », « mes troupes sont restées dans la
 * ville après la guerre », « Grisemont devrait être détruite »): built right on uneven ground, no troop left behind, and all
 * of it down once taken, the land free at once.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class GrisemontTests
{
    /** Half side of the ground laid under the rival. */
    private static final int R = 100;
    private static final int PROFOND = 8;

    private GrisemontTests()
    {
    }

    /** Two terraces four blocks apart, and a pond: what left a house in a pit and another on a mound. */
    private static int hauteur(final int base, final int dx, final int dz)
    {
        return base + (dx > 6 ? 4 : 0);
    }

    private static boolean mare(final int dx, final int dz)
    {
        return dx >= -34 && dx <= -22 && Math.abs(dz) <= 6;
    }

    private static void terrain(final ServerLevel level, final BlockPos o, final boolean oter)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -R; dx <= R; dx++)
        {
            for (int dz = -R; dz <= R; dz++)
            {
                final int h = hauteur(o.getY(), dx, dz);
                for (int y = o.getY() - PROFOND; y <= (oter ? o.getY() + 50 : h); y++)
                {
                    final Block b = oter ? Blocks.AIR : mare(dx, dz) && y > h - 3 ? Blocks.WATER : y == h ? Blocks.GRASS_BLOCK : y >= h - 3 ? Blocks.DIRT : Blocks.STONE;
                    if (!level.getBlockState(pos.set(o.getX() + dx, y, o.getZ() + dz)).is(b))
                    {
                        level.setBlock(pos, b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
            }
        }
    }

    private static void garder(final ServerLevel level, final BlockPos o, final boolean oui)
    {
        for (int cx = o.getX() - R >> 4; cx <= o.getX() + R >> 4; cx++)
        {
            for (int cz = o.getZ() - R >> 4; cz <= o.getZ() + R >> 4; cz++)
            {
                level.setChunkForced(cx, cz, oui);
            }
        }
    }

    @GameTest(template = "empty", batch = "grisemont", timeoutTicks = 9000)
    public static void bienBatiePuisToutATerre(final GameTestHelper helper)
    {
        final Monde monde = monde(helper, "gr");
        final ServerLevel level = monde.level();
        final RivaleData.Entree e = monde.data().entree(monde.ville().getID());
        final BlockPos[] ou = {null};
        final Monde m = new Monde(monde.server(), level, monde.joueur(), monde.ville(), () -> {
            TerritoireLisse.forcer(false);
            monde.nettoyer().run();
            if (ou[0] != null)
            {
                terrain(level, ou[0], true);
                garder(level, ou[0], false);
            }
        }, monde.hotelRival());
        etape(helper, m, () -> {
            final BlockPos site = Rivale.emplacement(level, m.ville());
            helper.assertTrue(site != null, "aucun emplacement");
            ou[0] = new BlockPos(site.getX(), m.ville().getCenter().getY(), site.getZ());
            garder(level, ou[0], true);
            terrain(level, ou[0], false);
            TerritoireLisse.forcer(true);
            helper.assertTrue(Rivale.fonder(level, m.ville(), e), "la rivale n'a pas pu être fondée");
            helper.assertTrue(rivale(m, e).getCenter().distSqr(ou[0]) < 30 * 30, "la rivale n'est pas sur le terrain préparé");
        });
        final long[] fait = {-1};
        final boolean[] fini = {false};
        final int[] sol = {0};
        final List<BlockPos> or = new ArrayList<>();
        helper.onEachTick(() -> {
            final long t = helper.getTick();
            if (fini[0] || t % 10 != 0)
            {
                return;
            }
            etape(helper, m, () -> {
                if (fait[0] < 0)
                {
                    // Whatever levels the ground has to be over too, before or after the buildings
                    if (Rivale.batir(level, m.ville(), rivale(m, e), e) && !TerritoireLisse.occupe())
                    {
                        fait[0] = t;
                    }
                    helper.assertTrue(t < 6000, "la ville n'est pas finie");
                    return;
                }
                if (t == fait[0] + 10)
                {
                    final IColony rival = rivale(m, e);
                    final List<String> defauts = RivaleControle.defauts(level, rival);
                    if (!defauts.isEmpty())
                    {
                        fini[0] = true;
                    }
                    helper.assertTrue(defauts.isEmpty(), String.join(" ; ", defauts));
                    propre(helper, level, rival.getCenter(), "une fois bâtie");
                    m.hotelRival()[0] = rival.getCenter();
                    sol[0] = RivaleControle.sol(level, rival.getCenter().getX() + 30, rival.getCenter().getZ() + 30);
                    // Two blocks of a player's: one in the street, one in a house, where the plan has air
                    or.add(new BlockPos(rival.getCenter().getX() + 30, sol[0] + 4, rival.getCenter().getZ() + 30));
                    final IBuilding maison = rival.getBuildingManager().getBuildings().values().stream().filter(b -> b != rival.getBuildingManager().getTownHall()).findFirst().orElseThrow();
                    BlockPos vide = maison.getPosition().above();
                    while (!level.getBlockState(vide).isAir())
                    {
                        vide = vide.above();
                    }
                    or.add(vide);
                    or.forEach(p -> level.setBlock(p, Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_ALL));
                    // The troops raze one building before the hall falls: its torches used to rain on the ground
                    final IBuilding rase = rival.getBuildingManager().getBuildings().values().stream()
                      .filter(b -> b != rival.getBuildingManager().getTownHall() && b != maison).findFirst().orElseThrow();
                    for (final BlockPos p : BlockPos.betweenClosed(rase.getCorners().getA(), rase.getCorners().getB()))
                    {
                        if (p.getY() > sol[0] + 1 && (p.getX() + p.getY() + p.getZ()) % 3 != 0)
                        {
                            WarAssaults.raser(level, p.immutable(), true);
                        }
                    }
                    propre(helper, level, rival.getCenter(), "un bâtiment rasé");
                    e.phase = RivaleData.VENGEANCE;
                    Diplomacy.victory(m.server(), m.ville(), rival);
                    Rivale.etape(m.server(), m.ville());
                    helper.assertTrue(IColonyManager.getInstance().getColonyByPosFromWorld(level, m.hotelRival()[0]) == null, "la ville prise garde ses droits sur le terrain");
                    helper.assertFalse(Effondrement.get(m.server()).enCours().isEmpty(), "rien ne s'effondre");
                    return;
                }
                if (t == fait[0] + 160)
                {
                    helper.assertTrue(plusHaut(level, m.hotelRival()[0], sol[0]) > sol[0] + 4, "la ville est tombée d'un coup");
                    Effondrement.relire(m.server());
                    return;
                }
                if (t == fait[0] + 10 + 40 + Effondrement.DUREE + 100 + 60 - (Effondrement.DUREE % 10))
                {
                    fini[0] = true;
                    helper.assertTrue(Effondrement.get(m.server()).enCours().isEmpty(), "l'effondrement dure encore");
                    aTerre(helper, level, m.hotelRival()[0], sol[0], or);
                    helper.succeed();
                    m.nettoyer().run();
                }
            });
        });
    }

    private static int plusHaut(final ServerLevel level, final BlockPos c, final int sol)
    {
        for (int y = sol + 45; y > sol; y--)
        {
            for (final BlockPos p : BlockPos.betweenClosed(c.getX() - 14, y, c.getZ() - 14, c.getX() + 14, y, c.getZ() + 14))
            {
                if (!level.getBlockState(p).isAir())
                {
                    return y;
                }
            }
        }
        return sol;
    }

    private static void propre(final GameTestHelper helper, final ServerLevel level, final BlockPos c, final String quand)
    {
        final List<ItemEntity> objets = level.getEntitiesOfClass(ItemEntity.class, new AABB(c).inflate(80));
        helper.assertTrue(objets.isEmpty(), "des objets au sol " + quand + " : " + objets.stream().map(o -> o.getItem() + " en " + o.blockPosition().subtract(c).toShortString()).toList());
    }

    private static boolean terre(final BlockState etat)
    {
        return etat.is(Blocks.GRASS_BLOCK) || etat.is(Blocks.DIRT) || etat.is(Blocks.STONE);
    }

    private static void aTerre(final GameTestHelper helper, final ServerLevel level, final BlockPos c, final int sol, final List<BlockPos> or)
    {
        int murets = 0;
        for (final BlockPos p : BlockPos.betweenClosed(c.getX() - 64, sol - 2, c.getZ() - 64, c.getX() + 64, sol + 45, c.getZ() + 64))
        {
            final BlockState etat = level.getBlockState(p);
            if (etat.isAir() || or.contains(p))
            {
                helper.assertTrue(p.getY() > sol || !etat.isAir(), "un trou dans le sol en " + p.toShortString());
                continue;
            }
            // Past the flat ground, the slope to the land around, and stumps of wall no higher than two blocks on it
            final boolean talus = p.getY() <= sol + 4 && Math.hypot(p.getX() - c.getX(), p.getZ() - c.getZ()) > 58
              && (terre(etat) || terre(level.getBlockState(p.below())) || terre(level.getBlockState(p.below(2))));
            helper.assertTrue(p.getY() <= sol + 2 || talus, "encore debout : " + etat + " en " + p.toShortString() + ", sol " + sol);
            helper.assertTrue(!BuiltInRegistries.BLOCK.getKey(etat.getBlock()).getNamespace().equals("minecolonies") && level.getBlockEntity(p) == null,
              "reste de la ville : " + etat + " en " + p.toShortString());
            if (p.getY() > sol)
            {
                murets++;
                helper.assertTrue(etat.getPistonPushReaction() != PushReaction.DESTROY && !level.getBlockState(p.below()).isAir(), "en l'air : " + etat + " en " + p.toShortString());
            }
        }
        helper.assertTrue(murets > 60, "pas de ruines : " + murets + " blocs");
        or.forEach(p -> helper.assertTrue(level.getBlockState(p).is(Blocks.GOLD_BLOCK), "un bloc du joueur a disparu en " + p.toShortString()));
        propre(helper, level, c, "après la chute");
    }

    /**
     * Troops unloaded with their chunk while the player is away come back under another entity id: still counted, still sent
     * home, once each, and none stays in the town.
     */
    @GameTest(template = "empty", batch = "grisemont_troupes", timeoutTicks = 600)
    public static void aucuneTroupeNeReste(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "tr");
        final RivaleData.Entree e = m.data().entree(m.ville().getID());
        final CompoundTag dehors = new CompoundTag();
        etape(helper, m, () -> {
            helper.assertTrue(Rivale.fonder(m.level(), m.ville(), e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.VENGEANCE;
            final IColony rival = rivale(m, e);
            for (int dx = -3; dx <= 3; dx++)
            {
                for (int dz = -3; dz <= 3; dz++)
                {
                    m.level().setChunkForced((rival.getCenter().getX() >> 4) + dx, (rival.getCenter().getZ() >> 4) + dz, true);
                    e.forces.add(new long[] {(rival.getCenter().getX() >> 4) + dx, (rival.getCenter().getZ() >> 4) + dz});
                }
            }
            for (final BlockPos p : BlockPos.betweenClosed(rival.getCenter().offset(16, 3, 16), rival.getCenter().offset(36, 3, 36)))
            {
                m.level().setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            caserne(helper, m, m.ville());
            for (int i = 0; i < 3; i++)
            {
                helper.assertTrue(Garrison.welcomeBack(m.server(), m.ville(), Garrison.LEGIONNAIRE, 1), "garnison du joueur : soldat " + i + " refusé");
            }
            GuerreEssai.ouvrir(m.server(), m.ville(), rival);
            Rivale.onAttaque(m.server(), m.ville(), rival, m.joueur());
        });
        helper.runAfterDelay(40, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            final List<Integer> partis = Garrison.depart(m.server(), m.ville(), Garrison.LEGIONNAIRE, 3);
            helper.assertTrue(partis.size() == 3 && Garrison.count(m.ville(), Garrison.LEGIONNAIRE) == 0, partis.size() + " soldats partis");
            final String refus = WarAssaults.launch(m.level(), m.ville(), rival, null, partis, List.of(), rival.getCenter().offset(24, 4, 24), true);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
        }));
        helper.runAfterDelay(50, () -> etape(helper, m, () -> {
            final List<AssaultTroop> troupes = WarAssaults.troopsOf(rivale(m, e));
            helper.assertTrue(troupes.size() == 3, troupes.size() + " troupes sur le terrain");
            // One unloaded and back, one unloaded and still away when the war ends
            final CompoundTag revient = new CompoundTag();
            helper.assertTrue(troupes.get(0).save(revient) && troupes.get(1).save(dehors), "troupe non écrite");
            troupes.get(0).setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            troupes.get(1).setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            m.level().addFreshEntity(EntityType.loadEntityRecursive(revient, m.level(), x -> x));
        }));
        helper.runAfterDelay(60, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            helper.assertTrue(WarAssaults.troopsOf(rival).size() == 2, WarAssaults.troopsOf(rival).size() + " troupes comptées, celle qui est revenue est oubliée");
            WarAssaults.recall(m.ville(), rival.getID());
            m.level().addFreshEntity(EntityType.loadEntityRecursive(dehors, m.level(), x -> x));
        }));
        helper.runAfterDelay(90, () -> etape(helper, m, () -> {
            int restent = 0;
            for (final Entity entity : m.level().getAllEntities())
            {
                restent += entity instanceof AssaultTroop t && t.isAlive() && t.getColony() != null && t.getColony().getID() == e.rivale ? 1 : 0;
            }
            helper.assertTrue(restent == 0, restent + " troupe(s) encore dans la ville après la guerre");
            final int rentres = Garrison.count(m.ville(), Garrison.LEGIONNAIRE);
            helper.assertTrue(rentres == 3, rentres + " soldats rentrés sur 3");
            helper.succeed();
            m.nettoyer().run();
        }));
    }

    /** A winner who quits while the town falls sees the recap once back, even after a restart, and once only. */
    @GameTest(template = "empty", batch = "grisemont_bilan", timeoutTicks = 1200)
    public static void leBilanAttendLeRetour(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final GameProfile profil = ArenaSessionTests.profile();
        final WarRecapPayload recap = new WarRecapPayload(true, WarRecapPayload.CONQUETE, "Ici", "Grisemont", BannerPatternLayers.EMPTY,
          BannerPatternLayers.EMPTY, 1200, 5, 2, 3, 40, 6, 0, 10, 0);
        final ServerPlayer avant = ArenaSessionTests.join(helper, profil);
        // The course is paid first, in the same tick
        Effondrement.finApresBilan(server, avant, "Ici");
        Effondrement.bilanApres(server, avant, recap);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(bilans(avant) == 0, "le bilan s'ouvre avant la fin de la chute");
            helper.assertTrue(!finDite(avant, true), "« Tutoriel terminé » passe avant le bilan");
            helper.assertTrue(attendBilan(server, avant), "la carte de fin n'attend pas le bilan");
            ArenaSessionTests.leave(avant);
            Effondrement.relire(server);
        });
        final ServerPlayer[] apres = {null};
        helper.runAfterDelay(700, () -> {
            helper.assertTrue(List.of(recap).equals(Effondrement.get(server).bilansDe(profil.getId())), "le bilan est perdu, ou changé, pendant l'absence");
            apres[0] = ArenaSessionTests.join(helper, profil);
        });
        helper.runAfterDelay(710, () -> helper.assertTrue(bilans(apres[0]) == 0, "le bilan part pendant l'entrée en jeu"));
        helper.runAfterDelay(800, () -> {
            helper.assertTrue(bilans(apres[0]) == 1, bilans(apres[0]) + " bilans reçus au retour");
            helper.assertTrue(finDite(apres[0], false), "« Tutoriel terminé » n'est pas dit après le bilan");
            helper.assertTrue(!attendBilan(server, apres[0]), "la carte de fin attend encore après le bilan");
            Effondrement.relire(server);
        });
        helper.runAfterDelay(900, () -> {
            final int recus = bilans(apres[0]);
            ArenaSessionTests.leave(apres[0]);
            helper.assertTrue(recus == 1, recus + " bilans reçus en tout");
            helper.succeed();
        });
    }

    private static boolean attendBilan(final MinecraftServer server, final ServerPlayer joueur)
    {
        return fr.kodistan.interregne.tutorial.Tutorial.payload(server, joueur, null).actions().contains(fr.kodistan.interregne.tutorial.Parcours.BILAN_ATTENDU);
    }

    private static List<Object> recus(final ServerPlayer joueur)
    {
        return List.copyOf(((EmbeddedChannel) joueur.connection.getConnection().channel()).outboundMessages());
    }

    /** Told the end of the tutorial: at all, or only once its recap was sent. */
    private static boolean finDite(final ServerPlayer joueur, final boolean meme)
    {
        final List<Object> recus = recus(joueur);
        int bilan = meme ? 0 : Integer.MAX_VALUE;
        for (int i = 0; i < recus.size(); i++)
        {
            if (recus.get(i) instanceof ClientboundCustomPayloadPacket c)
            {
                if (c.payload() instanceof WarRecapPayload)
                {
                    bilan = Math.min(bilan, i);
                }
                else if (c.payload() instanceof fr.kodistan.interregne.network.BandeauPayload b && b.titre().equals("Tutoriel terminé"))
                {
                    return i >= bilan;
                }
            }
        }
        return false;
    }

    private static int bilans(final ServerPlayer joueur)
    {
        return (int) recus(joueur).stream().filter(p -> p instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof WarRecapPayload).count();
    }

    /** The chat and the recap screen count the same losses, the tutorial's reinforcements among them. */
    @GameTest(template = "empty", batch = "grisemont_compte", timeoutTicks = 600)
    public static void memeCompteDePertesPartout(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "co");
        final RivaleData.Entree e = m.data().entree(m.ville().getID());
        etape(helper, m, () -> {
            helper.assertTrue(Rivale.fonder(m.level(), m.ville(), e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.VENGEANCE;
            final IColony rival = rivale(m, e);
            for (int dx = -3; dx <= 3; dx++)
            {
                for (int dz = -3; dz <= 3; dz++)
                {
                    m.level().setChunkForced((rival.getCenter().getX() >> 4) + dx, (rival.getCenter().getZ() >> 4) + dz, true);
                    e.forces.add(new long[] {(rival.getCenter().getX() >> 4) + dx, (rival.getCenter().getZ() >> 4) + dz});
                }
            }
            for (final BlockPos p : BlockPos.betweenClosed(rival.getCenter().offset(16, 3, 16), rival.getCenter().offset(36, 3, 36)))
            {
                m.level().setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            caserne(helper, m, m.ville());
            for (int i = 0; i < 3; i++)
            {
                helper.assertTrue(Garrison.welcomeBack(m.server(), m.ville(), Garrison.LEGIONNAIRE, 1), "garnison du joueur : soldat " + i + " refusé");
            }
            GuerreEssai.ouvrir(m.server(), m.ville(), rival);
            Rivale.onAttaque(m.server(), m.ville(), rival, m.joueur());
        });
        helper.runAfterDelay(40, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            final List<Integer> partis = Garrison.depart(m.server(), m.ville(), Garrison.LEGIONNAIRE, 3);
            final String refus = WarAssaults.launch(m.level(), m.ville(), rival, null, partis, List.of(), rival.getCenter().offset(24, 4, 24), true, List.of(2, 2), List.of());
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
        }));
        helper.runAfterDelay(50, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            final List<AssaultTroop> troupes = WarAssaults.troopsOf(rival).stream().sorted(java.util.Comparator.comparingInt(Entity::getId)).toList();
            helper.assertTrue(troupes.size() == 5, troupes.size() + " troupes sur le terrain");
            // One of the garrison, one reinforcement
            troupes.getFirst().die(m.level().damageSources().generic());
            troupes.getLast().die(m.level().damageSources().generic());
            WarAssaults.recall(m.ville(), rival.getID());
            final long[] bilan = Wars.get(m.server()).stats(m.ville().getID(), rival.getID());
            helper.assertTrue(bilan[Wars.SENT] == 5 && bilan[Wars.LOST] == 2, "écran : " + bilan[Wars.LOST] + " perdus sur " + bilan[Wars.SENT]);
        }));
        // The packets leave the test player's channel a little later
        helper.runAfterDelay(60, () -> etape(helper, m, () -> {
            final List<String> retour = recus(m.joueur()).stream().filter(ClientboundSystemChatPacket.class::isInstance)
              .map(p -> ((ClientboundSystemChatPacket) p).content().getString()).filter(l -> l.contains("Retour de")).toList();
            helper.assertTrue(retour.size() == 1 && retour.getFirst().contains("2 soldats rentrent") && retour.getFirst().contains("2 perdus, dont 1 renfort"), "chat : " + retour);
            // Nobody of his own left: the reinforcements alone
            final IColony rival = rivale(m, e);
            final String refus = WarAssaults.launch(m.level(), m.ville(), rival, null, List.of(), List.of(), rival.getCenter().offset(24, 4, 24), true, List.of(2, 2), List.of());
            helper.assertTrue(refus == null, "second assaut refusé : " + refus);
        }));
        helper.runAfterDelay(70, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            WarAssaults.troopsOf(rival).getFirst().die(m.level().damageSources().generic());
            WarAssaults.recall(m.ville(), rival.getID());
        }));
        helper.runAfterDelay(80, () -> etape(helper, m, () -> {
            final List<String> retour = recus(m.joueur()).stream().filter(ClientboundSystemChatPacket.class::isInstance)
              .map(p -> ((ClientboundSystemChatPacket) p).content().getString()).filter(l -> l.contains("Retour de")).toList();
            helper.assertTrue(retour.size() == 2 && retour.getLast().contains("0 soldat rentre") && retour.getLast().contains("1 renfort perdu."), "chat des renforts seuls : " + retour);
            helper.succeed();
            m.nettoyer().run();
        }));
    }
}
