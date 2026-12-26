package fr.kodistan.interregne.client.dev;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.catalogue.StylePacks;
import fr.kodistan.interregne.client.catalogue.StyleScreen;
import fr.kodistan.interregne.client.colony.NomVilleScreen;
import fr.kodistan.interregne.client.colony.RefusFondation;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * UiShot {@code ecrans} targets: the screens of task C of the tutorial's rework (style gallery first, our founding window and
 * its refusal, the catalogue's stars, the build mode's series and Catalogue button).
 * <ul>
 * <li>{@code style-premier} (nothing chosen, nothing ticked) and {@code style-premier-choisi} (a picture clicked);</li>
 * <li>{@code nom-vide}, {@code nom-rempli}, {@code nom-refus};</li>
 * <li>{@code catalogue-etoiles}: the « Loge tes habitants » stage forced (town hall and warehouse done), as first opened;
 * {@code catalogue-etoiles-categorie}: Fondamentaux clicked; {@code catalogue-sans-ville}: before founding, no « débloqués »
 * count;</li>
 * <li>{@code construction-serie}: the same stage, the house being placed, one already down (« Habitations : 1 / 5 »);</li>
 * <li>{@code construction-refus}: the same stage, a house set down on the town hall: the grey button with the reason, the line
 * of keys at the bottom (tour 1, E2 and E3); {@code construction-refus-hors-tuto}: the same without the tutorial (the grey
 * button, no line of keys).</li>
 * </ul>
 * The two last ones turn the tutorial on with a made-up state, so the stars and the count read it as in a game.
 */
public final class EcransShots
{
    private EcransShots()
    {
    }

    public static void add(final List<UiScenarios.Target> targets)
    {
        final Minecraft mc = Minecraft.getInstance();
        targets.add(new UiScenarios.Target("style-premier", 60, () -> mc.setScreen(StyleScreen.premierChoix(() -> mc.setScreen(null)))));
        targets.add(new UiScenarios.Target("style-premier-choisi", 60, () -> mc.setScreen(StyleScreen.premierChoix(() -> mc.setScreen(null)).selectionnerPourUiShot(2))));
        targets.add(new UiScenarios.Target("nom-vide", 10, () -> mc.setScreen(NomVilleScreen.pourUiShot(""))));
        targets.add(new UiScenarios.Target("nom-rempli", 10, () -> mc.setScreen(NomVilleScreen.pourUiShot("Bourg-Épine"))));
        targets.add(new UiScenarios.Target("nom-refus", 10, () -> mc.setScreen(NomVilleScreen.refusPourUiShot(RefusFondation.TROP_PRES_VILLE, 8))));
        targets.add(new UiScenarios.Target("nom-refus-cite", 10, () -> mc.setScreen(NomVilleScreen.refusPourUiShot(fr.kodistan.interregne.colony.FondationLimites.CLE_CITE, 240))));
        targets.add(new UiScenarios.Target("catalogue-etoiles", 60, () -> {
            loger();
            DevOverrides.townHallLevel = 1;
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FUNDAMENTALS);
        }));
        targets.add(new UiScenarios.Target("catalogue-etoiles-categorie", 60, () -> {
            loger();
            DevOverrides.townHallLevel = 1;
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FUNDAMENTALS);
            if (mc.screen instanceof CatalogueScreen catalogue)
            {
                catalogue.categoryForUiShot(CatalogueIndex.Need.FUNDAMENTALS);
            }
        }));
        targets.add(new UiScenarios.Target("catalogue-sans-ville", 60, () -> {
            ClientTutorial.setSuspended(false);
            ClientTutorial.apply(new TutorialSyncPayload("", "", true, false, false, Map.of(), Set.of(), Set.of(), Set.of(), Set.of(), Parcours.FONDER, 0));
            fr.kodistan.interregne.client.colony.VilleJoueur.sansVillePourUiShot = true;
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FUNDAMENTALS);
            if (mc.screen instanceof CatalogueScreen catalogue)
            {
                catalogue.categoryForUiShot(CatalogueIndex.Need.FUNDAMENTALS);
            }
        }));
        targets.add(new UiScenarios.Target("construction-serie", 100, () -> {
            loger();
            StructurePacks.ensureSelectedPack();
            StylePacks.ensureOfferedSelection();
            final StructurePackMeta pack = StructurePacks.getSelectedPack();
            CatalogueIndex.of(pack.getName(), mc.level.registryAccess()).thenAcceptAsync(entries -> entries.stream()
              .filter(e -> "residence".equals(e.buildingId())).findFirst().ifPresent(entry -> {
                  if (BuildMode.begin(entry, 0))
                  {
                      mc.setScreen(new BuildModeScreen("residence"));
                  }
              }), mc);
        }));
        // La ligne verte que le serveur envoie quand le chemin est posé : cadre vert, pas la plaque rouge des refus
        targets.add(new UiScenarios.Target("construction-chemin", 100, () -> {
            loger();
            StructurePacks.ensureSelectedPack();
            StylePacks.ensureOfferedSelection();
            final StructurePackMeta pack = StructurePacks.getSelectedPack();
            CatalogueIndex.of(pack.getName(), mc.level.registryAccess()).thenAcceptAsync(entries -> entries.stream()
              .filter(e -> "residence".equals(e.buildingId())).findFirst().ifPresent(entry -> {
                  if (BuildMode.begin(entry, 0))
                  {
                      mc.setScreen(new BuildModeScreen("residence"));
                      BuildMode.onChat(new net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System(
                        net.minecraft.network.chat.Component.literal("Chemin posé, payé 36 couronnes du Trésor.").withStyle(net.minecraft.ChatFormatting.GREEN), false));
                  }
              }), mc);
        }));
        targets.add(new UiScenarios.Target("construction-refus", 100, () -> {
            loger();
            surLHotelDeVille();
        }));
        targets.add(new UiScenarios.Target("construction-refus-hors-tuto", 100, () -> {
            ClientTutorial.setSuspended(true);
            surLHotelDeVille();
        }));
    }

    /**
     * A house set down right on the town hall of the colony nearby: a sure refusal.
     */
    private static void surLHotelDeVille()
    {
        final Minecraft mc = Minecraft.getInstance();
        final com.minecolonies.api.colony.IColonyView colony = com.minecolonies.api.colony.IColonyManager.getInstance()
          .getClosestColonyView(mc.level, mc.player.blockPosition());
        if (colony == null || colony.getTownHall() == null)
        {
            return;
        }
        final net.minecraft.core.BlockPos hall = colony.getTownHall().getPosition();
        StructurePacks.ensureSelectedPack();
        StylePacks.ensureOfferedSelection();
        final StructurePackMeta pack = StructurePacks.getSelectedPack();
        CatalogueIndex.of(pack.getName(), mc.level.registryAccess()).thenAcceptAsync(entries -> entries.stream()
          .filter(e -> "residence".equals(e.buildingId())).findFirst().ifPresent(entry -> {
              if (BuildMode.showForUiShot(entry.variants().get(0), entry.name(), hall.below(), com.ldtteam.structurize.api.RotationMirror.NONE))
              {
                  mc.setScreen(new BuildModeScreen("residence"));
              }
          }), mc);
    }

    /**
     * The tutorial on, at « Loge tes habitants »: town hall founded and opened, warehouse built and opened, one house placed.
     */
    private static void loger()
    {
        fr.kodistan.interregne.client.colony.VilleJoueur.sansVillePourUiShot = false;
        ClientTutorial.setSuspended(false);
        ClientTutorial.apply(new TutorialSyncPayload("", "Bourg-Épine", true, false, false,
          Map.of("townhall", List.of(1), "warehouse", List.of(1), "residence", List.of(0)), Set.of(), Set.of("townhall", "warehouse"),
          Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK), Set.of(), Parcours.LOGER, 0));
    }
}
