package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.dev.gametest.RivaleTests.Monde;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.WarRecapPayload;
import fr.kodistan.interregne.politics.Absents;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Guerres;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.tutorial.Butin;
import fr.kodistan.interregne.tutorial.Effondrement;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.tutorial.RivaleData;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialRewards;
import fr.kodistan.interregne.war.WarAssaults;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static fr.kodistan.interregne.dev.gametest.RivaleTests.etape;
import static fr.kodistan.interregne.dev.gametest.RivaleTests.monde;
import static fr.kodistan.interregne.dev.gametest.RivaleTests.rivale;

/** The ends of a war that nobody plays: closed from /admin, its rival deleted by hand, its player away. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class FinsDeGuerreTests
{
    private FinsDeGuerreTests()
    {
    }

    private static boolean fait(final Monde m, final String action)
    {
        return Tutorial.entry(m.server(), m.ville()).actions().contains(action);
    }

    /** The treasury, the tutorial's own rewards left out. */
    private static long couronnes(final Monde m)
    {
        return RegionalTreasury.get(m.server()).balance(m.ville())
                 - Tutorial.entry(m.server(), m.ville()).payes().stream().mapToLong(id -> TutorialRewards.of(id).couronnes()).sum();
    }

    private static int caissesEnAttente(final Monde m)
    {
        return Tutorial.entry(m.server(), m.ville()).caissesEnAttente().values().stream().mapToInt(Integer::intValue).sum();
    }

    /** A rival whose assault was repelled, standing. */
    private static RivaleData.Entree aVenger(final GameTestHelper helper, final Monde m)
    {
        final RivaleData.Entree e = m.data().entree(m.ville().getID());
        helper.assertTrue(Rivale.fonder(m.level(), m.ville(), e), "la rivale n'a pas pu être fondée");
        e.batie = true;
        e.phase = RivaleData.VENGEANCE;
        Tutorial.onGuerre(m.ville(), null, Parcours.REPOUSSE);
        return e;
    }

    private static void attaquer(final GameTestHelper helper, final Monde m, final RivaleData.Entree e)
    {
        final String refus = GuerreEssai.attaquer(m.joueur(), m.ville(), rivale(m, e), 0, 0);
        helper.assertTrue(refus == null, "attaque refusée : " + refus);
    }

    /** Won from /admin while the troops are still on the road: all the spoils, once, and the rival is gone. */
    @GameTest(template = "empty", batch = "fin_admin_attaquant", timeoutTicks = 200)
    public static void laVictoireDonneeParLIntendanceVautUneVraie(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "ia");
        etape(helper, m, () -> {
            final RivaleData.Entree e = aVenger(helper, m);
            final IColony rival = rivale(m, e);
            m.hotelRival()[0] = rival.getCenter();
            final long or = couronnes(m);
            final long influence = Influence.get(m.server(), m.ville().getID());
            attaquer(helper, m, e);
            final String refus = Diplomacy.forceEnd(m.server(), m.ville(), rival, Diplomacy.Issue.VICTOIRE_ATTAQUANT);
            helper.assertTrue(refus == null, "clôture refusée : " + refus);
            helper.assertTrue(couronnes(m) - or == Butin.COURONNES && caissesEnAttente(m) == Butin.CAISSES
                && Influence.get(m.server(), m.ville().getID()) - influence == Config.WAR_VICTORY_INFLUENCE.get(),
              "+" + (couronnes(m) - or) + " couronnes, +" + caissesEnAttente(m) + " caisses, +" + (Influence.get(m.server(), m.ville().getID()) - influence) + " Influence");
            helper.assertTrue(fait(m, Parcours.ATTAQUE) && fait(m, Parcours.CONQUETE), "le tuto ne continue pas");
            helper.assertTrue(e.phase == RivaleData.DETRUITE, "phase " + e.phase);
            Rivale.etape(m.server(), m.ville());
            helper.assertTrue(IColonyManager.getInstance().getColonyByWorld(rival.getID(), m.level()) == null, "la rivale est encore debout, à battre de nouveau");
            helper.succeed();
            m.nettoyer().run();
        });
    }

    /** Won from /admin for the player the rival attacks: its assault counts as repelled, it does not come back. */
    @GameTest(template = "empty", batch = "fin_admin_defenseur", timeoutTicks = 200)
    public static void laDefenseDonneeParLIntendanceCompteCommeRepoussee(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "id");
        etape(helper, m, () -> {
            final RivaleData.Entree e = m.data().entree(m.ville().getID());
            helper.assertTrue(Rivale.fonder(m.level(), m.ville(), e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.DEFENSE;
            final IColony rival = rivale(m, e);
            final String refus = Rivale.attaquer(m.level(), m.ville(), rival, e);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            final long influence = Influence.get(m.server(), m.ville().getID());
            helper.assertTrue(Diplomacy.forceEnd(m.server(), rival, m.ville(), Diplomacy.Issue.VICTOIRE_DEFENSEUR) == null, "clôture refusée");
            helper.assertTrue(e.phase == RivaleData.VENGEANCE && fait(m, Parcours.REPOUSSE), "la rivale va attaquer encore : phase " + e.phase);
            helper.assertTrue(!WarAssaults.hasAssault(m.ville()) && !Wars.get(m.server()).between(m.ville().getID(), rival.getID()), "la guerre dure");
            helper.assertTrue(Influence.get(m.server(), m.ville().getID()) == influence, "de l'Influence, qu'un assaut repoussé ne donne pas");
            helper.succeed();
            m.nettoyer().run();
        });
    }

    /** Deleted by hand in the middle of the player's attack: built again, still his turn, and the spoils stay the same in all. */
    @GameTest(template = "empty", batch = "fin_rivale_supprimee", timeoutTicks = 1200)
    public static void laRivaleSupprimeeAvantLaVengeanceEstRebatie(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "vs");
        final RivaleData.Entree[] e = {null};
        final long[] or = {0};
        final boolean[] fini = {false};
        etape(helper, m, () -> {
            e[0] = aVenger(helper, m);
            or[0] = couronnes(m);
            attaquer(helper, m, e[0]);
            helper.assertTrue(Butin.batiment(m.server(), m.ville(), rivale(m, e[0])) == Butin.PAR_BATIMENT, "premier bâtiment non payé");
            IColonyManager.getInstance().deleteColonyByWorld(e[0].rivale, false, m.level());
            Rivale.etape(m.server(), m.ville());
            helper.assertTrue(e[0].phase == RivaleData.A_BATIR && !fait(m, Parcours.ATTAQUE), "phase " + e[0].phase + ", la carte demande de prendre une ville qui n'existe plus");
        });
        for (int t = 10; t <= 1000; t += 10)
        {
            helper.runAfterDelay(t, () -> {
                if (fini[0])
                {
                    return;
                }
                etape(helper, m, () -> {
                    if (e[0].phase == RivaleData.A_BATIR)
                    {
                        Rivale.etape(m.server(), m.ville());
                        return;
                    }
                    fini[0] = true;
                    final IColony rival = rivale(m, e[0]);
                    helper.assertTrue(e[0].phase == RivaleData.VENGEANCE && rival != null, "phase " + e[0].phase + " : il faudrait repousser un second assaut");
                    attaquer(helper, m, e[0]);
                    helper.assertTrue(fait(m, Parcours.ATTAQUE), "« attaque » pas comptée");
                    m.hotelRival()[0] = rival.getCenter();
                    Diplomacy.victory(m.server(), m.ville(), rival);
                    helper.assertTrue(couronnes(m) - or[0] == Butin.COURONNES, "+" + (couronnes(m) - or[0]) + " couronnes en tout");
                    helper.assertTrue(fait(m, Parcours.CONQUETE), "« conquete » pas comptée");
                    helper.succeed();
                    m.nettoyer().run();
                });
            });
        }
    }

    private static List<String> nouvelles(final ServerPlayer joueur)
    {
        return ((EmbeddedChannel) joueur.connection.getConnection().channel()).outboundMessages().stream()
                 .filter(p -> p instanceof ClientboundSystemChatPacket).map(p -> ((ClientboundSystemChatPacket) p).content().getString())
                 .filter(ligne -> ligne.startsWith("Pendant ton absence")).toList();
    }

    private static List<WarRecapPayload> bilans(final ServerPlayer joueur)
    {
        return ((EmbeddedChannel) joueur.connection.getConnection().channel()).outboundMessages().stream()
                 .filter(p -> p instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof WarRecapPayload)
                 .map(p -> (WarRecapPayload) ((ClientboundCustomPayloadPacket) p).payload()).toList();
    }

    /** Away while the server restarts in his attack, then while another attack fails: he reads both once back, once only. */
    @GameTest(template = "empty", batch = "fin_absent", timeoutTicks = 600)
    public static void lAbsentApprendCommentSaGuerreAFini(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "ab");
        final GameProfile profil = m.joueur().getGameProfile();
        final ServerPlayer[] retour = {null};
        etape(helper, m, () -> {
            final RivaleData.Entree e = aVenger(helper, m);
            final IColony rival = rivale(m, e);
            attaquer(helper, m, e);
            ArenaSessionTests.leave(m.joueur());
            Guerres.onServerStarted(new ServerStartedEvent(m.server()));
            helper.assertTrue(Absents.get(m.server()).de(profil.getId()).size() == 1, "redémarrage : " + Absents.get(m.server()).de(profil.getId()));
            GuerreEssai.ouvrir(m.server(), m.ville(), rival);
            final String refus = Diplomacy.apply(m.joueur(), m.ville(), rival, DiplomacyActionPayload.SE_RENDRE);
            helper.assertTrue(refus == null, "reddition refusée : " + refus);
            GuerreEssai.ouvrir(m.server(), m.ville(), rival);
            m.hotelRival()[0] = rival.getCenter();
            Diplomacy.victory(m.server(), m.ville(), rival);
            final List<WarRecapPayload> attendent = Effondrement.get(m.server()).bilansDe(profil.getId());
            helper.assertTrue(attendent.size() == 2 && attendent.get(1).victory() && attendent.get(1).loot() == Butin.COURONNES && attendent.get(1).caisses() == Butin.CAISSES,
              "bilans gardés : " + attendent);
            Absents.relire(m.server());
            Effondrement.relire(m.server());
            retour[0] = ArenaSessionTests.join(helper, profil);
        });
        helper.runAfterDelay(30, () -> etape(helper, m, () -> helper.assertTrue(nouvelles(retour[0]).isEmpty(), "la nouvelle part pendant l'entrée en jeu")));
        helper.runAfterDelay(200, () -> etape(helper, m, () -> {
            final List<String> lues = nouvelles(retour[0]);
            final List<WarRecapPayload> bilans = bilans(retour[0]);
            ArenaSessionTests.leave(retour[0]);
            helper.assertTrue(lues.size() == 1 && lues.getFirst().contains("la guerre contre") && lues.getFirst().endsWith("est annulée. La partie a été relancée."), "lu au retour : " + lues);
            helper.assertTrue(bilans.size() == 2 && !bilans.get(0).victory() && bilans.get(1).victory(), bilans.size() + " bilans lus au retour");
            helper.assertTrue(Absents.get(m.server()).de(profil.getId()).isEmpty() && Effondrement.get(m.server()).bilansDe(profil.getId()).isEmpty(), "il les relira");
            helper.succeed();
            m.nettoyer().run();
        }));
    }

    /** The shield his recap tells is the one left when he reads it, not the one of the day. */
    @GameTest(template = "empty", batch = "fin_absent_bouclier", timeoutTicks = 400)
    public static void leBilanDeLAbsentDitLeBouclierQuiReste(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "bo");
        final GameProfile profil = m.joueur().getGameProfile();
        final ServerPlayer[] retour = {null};
        etape(helper, m, () -> {
            ArenaSessionTests.leave(m.joueur());
            final var recap = new WarRecapPayload(false, WarRecapPayload.REPOUSSEE, "Ailleurs", "Ici", net.minecraft.world.level.block.entity.BannerPatternLayers.EMPTY,
              net.minecraft.world.level.block.entity.BannerPatternLayers.EMPTY, 1200, 5, 5, 0, 0, 0, 10, 0, 144_000);
            final long now = m.server().overworld().getGameTime();
            Wars.get(m.server()).shield(m.ville().getID(), now + 5_000);
            Effondrement.bilanAuRetour(m.server(), profil.getId(), recap, m.ville().getID());
            Effondrement.relire(m.server());
            retour[0] = ArenaSessionTests.join(helper, profil);
        });
        helper.runAfterDelay(150, () -> etape(helper, m, () -> {
            final List<WarRecapPayload> bilans = bilans(retour[0]);
            ArenaSessionTests.leave(retour[0]);
            helper.assertTrue(bilans.size() == 1 && bilans.getFirst().shieldTicks() > 4_000 && bilans.getFirst().shieldTicks() <= 5_000, "bouclier annoncé : " + bilans);
            helper.succeed();
            m.nettoyer().run();
        }));
    }
}
