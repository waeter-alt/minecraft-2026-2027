package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.requestable.Tool;
import com.minecolonies.api.equipment.ModEquipmentTypes;
import com.minecolonies.api.equipment.registry.EquipmentTypeEntry;
import com.minecolonies.core.datalistener.DiseasesListener;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.AlerteGenre;
import fr.kodistan.interregne.colony.Alertes;
import fr.kodistan.interregne.colony.Intendance;
import fr.kodistan.interregne.colony.IntendanceDesk;
import fr.kodistan.interregne.mixin.CitizenDiseaseAccessor;
import fr.kodistan.interregne.network.AlertesPayload;
import fr.kodistan.interregne.network.IntendanceQuotePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The server finds the town's problems by itself, the automatic purchases off as they are by default ({@link Alertes}). */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class AlertesTests
{
    private AlertesTests()
    {
    }

    @GameTest(template = "empty", batch = "alertes", timeoutTicks = 400)
    public static void unMaladeEtUnAffameSontAnnonces(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final IColony town = AdminTests.town(helper, player, "Alerte", new BlockPos(2, 2, 2));
        final Runnable fin = () -> {
            IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
            ArenaSessionTests.leave(player);
        };
        final ICitizenData malade = town.getCitizenManager().createAndRegisterCivilianData();
        final ICitizenData affame = town.getCitizenManager().createAndRegisterCivilianData();
        essai(fin, () -> {
            EcoTests.check(helper, !Config.INTENDANCE.get(), "les achats automatiques sont coupés, comme par défaut");
            ((CitizenDiseaseAccessor) malade.getCitizenDiseaseHandler()).interregne$setDisease(DiseasesListener.getDiseases().get(0));
            malade.setSaturation(20);
            affame.setSaturation(0);
        });
        // Two looks at least after the first sight, 2 s apart
        helper.runAfterDelay(130, () -> essai(fin, () -> {
            final AlertesPayload dit = Alertes.dit(player.getUUID(), town.getID());
            final IntendanceQuotePayload page = IntendanceDesk.quote(town);
            EcoTests.check(helper, dit != null, "le membre connecté est prévenu, hôtel de ville fermé");
            EcoTests.expect(helper, page.care().size() + page.supplies().size(), dit.total(), "l'état envoyé et la page");
            EcoTests.check(helper, dit.malades() >= 1 && dit.affames() >= 1 && dit.calme(), "un malade et un affamé, hors assaut : " + dit);
            EcoTests.expect(helper, dit.malades(), Alertes.annonces(town.getID(), AlerteGenre.MALADE), "malades annoncés");
            EcoTests.expect(helper, dit.affames(), Alertes.annonces(town.getID(), AlerteGenre.FAIM), "affamés annoncés");
            town.getCitizenManager().getCitizens().forEach(citizen -> {
                citizen.getCitizenDiseaseHandler().cure();
                citizen.setSaturation(20);
            });
        }));
        helper.runAfterDelay(220, () -> {
            essai(fin, () -> {
                final AlertesPayload dit = Alertes.dit(player.getUUID(), town.getID());
                EcoTests.check(helper, dit != null && dit.malades() == 0 && dit.affames() == 0, "tout est réglé, la pastille suit : " + dit);
            });
            fin.run();
            helper.succeed();
        });
    }

    /** A pickaxe nobody can bring is told after a while; a guard's sword has no banner nor badge. */
    @GameTest(template = "empty", batch = "alertes_outil", timeoutTicks = 400)
    public static void unOutilQuiManqueEstAnnonce(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final IColony town = AdminTests.town(helper, player, "Outil", new BlockPos(2, 2, 2));
        final Runnable fin = () -> {
            IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
            ArenaSessionTests.leave(player);
        };
        essai(fin, () -> {
            final IBuilding hutte = town.getBuildingManager().getTownHall();
            // MineColonies looks for it in the town for three minutes before it asks the players: straight to them here
            final IRequestManager demandes = town.getRequestManager();
            for (final EquipmentTypeEntry outil : List.of(ModEquipmentTypes.pickaxe.get(), ModEquipmentTypes.sword.get()))
            {
                demandes.reassignRequest(hutte.createRequest(new Tool(outil, 0, 1), false), List.of(demandes.getRetryingRequestResolver().getId()));
            }
        });
        helper.runAfterDelay(60, () -> essai(fin, () ->
          EcoTests.expect(helper, 0, Alertes.annonces(town.getID(), AlerteGenre.OUTIL), "outils annoncés trop tôt : l'entrepôt peut encore servir")));
        helper.runAfterDelay(220, () -> essai(fin, () -> {
            final AlertesPayload dit = Alertes.dit(player.getUUID(), town.getID());
            final IntendanceQuotePayload page = IntendanceDesk.quote(town);
            EcoTests.check(helper, dit != null, "le membre connecté est prévenu, hôtel de ville fermé");
            EcoTests.expect(helper, 1, Alertes.annonces(town.getID(), AlerteGenre.OUTIL), "outils annoncés, sans l'épée");
            EcoTests.expect(helper, 2, page.supplies().size(), "demandes à la page de l'Intendance");
            EcoTests.expect(helper, page.care().size() + page.supplies().size(), dit.total(), "l'état envoyé et la page");
            EcoTests.expect(helper, dit.malades() + dit.affames() + 1, dit.pastille(), "la pastille : l'outil, pas l'épée");
            Intendance.supplies(town).buyable().forEach(achat -> EcoTests.check(helper, Intendance.deliver(town, achat), "livré : " + achat.stack()));
        }));
        helper.runAfterDelay(310, () -> {
            essai(fin, () -> EcoTests.expect(helper, IntendanceDesk.quote(town).care().size(), Alertes.dit(player.getUUID(), town.getID()).total(),
              "outils livrés, l'état suit"));
            fin.run();
            helper.succeed();
        });
    }

    /** Runs a step; the town and the player go away when it fails. */
    private static void essai(final Runnable fin, final Runnable etape)
    {
        try
        {
            etape.run();
        }
        catch (final RuntimeException e)
        {
            fin.run();
            throw e;
        }
    }
}
