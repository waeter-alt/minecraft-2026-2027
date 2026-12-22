package fr.kodistan.interregne.rpg;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.Defaults;
import fr.kodistan.interregne.rpg.xp.ChantiersGratuits;
import fr.kodistan.interregne.rpg.xp.XpColonie;
import fr.kodistan.interregne.rpg.xp.XpColonie.Camp;
import fr.kodistan.interregne.rpg.xp.XpColonie.Source;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Colony XP rules for the skill tree (docs/rpg-xp.md): amounts per source, the relais paid instead of the building,
 * who counts as a member, and who counts as present in a siege.
 */
class XpColonieTest
{
    private static final ResourceLocation OVERWORLD = ResourceLocation.withDefaultNamespace("overworld");
    private static final ResourceLocation NETHER = ResourceLocation.withDefaultNamespace("the_nether");
    private static final BlockPos HDV = new BlockPos(100, 64, 100);
    private static final int ZONE = 192;

    @BeforeAll
    static void config()
    {
        Defaults.load();
    }

    @Test
    void lesMontantsParDefautSontCeuxDeLaConception()
    {
        assertEquals(250, Config.XP_COLONIE_HDV_PAR_NIVEAU.get());
        assertEquals(30, Config.XP_COLONIE_BATIMENT_PAR_NIVEAU.get());
        assertEquals(200, Config.XP_COLONIE_ROUTE.get());
        assertEquals(200, Config.XP_COLONIE_RELAIS.get());
        assertEquals(400, Config.XP_COLONIE_SIEGE.get());
    }

    @Test
    void hotelDeVilleUnGrosGainParNiveauDepuisLeDeux()
    {
        assertEquals(0, XpColonie.montant(Source.HOTEL_DE_VILLE, 1), "level 1 is the founding, not a level-up");
        assertEquals(500, XpColonie.montant(Source.HOTEL_DE_VILLE, 2));
        assertEquals(1250, XpColonie.montant(Source.HOTEL_DE_VILLE, 5));
    }

    @Test
    void batimentSelonLeNiveauAtteint()
    {
        assertEquals(0, XpColonie.montant(Source.BATIMENT, 0));
        assertEquals(30, XpColonie.montant(Source.BATIMENT, 1));
        assertEquals(90, XpColonie.montant(Source.BATIMENT, 3));
        assertEquals(150, XpColonie.montant(Source.BATIMENT, 5));
    }

    @Test
    void routeEtSiegeSansNiveau()
    {
        assertEquals(200, XpColonie.montant(Source.ROUTE, 0));
        assertEquals(200, XpColonie.montant(Source.ROUTE, 7));
        assertEquals(400, XpColonie.montant(Source.SIEGE, 0));
    }

    @Test
    void relaisNiveauUnPayeALaPlaceDuBatimentJamaisEnPlus()
    {
        assertEquals(Source.RELAIS, XpColonie.sourceChantier(false, true));
        assertEquals(Source.BATIMENT, XpColonie.sourceChantier(false, false));
        assertEquals(Source.HOTEL_DE_VILLE, XpColonie.sourceChantier(true, false));
        final int relais1 = XpColonie.montant(XpColonie.sourceChantier(false, true), 1);
        assertEquals(200, relais1, "exactly 200, not 230");
        assertEquals(XpColonie.montant(Source.BATIMENT, 2), XpColonie.montant(Source.RELAIS, 2), "its upgrades count as buildings");
        assertEquals(XpColonie.montant(Source.BATIMENT, 4), XpColonie.montant(Source.RELAIS, 4));
    }

    @Test
    void rangsHostileEtNeutreExclus()
    {
        assertTrue(XpColonie.membreReel(false, false));
        assertFalse(XpColonie.membreReel(true, false));
        assertFalse(XpColonie.membreReel(false, true));

        final UUID proprio = UUID.randomUUID();
        final UUID officier = UUID.randomUUID();
        final UUID ami = UUID.randomUUID();
        final UUID hostile = UUID.randomUUID();
        final UUID neutre = UUID.randomUUID();
        final UUID inconnu = UUID.randomUUID();
        final IColony colonie = colonie(Map.of(proprio, IPermissions.OWNER_RANK_ID, officier, IPermissions.OFFICER_RANK_ID, ami, IPermissions.FRIEND_RANK_ID,
          hostile, IPermissions.HOSTILE_RANK_ID, neutre, IPermissions.NEUTRAL_RANK_ID));

        assertTrue(XpColonie.membreReel(colonie, proprio));
        assertTrue(XpColonie.membreReel(colonie, officier));
        assertTrue(XpColonie.membreReel(colonie, ami));
        assertFalse(XpColonie.membreReel(colonie, hostile), "listed in the permissions, but hostile");
        assertFalse(XpColonie.membreReel(colonie, neutre));
        assertFalse(XpColonie.membreReel(colonie, inconnu));
        assertFalse(XpColonie.membreReel(null, proprio));
    }

    @Test
    void chaqueMembreConnecteUneSeuleFoisMemeDansDeuxColonies()
    {
        final UUID a = UUID.randomUUID();
        final UUID b = UUID.randomUUID();
        final UUID hostile = UUID.randomUUID();
        final IColony une = colonie(Map.of(a, IPermissions.OWNER_RANK_ID, hostile, IPermissions.HOSTILE_RANK_ID));
        final IColony deux = colonie(Map.of(a, IPermissions.FRIEND_RANK_ID, b, IPermissions.OWNER_RANK_ID));

        final List<UUID> connectes = List.of(hostile, a, b, a);
        final List<UUID> gagnants = XpColonie.filtrer(connectes, u -> u, u -> XpColonie.membreReel(une, u) || XpColonie.membreReel(deux, u));
        assertEquals(List.of(a, b), gagnants);
    }

    @Test
    void presentMemeDimensionDansLaZone()
    {
        assertTrue(XpColonie.present(OVERWORLD, HDV.offset(50, 0, 50), OVERWORLD, HDV, ZONE, Camp.MEMBRE));
        assertTrue(XpColonie.present(OVERWORLD, HDV.offset(ZONE, 0, 0), OVERWORLD, HDV, ZONE, Camp.MEMBRE), "the edge counts");
    }

    @Test
    void absentDansUneAutreDimensionALaMemePosition()
    {
        assertFalse(XpColonie.present(NETHER, HDV, OVERWORLD, HDV, ZONE, Camp.MEMBRE));
    }

    @Test
    void absentHorsZone()
    {
        assertFalse(XpColonie.present(OVERWORLD, HDV.offset(ZONE + 1, 0, 0), OVERWORLD, HDV, ZONE, Camp.MEMBRE));
        assertFalse(XpColonie.present(OVERWORLD, HDV.offset(150, 0, 150), OVERWORLD, HDV, ZONE, Camp.MEMBRE));
    }

    @Test
    void nonMembreJamaisPresent()
    {
        assertFalse(XpColonie.present(OVERWORLD, HDV, OVERWORLD, HDV, ZONE, Camp.AUCUN));
        assertEquals(Camp.AUCUN, XpColonie.camp(false, false));
        assertEquals(Camp.MEMBRE, XpColonie.camp(false, true));
    }

    @Test
    void commandantToujoursCompte()
    {
        assertEquals(Camp.COMMANDANT, XpColonie.camp(true, false));
        assertTrue(XpColonie.present(NETHER, HDV.offset(5000, 0, 0), OVERWORLD, HDV, ZONE, Camp.COMMANDANT));
        assertTrue(XpColonie.present(null, null, OVERWORLD, HDV, ZONE, Camp.COMMANDANT));
    }

    @Test
    void chantierGratuitMarqueUneSeuleFois()
    {
        ChantiersGratuits.vider();
        final BlockPos ordre = new BlockPos(10, 70, -3);
        assertFalse(ChantiersGratuits.consommer(1, ordre));
        ChantiersGratuits.marquer(1, ordre);
        assertFalse(ChantiersGratuits.consommer(2, ordre), "another colony at the same spot is another job");
        assertFalse(ChantiersGratuits.consommer(1, ordre.above()));
        assertTrue(ChantiersGratuits.consommer(1, ordre));
        assertFalse(ChantiersGratuits.consommer(1, ordre), "a mark answers once");
    }

    /** A colony whose permissions know these ranks by id; anyone else is neutral, as in MineColonies. */
    private static IColony colonie(final Map<UUID, Integer> rangs)
    {
        final Rank hostile = new Rank(IPermissions.HOSTILE_RANK_ID, "Hostile", false, true);
        final Rank neutre = new Rank(IPermissions.NEUTRAL_RANK_ID, "Neutral", false, true);
        final IPermissions permissions = (IPermissions) Proxy.newProxyInstance(IPermissions.class.getClassLoader(), new Class<?>[] {IPermissions.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getRankHostile" -> hostile;
              case "getRankNeutral" -> neutre;
              case "getRank" -> {
                  if (args.length == 1 && args[0] instanceof UUID uuid)
                  {
                      final Integer id = rangs.get(uuid);
                      if (id == null || id == IPermissions.NEUTRAL_RANK_ID)
                      {
                          yield neutre;
                      }
                      yield id == IPermissions.HOSTILE_RANK_ID ? hostile : new Rank(id, "rang " + id, false, true);
                  }
                  throw new UnsupportedOperationException(method.toString());
              }
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              default -> throw new UnsupportedOperationException(method.toString());
          });
        return (IColony) Proxy.newProxyInstance(IColony.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getPermissions" -> permissions;
            case "getID" -> 1;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> throw new UnsupportedOperationException(method.toString());
        });
    }
}
