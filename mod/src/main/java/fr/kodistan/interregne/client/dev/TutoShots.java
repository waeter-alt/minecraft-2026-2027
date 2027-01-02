package fr.kodistan.interregne.client.dev;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.mojang.blaze3d.platform.NativeImage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.catalogue.StylePacks;
import fr.kodistan.interregne.client.catalogue.StyleScreen;
import fr.kodistan.interregne.client.colony.ClientFondation;
import fr.kodistan.interregne.client.colony.NomVilleScreen;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.colony.FondationPayload;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
import fr.kodistan.interregne.client.tutorial.Bulle;
import fr.kodistan.interregne.client.tutorial.CarteHud;
import fr.kodistan.interregne.client.tutorial.consigne.Changement;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Explication;
import fr.kodistan.interregne.client.tutorial.ExplicationScreen;
import fr.kodistan.interregne.client.tutorial.Visite;
import fr.kodistan.interregne.client.tutorial.VisiteScreen;
import fr.kodistan.interregne.client.tutorial.Conseil;
import fr.kodistan.interregne.client.tutorial.GesteHud;
import fr.kodistan.interregne.client.tutorial.Conseils;
import fr.kodistan.interregne.client.warehouse.MagicCircles;
import fr.kodistan.interregne.network.BandeauPayload;
import fr.kodistan.interregne.network.MagicTransferPayload;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.client.tutorial.PremierChevalClient;
import fr.kodistan.interregne.ecurie.PremierCheval;
import fr.kodistan.interregne.ecurie.PremierChevalPayload;
import fr.kodistan.interregne.tutorial.Butin;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * UiShot {@code tuto} targets: each tip of the new tutorial in its state (a made-up course state, the screen opened as a
 * player would, clicks simulated where the tip needs one), then four automatic checks written to
 * {@code uishot/tuto-controle.txt} under the target's name and size:
 * <ul>
 * <li>{@code conseil <id>}: the tip expected is the one drawn ({@code ! attendu …} otherwise);</li>
 * <li>{@code hors-cible}: the bubble never touches its target's frame;</li>
 * <li>{@code dans-ecran}: the bubble lies wholly on the screen;</li>
 * <li>{@code texte-entier}: every word of the sentence is in the drawn lines, none wider than the bubble;</li>
 * <li>{@code souris}: the bubble's pixels are the same with the mouse off the screen and on the bubble's middle.</li>
 * </ul>
 * Needs a world with the player's town (SandboxV2) for the hub and building targets; others work anywhere.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class TutoShots
{
    /** Ticks a tuto target waits before UiShot shoots: room for the clicks and the mouse check, the bubble settled. */
    private static final int SETTLE = 70;
    private static final int CHECK_AT = 40;
    private static final int HOVER_AT = 48;

    private record Clic(int tick, Consumer<Screen> action)
    {
    }

    /** The target being checked now, or null. */
    @Nullable
    private static String name;
    @Nullable
    private static String attendu;
    private static List<Clic> clics = List.of();
    private static int ticks;
    @Nullable
    private static Box bulle;
    @Nullable
    private static int[] avant;
    private static final List<String> lignes = new ArrayList<>();
    /** The made-up state of the target: put back each tick, the integrated server syncing the real one now and then. */
    @Nullable
    private static TutorialSyncPayload force;
    /** The rival town and the diplomacy list of a war act target (tuto n°2), put back each tick like {@link #force}. */
    @Nullable
    private static fr.kodistan.interregne.network.RivaleSyncPayload rivaleForce;
    @Nullable
    private static fr.kodistan.interregne.network.DiplomacySyncPayload diploForce;

    /** The warehouse's crates of a Relais target, put back each tick like {@link #force}. */
    @Nullable
    private static List<Integer> caissesForce;

    /** The card target being checked now, or null. */
    @Nullable
    private static String carteNom;
    private static int carteTicks;
    private static int carteControle;
    /** What happens a few ticks after the card settled (an objective paid for real), or null. */
    @Nullable
    private static Runnable carteApres;
    private static final String TERRAFORMATION = "terraformation";
    /** What is paid when « Aplanis une zone » opens: the houses, not the path yet (it comes right after). */
    private static final Set<String> AVANT_TERRA = Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.BINOME, Parcours.LOGER);

    private TutoShots()
    {
    }

    /** Made-up states are on screen: nothing of the tutorial opens by itself over them. */
    public static boolean enCours()
    {
        return force != null;
    }

    public static void add(final List<UiScenarios.Target> targets, final IColonyView colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Map<String, IBuildingView> types = new HashMap<>();
        if (colony != null)
        {
            for (final IBuildingView view : colony.getBuildings())
            {
                types.putIfAbsent(view.getBuildingType().getRegistryName().getPath(), view);
            }
        }
        final String key = colony == null ? "" : colony.getDimension().location() + "|" + colony.getID();

        // --- Act 1: no town ---
        target(targets, "tuto-style-images", "style.images", List.of(), () -> {
            sansVille();
            mc.setScreen(StyleScreen.premierChoix(() -> mc.setScreen(null)));
        });
        target(targets, "tuto-style-valider", "style.valider", List.of(), () -> {
            sansVille();
            mc.setScreen(StyleScreen.premierChoix(() -> mc.setScreen(null)).selectionnerPourUiShot(2));
        });
        target(targets, "tuto-cat-categorie", "cat.fonder.categorie", List.of(), () -> {
            sansVille();
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FOOD);
        });
        target(targets, "tuto-cat-carte", "cat.fonder.carte", List.of(new Clic(12, s -> clic(s, Anchors.category("FUNDAMENTALS")))), () -> {
            sansVille();
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FUNDAMENTALS);
        });
        target(targets, "tuto-cat-placer", "cat.fonder.placer", List.of(new Clic(12, s -> clic(s, Anchors.category("FUNDAMENTALS"))),
          new Clic(24, s -> clic(s, Anchors.card("townhall")))), () -> {
            sansVille();
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FUNDAMENTALS);
        });
        target(targets, "tuto-pose-choisir", "pose.fonder.choisir", List.of(), () -> {
            sansVille();
            construction("townhall");
        });
        target(targets, "tuto-nom-vide", "nom.champ", List.of(), () -> {
            sansVille();
            mc.setScreen(NomVilleScreen.pourUiShot(""));
        });
        target(targets, "tuto-nom-rempli", "nom.fonder", List.of(), () -> {
            sansVille();
            mc.setScreen(NomVilleScreen.pourUiShot("Bourg-Épine"));
        });
        // The card and the wand's gesture, in the world (request: commands=item replace entity @p hotbar.0 with structurize:sceptergold)
        carte(targets, "tuto-carte-fonder", () -> {
            sansVille();
            mc.player.getInventory().selected = 0;
            mc.setScreen(null);
        });

        // Wand in the bar, not in hand: the card alone, no gesture
        carte(targets, "tuto-carte-explorer", () -> {
            sansVille();
            mc.player.getInventory().selected = 4;
            mc.setScreen(null);
        });
        // Past the Empire's limit: the red message, then (long settled) its mark
        for (final boolean marque : new boolean[] {false, true})
        {
            targets.add(new UiScenarios.Target(marque ? "tuto-limite-marque" : "tuto-limite-message", marque ? SETTLE + 100 : SETTLE, () -> {
                sansVille();
                ClientMusic.setCityZone(CityZone.square(mc.level.dimension().location().toString(), mc.player.getX() + 3010, mc.player.getZ(), 20));
                ClientFondation.set(new FondationPayload(new FondationLimites.Limites(300, 900, 3000), List.of()));
                fr.kodistan.interregne.client.tutorial.LimiteHud.oublier();
                mc.player.getInventory().selected = 4;
                mc.setScreen(null);
            }));
        }

        // Founding too close to the imperial city: the card « sors de la cité », then the build mode's red line
        carte(targets, "tuto-carte-sortie", () -> {
            sansVille();
            citeAutour();
            mc.player.getInventory().selected = 0;
            mc.setScreen(null);
        });
        // The zone's sign and the town's sign with the card on screen: beside it, under it, or the card steps aside (scale 4)
        carte(targets, "tuto-carte-zone", () -> {
            sansVille();
            citeAutour();
            mc.player.getInventory().selected = 4;
            mc.setScreen(null);
            fr.kodistan.interregne.client.zone.PanneauZone.apercu(fr.kodistan.interregne.zone.ZoneImperiale.CITE);
            UiScenarios.apresCapture(fr.kodistan.interregne.client.zone.PanneauZone::relacher);
        });
        carte(targets, "tuto-carte-enseigne", () -> {
            etat(key, Map.of("townhall", List.of(1)), Set.of(), Set.of("townhall"), Set.of(Parcours.FONDER, Parcours.DIRIGER), Parcours.STOCK);
            fr.kodistan.interregne.client.dev.DevOverrides.bannerCrate = "bois";
            UiScenarios.apresCapture(() -> fr.kodistan.interregne.client.dev.DevOverrides.bannerCrate = null);
        });
        // The free horse's card, at its first step: « Va chercher ton cheval »
        carte(targets, "tuto-carte-cheval", () -> {
            sansVille();
            citeAutour();
            PremierChevalClient.receive(new PremierChevalPayload(PremierCheval.PARLER, mc.player.blockPosition().offset(20, 0, 0)));
            mc.player.getInventory().selected = 0;
            mc.setScreen(null);
        });
        target(targets, "tuto-pose-cite", "pose.fonder.choisir", List.of(), () -> {
            sansVille();
            citeAutour();
            construction("townhall");
        });

        // --- Act 2: the player's town ---
        if (colony == null)
        {
            return;
        }
        target(targets, "tuto-cat-entrepot", "cat.stock.carte", List.of(new Clic(12, s -> clic(s, Anchors.category("FUNDAMENTALS")))), () -> {
            etat(key, Map.of("townhall", List.of(1)), Set.of(), Set.of("townhall"), Set.of(Parcours.FONDER, Parcours.DIRIGER), Parcours.STOCK);
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FUNDAMENTALS);
        });
        carte(targets, "tuto-carte-loger", () -> {
            loger(key, 2);
            mc.player.getInventory().selected = 4;
            mc.setScreen(null);
        });
        // No bubble for the houses: the dock (« Encore 4 ») says what is left, a bubble covered the house
        target(targets, "tuto-pose-maisons", null, List.of(), () -> {
            loger(key, 2);
            // He placed his town hall and his warehouse
            appliquer(new TutorialSyncPayload(key, "Bourg-Épine", true, false, false, Map.of("townhall", List.of(1), "warehouse", List.of(1), "residence",
              List.of(0, 0)), Set.of(), Set.of("townhall", "warehouse"), Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK),
              Set.of(), Parcours.LOGER, 0));
            construction("residence");
        });
        // After level 2 (tour 1, T3; bloc B): « Fais grandir ta ville », grievance, garrison, wall, crates, decoration
        carte(targets, "tuto-carte-grandir", () -> {
            apres(key, Set.of(), Parcours.DOLEANCES);
            mc.setScreen(null);
        });
        carte(targets, "tuto-carte-ameliorer", () -> {
            apres(key, Set.of(), Parcours.AMELIORER, false);
            mc.setScreen(null);
        });
        carte(targets, "tuto-carte-carte", () -> {
            apres(key, Set.of(), Parcours.CARTE, false);
            mc.setScreen(null);
        });
        carte(targets, "tuto-carte-chemin", () -> {
            chemins(key);
            mc.setScreen(null);
        });
        // --- Bloc B: the binôme (mock-up carteTuto), then the three new objectives after level 2 ---
        carte(targets, "tuto-carte-binome", () -> {
            binome(key, false);
            mc.setScreen(null);
        });
        carte(targets, "tuto-carte-binome-seul", () -> {
            binome(key, true);
            seul(colony);
            mc.setScreen(null);
        });
        carte(targets, "tuto-carte-murailles", () -> {
            apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT), Parcours.MURAILLES);
            mc.setScreen(null);
        });
        // Right after « Ta ville tient debout ! »: the « À découvrir » chapter, its dots, never the end card yet (naif-2)
        carte(targets, "tuto-carte-decouvrir", () -> {
            apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT, Parcours.MURAILLE, Parcours.RECOLTE, Parcours.DECORE, Parcours.LUE), "");
            mc.setScreen(null);
        });
        carte(targets, "tuto-carte-fin", () -> {
            apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT, Parcours.MURAILLE, Parcours.RECOLTE, Parcours.DECORE), Parcours.FIN);
            fr.kodistan.interregne.client.rpg.classes.ClientClasses.forcer(null, false);
            mc.setScreen(null);
        });
        // --- The war act (tuto n°2): each task of the card, the rival 300 blocks away ---
        carte(targets, "tuto-carte-repousse", () -> guerre(key, Set.of(), fr.kodistan.interregne.network.RivaleSyncPayload.APPROCHE));
        carte(targets, "tuto-carte-repousse-assaut", () -> guerre(key, Set.of(), fr.kodistan.interregne.network.RivaleSyncPayload.ASSAUT));
        carte(targets, "tuto-carte-signal", () -> {
            guerre(key, Set.of(), fr.kodistan.interregne.network.RivaleSyncPayload.ASSAUT);
            SignalShots.figer(fr.kodistan.interregne.network.SignalDefensePayload.Genre.REPLI, fr.kodistan.interregne.network.SignalDefensePayload.Camp.SIEN);
            UiScenarios.apresCapture(() -> fr.kodistan.interregne.client.war.BandeauGuerre.figer(null));
        });
        carte(targets, "tuto-carte-signal-assaut", () -> {
            guerre(key, Set.of(), fr.kodistan.interregne.network.RivaleSyncPayload.ASSAUT);
            CarteHud.forcerBarres(null);
            final Runnable ranger = SignalShots.barres(Minecraft.getInstance());
            SignalShots.figer(fr.kodistan.interregne.network.SignalDefensePayload.Genre.REPLI, fr.kodistan.interregne.network.SignalDefensePayload.Camp.SIEN);
            UiScenarios.apresCapture(() -> {
                fr.kodistan.interregne.client.war.BandeauGuerre.figer(null);
                ranger.run();
            });
        });
        carte(targets, "tuto-carte-reconstruire", () -> guerre(key, Set.of(), fr.kodistan.interregne.network.RivaleSyncPayload.RECONSTRUIRE));
        carte(targets, "tuto-carte-attaquer", () -> guerre(key, Set.of(Parcours.REPOUSSE), fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE));
        carte(targets, "tuto-carte-prendre",
          () -> guerre(key, Set.of(Parcours.REPOUSSE, Parcours.ATTAQUE), fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE));
        // --- The hard states of the card (tuto-interface, lot A) ---
        final Set<String> debut = Set.of(Parcours.FONDER, Parcours.DIRIGER);
        carte(targets, "tuto-carte-diriger", () -> etat(key, Map.of("townhall", List.of(1)), Set.of(), Set.of(), Set.of(Parcours.FONDER), Parcours.DIRIGER));
        carte(targets, "tuto-carte-stock", () -> etat(key, Map.of("townhall", List.of(1)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK));
        carte(targets, "tuto-carte-stock-chantier",
          () -> etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(0)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK));
        carte(targets, "tuto-carte-stock-ouvrir",
          () -> etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK));
        final Map<String, List<Integer>> acte2 = Map.of("townhall", List.of(1), "warehouse", List.of(1), "residence", List.of(1, 1, 1, 1, 1));
        final Set<String> ouverts = Set.of("townhall", "warehouse");
        final Set<String> chemins = new java.util.HashSet<>(Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.BINOME, Parcours.LOGER, Parcours.CHEMINS));
        final Set<String> gestes = new java.util.HashSet<>(Set.of(Parcours.INVITATION, Parcours.CHEMIN));
        if (Parcours.byId(TERRAFORMATION) != null)
        {
            // Just before the path: the houses placed, nothing traced yet
            carte(targets, "tuto-carte-terraformation", () -> etat(key, acte2, Set.of(Parcours.INVITATION), ouverts, AVANT_TERRA, TERRAFORMATION));
            chemins.add(TERRAFORMATION);
            gestes.add(Parcours.TERRASSEMENT);
        }
        carte(targets, "tuto-carte-or2", () -> {
            final Map<String, List<Integer>> b = new HashMap<>(acte2);
            b.put("banque_regionale", List.of(1));
            etat(key, b, Set.copyOf(gestes), ouverts, Set.copyOf(chemins), Parcours.OR);
        });
        carte(targets, "tuto-carte-tout", () -> {
            final Map<String, List<Integer>> b = new HashMap<>(acte2);
            b.putAll(Map.of("banque_regionale", List.of(1), "mine_couronnes", List.of(1), "chickenherder", List.of(1), "cook", List.of(1)));
            final Set<String> payes = new java.util.HashSet<>(chemins);
            payes.addAll(Set.of(Parcours.OR, Parcours.NOURRIR));
            final Set<String> faits = new java.util.HashSet<>(gestes);
            faits.add(Parcours.FILONS);
            etat(key, b, faits, ouverts, payes, Parcours.NIVEAU2);
            CarteHud.forcerPret(true);
        });
        // Rich early, the binôme still to do: the upgrade is not the task yet, its dot only turns gold (decision 9.6)
        carte(targets, "tuto-carte-pret-binome", () -> {
            binome(key, false);
            CarteHud.forcerPret(true);
        });
        carte(targets, "tuto-carte-garnison", () -> {
            apres(key, Set.of(Parcours.SOIN), Parcours.GARNISON);
            final Map<String, List<Integer>> b = new HashMap<>(force.batiments());
            b.put("barracks", List.of(1));
            b.put("combatacademy", List.of(1));
            etat(key, b, force.actions(), force.ouverts(), force.payes(), Parcours.GARNISON);
        });
        carte(targets, "tuto-carte-relance", () -> {
            binome(key, false);
            CarteHud.forcerRelance(true);
        });
        carte(targets, "tuto-carte-relance-explorer", () -> {
            sansVille();
            mc.player.getInventory().selected = 4;
            CarteHud.forcerRelance(true);
        });
        // The change of task at three instants: success and reward, the new task at the centre, the plate reaching the card
        // and, fourth, the middle of the switch from one to the other: never both texts at once (naif-1b, 089)
        for (int i = 0; i < 4; i++)
        {
            final int instant = i;
            carte(targets, "tuto-carte-seq-" + (i + 1), () -> {
                binome(key, false);
                final Changement.Sequence s = new Changement.Sequence("Ouvre ton entrepôt", fr.kodistan.interregne.tutorial.TutorialRewards.ligne(Parcours.STOCK),
                  CarteHud.consigneDuMoment());
                CarteHud.figer(s, instant == 0 ? 800 : instant == 1 ? Changement.debutAnnonce(s) + 900
                                    : instant == 2 ? Changement.duree(s) - 60 : Changement.debutAnnonce(s) + Changement.BASCULE_MS * 3 / 4);
            });
        }
        carte(targets, "tuto-carte-seq-sans", () -> {
            etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK);
            CarteHud.figer(new Changement.Sequence(null, null, CarteHud.consigneDuMoment()), 900);
        });
        // The same change for real, as the server triggers it: the warehouse opened, its objective paid (the « ✓ » banner's
        // packet), the state moved on. Shot during the success, then during the new task's entry
        for (final boolean tard : new boolean[] {false, true})
        {
            carte(targets, tard ? "tuto-carte-vrai-2" : "tuto-carte-vrai-1", tard ? SETTLE : 16, () -> {
                etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK);
                carteApres = () -> {
                    binome(key, false);
                    Bandeaux.montrer("✓ " + Parcours.byId(Parcours.STOCK).titre(), fr.kodistan.interregne.tutorial.TutorialRewards.ligne(Parcours.STOCK), false);
                };
            });
        }
        // A banner the server still sends while the card shows: it goes under the card, never over it
        carte(targets, "tuto-carte-bandeau", () -> {
            apres(key, Set.of(), Parcours.DOLEANCES);
            carteApres = () -> Bandeaux.montrer("Récompense", "+15 Couronnes", false);
        });
        // The card with a site's bar at the top
        carte(targets, "tuto-carte-barre", () -> {
            etat(key, Map.of("townhall", List.of(1)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK);
            CarteHud.forcerBarres(null);
            MaquetteCarte.barre(true);
            UiScenarios.apresCapture(() -> MaquetteCarte.barre(false));
        });
        // The card with the edge arrow and its label (the warehouse to open is off screen). UiShot's camera is fixed: the arrow
        // cannot be brought to the bottom left corner here
        carte(targets, "tuto-carte-fleche",
          () -> etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK));
        // --- Lot D's new bubbles: the path launched, the terraforming, what comes next in a window that stays open ---
        target(targets, "tuto-pose-chemin-lance", "pose.chemin.lance", List.of(new Clic(12, s -> {
            etat(key, acte2, Set.of(Parcours.INVITATION, Parcours.TERRASSEMENT, Parcours.CHEMIN), ouverts, Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK,
              Parcours.BINOME, Parcours.LOGER, Parcours.TERRAFORMATION, Parcours.CHEMINS), Parcours.CHEMINS);
            force = ClientTutorial.state();
        })), () -> {
            chemins(key);
            BuildMode.openPath();
        });
        if (Parcours.byId(TERRAFORMATION) != null)
        {
            final Set<String> avantTerra = AVANT_TERRA;
            final Set<String> faitsAvant = Set.of(Parcours.INVITATION);
            target(targets, "tuto-cat-terra", "cat.terra", List.of(new Clic(12, s -> clic(s, Anchors.category("GROUNDS")))), () -> {
                etat(key, acte2, faitsAvant, ouverts, avantTerra, TERRAFORMATION);
                CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FOOD);
            });
            target(targets, "tuto-pose-terra", "pose.terra", List.of(), () -> {
                etat(key, acte2, faitsAvant, ouverts, avantTerra, TERRAFORMATION);
                BuildMode.openTerra();
            });
            target(targets, "tuto-pose-terra-fait", "pose.terra.fait", List.of(new Clic(12, s -> {
                etat(key, acte2, Set.of(Parcours.INVITATION, Parcours.TERRASSEMENT), ouverts, avantTerra, TERRAFORMATION);
                force = ClientTutorial.state();
            })), () -> {
                etat(key, acte2, faitsAvant, ouverts, avantTerra, TERRAFORMATION);
                BuildMode.openTerra();
            });
        }
        target(targets, "tuto-cat-chemin", "cat.action.categorie", List.of(), () -> {
            chemins(key);
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FOOD);
        });
        target(targets, "tuto-cat-chemin-carte", "cat.chemin", List.of(new Clic(12, s -> clic(s, Anchors.category("GROUNDS")))), () -> {
            chemins(key);
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FOOD);
        });
        target(targets, "tuto-cat-muraille", "cat.muraille", List.of(new Clic(12, s -> clic(s, Anchors.category("WALLS")))), () -> {
            apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT), Parcours.MURAILLES);
            // The walls open at the town hall's level 2, where this step is; the test town's hall is at level 1
            fr.kodistan.interregne.client.dev.DevOverrides.townHallLevel = 2;
            UiScenarios.apresCapture(() -> fr.kodistan.interregne.client.dev.DevOverrides.townHallLevel = null);
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FOOD);
        });
        target(targets, "tuto-cat-decoration", "cat.decoration.carte", List.of(new Clic(12, s -> clic(s, Anchors.category("DECORATION")))), () -> {
            apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT, Parcours.MURAILLE, Parcours.RECOLTE), Parcours.DECORATION);
            CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FOOD);
        });
        final IBuildingView habitation = colony.getBuildings().stream().filter(b -> b.getBuildingLevel() == 1
                                             && b.getBuildingType().getRegistryName().getPath().equals("residence")).findFirst().orElse(null);
        if (habitation != null)
        {
            target(targets, "tuto-habitation-ameliorer", "habitation.ameliorer", List.of(), () -> {
                apres(key, Set.of(), Parcours.AMELIORER, false);
                fr.kodistan.interregne.client.dev.DevOverrides.purse = 40L;
                habitation.openGui(false);
            });
        }
        final IBuildingView hall = types.get("townhall");
        if (hall != null)
        {
            // The hub opened on another page while the upgrade is followed: its tab lights up (T1)
            target(targets, "tuto-hub-page", "hub.page.ameliorer", List.of(), () -> {
                etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), Set.of("townhall", "warehouse"),
                  Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK), Parcours.NIVEAU2);
                ColonyHubScreen.openOn(hall, ColonyHubScreen.Page.CITIZENS);
            });
            target(targets, "tuto-hub-membres", "hub.membres", List.of(), () -> {
                binome(key, false);
                ColonyHubScreen.open(hall);
            });
            target(targets, "tuto-hub-carte", "hub.carte", List.of(), () -> {
                apres(key, Set.of(), Parcours.CARTE, false);
                ColonyHubScreen.open(hall);
            });
            target(targets, "tuto-membres-inviter", "membres.inviter", List.of(), () -> {
                binome(key, false);
                seul(colony);
                ColonyHubScreen.open(hall);
                fr.kodistan.interregne.client.hut.membres.MembresScreen.open(hall, mc.screen);
            });
            for (final boolean page : new boolean[] {false, true})
            {
                target(targets, page ? "tuto-doleance-payer" : "tuto-doleance-page", page ? "hub.doleance" : "hub.page.intendance", List.of(), () -> {
                    apres(key, Set.of(), Parcours.DOLEANCES);
                    fr.kodistan.interregne.client.dev.DevOverrides.purse = 40L;
                    fr.kodistan.interregne.client.dev.DevOverrides.quote = new fr.kodistan.interregne.network.IntendanceQuotePayload(colony.getID(),
                      List.of(new fr.kodistan.interregne.network.IntendanceQuotePayload.Care(1, "Aldric B. Forestier", true, 20)), 20, 0, List.of(), 0, 0, 5);
                    ColonyHubScreen.openOn(hall, page ? ColonyHubScreen.Page.INTENDANCE : ColonyHubScreen.Page.OVERVIEW);
                });
            }
            target(targets, "tuto-hub-fin", "hub.tutoriel", List.of(), () -> {
                apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT, Parcours.MURAILLE, Parcours.RECOLTE, Parcours.DECORE), Parcours.FIN);
                ColonyHubScreen.open(hall);
            });
            // The war act: the rival's « Attaquer » on the Diplomatie page, then on its window without a soldier, and its war
            target(targets, "tuto-diplo-onglet", "hub.page.diplomatie", List.of(), () -> {
                guerre(key, Set.of(Parcours.REPOUSSE), fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE);
                rivale(rivaleForce, diplomatie(colony, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.NEUTRE));
                ColonyHubScreen.openOn(hall, ColonyHubScreen.Page.OVERVIEW);
            });
            target(targets, "tuto-diplo-attaquer", "diplomatie.attaquer", List.of(), () -> {
                guerre(key, Set.of(Parcours.REPOUSSE), fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE);
                rivale(rivaleForce, diplomatie(colony, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.NEUTRE));
                ColonyHubScreen.openOn(hall, ColonyHubScreen.Page.DIPLOMACY);
            });
            // Its own attack not repelled yet: the button is off and the card says why
            target(targets, "tuto-diplo-repousse", null, List.of(), () -> {
                guerre(key, Set.of(), fr.kodistan.interregne.network.RivaleSyncPayload.ASSAUT);
                rivale(rivaleForce, diplomatie(colony, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.NEUTRE));
                ColonyHubScreen.openOn(hall, ColonyHubScreen.Page.DIPLOMACY);
            });
            target(targets, "tuto-attaquer-valider", "attaquer.valider", List.of(), () -> {
                guerre(key, Set.of(Parcours.REPOUSSE), fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE);
                rivale(rivaleForce, diplomatie(colony, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.NEUTRE));
                fr.kodistan.interregne.client.hut.guerre.AttaquerScreen.ouvrir(colony, diploForce.entries().get(1), null);
            });
            // Its crates taken by an attack that failed
            target(targets, "tuto-attaquer-caisses-prises", null, List.of(), () -> {
                guerre(key, Set.of(Parcours.REPOUSSE), fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE);
                rivale(pris(Butin.COURONNES - Butin.PAR_BATIMENT), diplomatie(colony, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.NEUTRE));
                fr.kodistan.interregne.client.hut.guerre.AttaquerScreen.ouvrir(colony, diploForce.entries().get(1), null);
            });
            for (final boolean attaque : new boolean[] {true, false})
            {
                target(targets, attaque ? "tuto-marche-rivale" : "tuto-marche-defense", null, List.of(), () -> {
                    guerre(key, attaque ? Set.of(Parcours.REPOUSSE, Parcours.ATTAQUE) : Set.of(), attaque
                      ? fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE : fr.kodistan.interregne.network.RivaleSyncPayload.APPROCHE);
                    final var liste = diplomatie(colony, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.MARCHE);
                    final var ligne = liste.entries().get(1).enGuerre(fr.kodistan.interregne.network.DiplomacySyncPayload.ATTEND_LE_JOUEUR, attaque, 9, 0);
                    rivale(rivaleForce, new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 0, 0, 1240L, 150L, 10, List.of(liste.entries().get(0), ligne), 200L, 0L));
                    fr.kodistan.interregne.client.hut.guerre.MarcheScreen.ouvrir(colony, ligne, null);
                    if (attaque && mc.screen instanceof fr.kodistan.interregne.client.hut.guerre.MarcheScreen marche)
                    {
                        marche.devConfirmer();
                    }
                });
            }
            // The page the pauses are read again from, all their buttons there
            targets.add(new UiScenarios.Target("tuto-page-revoir", SETTLE, () -> {
                explication(key, "ble", 2);
                fr.kodistan.interregne.client.tutorial.TutorialScreen.open(hall, null);
            }));
            // No bubble in the planner before « Bâtir » any more (lot D): its own thread of three steps speaks
            target(targets, "tuto-muraille-plan", null, List.of(), () -> {
                apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT), Parcours.MURAILLES);
                mc.setScreen(new fr.kodistan.interregne.client.walls.WallPlannerScreen(hall));
            });
            target(targets, "tuto-hub-but", "hub.but", List.of(), () -> {
                etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), Set.of("townhall"), Set.of(Parcours.FONDER), Parcours.STOCK);
                ColonyHubScreen.open(hall);
            });
        }
        final IBuildingView relais = types.get("relais_commercial");
        if (relais != null)
        {
            commerce(targets, key, colony);
        }
        // The kitchen after its page: « Activer » on the dish proposed, nothing once a dish is lit
        target(targets, "tuto-cuisine-2-activer", Anchors.CUISINE_ACTIVER, List.of(), () -> {
            explication(key, "ble", 2);
            UiScenarios.cuisineTuto(colony);
        });
        target(targets, "tuto-cuisine-3-faite", null, List.of(), () -> {
            explication(key, "ble", 2);
            final Set<String> faites = new java.util.HashSet<>(force.actions());
            faites.add(Parcours.PLAT);
            etat(key, force.batiments(), faites, force.ouverts(), force.payes(), Parcours.DECORATION);
            UiScenarios.cuisineTuto(colony);
        });
        final IBuildingView warehouse = types.get("warehouse");
        if (warehouse != null)
        {
            target(targets, "tuto-entrepot", "entrepot.liste", List.of(), () -> {
                etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), Set.of("townhall"), Set.of(Parcours.FONDER, Parcours.DIRIGER),
                  Parcours.STOCK);
                final var p = warehouse.getPosition();
                mc.player.connection.sendCommand("tp @s " + p.getX() + " " + (p.getY() + 1) + " " + p.getZ());
                HutScreen.open(warehouse);
            });
        }
        if (warehouse != null)
        {
            // Opened, its list already told: what comes next, in the window that stays open
            target(targets, "tuto-entrepot-suite", "entrepot.suite", List.of(), () -> {
                appliquer(new TutorialSyncPayload(key, "Bourg-Épine", true, false, false, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(),
                  Set.of("townhall", "warehouse"), Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK),
                  Set.of(fr.kodistan.interregne.client.tutorial.conseils.Batiments.ID_ENTREPOT), Parcours.BINOME, 0));
                ClientTutorial.setSuspended(false);
                Conseils.oublier();
                HutScreen.open(warehouse);
            });
        }
        if (hall != null)
        {
            // An invitation sent: the Membres page stays open on « Envoyée » and says what comes next
            target(targets, "tuto-membres-suite", "membres.suite", List.of(), () -> {
                binome(key, true);
                final var moi = new fr.kodistan.interregne.network.MembresEtatPayload.Membre(mc.player.getUUID(), mc.player.getGameProfile().getName(), true, "", "");
                final var invite = new fr.kodistan.interregne.network.MembresEtatPayload.Sortie(java.util.UUID.nameUUIDFromBytes("Lucas".getBytes(StandardCharsets.UTF_8)),
                  "Lucas", 3_600_000L, "", "");
                fr.kodistan.interregne.client.hut.membres.ClientMembres.forcer(new fr.kodistan.interregne.network.MembresEtatPayload(colony.getID(), colony.getName(),
                  List.of(moi), List.of(invite), null, 0, false, false, 2), List.of(), List.of());
                ColonyHubScreen.open(hall);
                fr.kodistan.interregne.client.hut.membres.MembresScreen.open(hall, mc.screen);
            });
        }
        final IBuildingView mine = types.get("mine_couronnes");
        if (mine != null && mine.getBuildingLevel() >= 1)
        {
            // Hesitation 5: before the game, « Joue » and not « Clique les pépites »
            target(targets, "tuto-mine-jouer", "mine.jouer", List.of(), () -> {
                etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1), "banque_regionale", List.of(1), "mine_couronnes", List.of(1)), Set.of(),
                  Set.of("townhall", "warehouse"), Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK), Parcours.OR);
                HutScreen.open(mine);
            });
        }
        for (final Map.Entry<String, IBuildingView> each : types.entrySet())
        {
            if (!Set.of("townhall", "warehouse").contains(each.getKey()) && each.getValue().getBuildingLevel() >= 1)
            {
                target(targets, "tuto-premiere-" + each.getKey(), null, List.of(), () -> {
                    loger(key, 5);
                    HutScreen.open(each.getValue());
                });
            }
        }
        targets.add(new UiScenarios.Target("tuto-bandeau", SETTLE, () -> {
            loger(key, 5);
            mc.setScreen(null);
            Bandeaux.vider();
            Bandeaux.montrer("Tes habitants sont logés", "+1 caisse de bois", false);
        }));
        targets.add(new UiScenarios.Target("tuto-bandeau-fin", SETTLE, () -> {
            final Set<String> faites = new java.util.HashSet<>(Set.of(Parcours.SOIN, Parcours.RECRUTEMENT, Parcours.MURAILLE, Parcours.RECOLTE, Parcours.DECORE, Parcours.BILAN_ATTENDU));
            apres(key, faites, Parcours.FIN);
            mc.setScreen(null);
            Bandeaux.vider();
            Bandeaux.montrer("Tutoriel terminé", "Bourg-Épine tient debout ! La suite est facultative.", true);
        }));
        // The visit of the counters top right, bubble by bubble
        for (int i = 0; i < Visite.etapes(0).size(); i++)
        {
            final int etape = i;
            targets.add(new UiScenarios.Target("tuto-visite-" + (i + 1), SETTLE, () -> {
                chemins(key);
                Bandeaux.vider();
                VisiteScreen.montrer(etape);
            }));
        }
        // The pauses that explain, bubble by bubble: the depot with three regions, the longest crate name included; upgrading with
        // the levels after « Améliore une habitation », and with a town hall above level 3; the war against the rival
        for (final Explication quoi : Explication.values())
        {
            for (int i = 0; i < quoi.nombre(); i++)
            {
                final int etape = i;
                final List<String> regions = quoi == Explication.DEPOT ? List.of("pierre", "minerai", "brique") : List.of("ble");
                for (final String region : regions)
                {
                    targets.add(new UiScenarios.Target("tuto-" + quoi.id().replace('.', '-') + "-" + (i + 1) + (regions.size() > 1 ? "-" + region : ""), SETTLE, () -> {
                        explication(key, region, 2);
                        if (quoi == Explication.GUERRE || quoi == Explication.BUTIN)
                        {
                            rivale(sombreval(fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE), null);
                        }
                        ExplicationScreen.montrer(quoi, etape);
                    }));
                }
            }
        }
        targets.add(new UiScenarios.Target("tuto-pause-ameliorer-2-haut", SETTLE, () -> {
            explication(key, "ble", 4);
            ExplicationScreen.montrer(Explication.AMELIORER, 1);
        }));
        // A name that takes « d' » and does not fit on one line, then none: the rival gone since, read again from the hub
        for (final String nom : List.of("Aubeclaire-les-Trois-Fontaines d'Émeraude", ""))
        {
            targets.add(new UiScenarios.Target("tuto-pause-guerre-1-" + (nom.isEmpty() ? "sans-nom" : "nom-long"), SETTLE, () -> {
                explication(key, "ble", 2);
                rivale(new fr.kodistan.interregne.network.RivaleSyncPayload(nom, 0L, fr.kodistan.interregne.network.RivaleSyncPayload.DETRUITE, 0L, true, Butin.COURONNES, Butin.CAISSES), null);
                ExplicationScreen.montrer(Explication.GUERRE, 0);
            }));
        }
        // What a war brings in: its cards coming one after the other, its crates falling, and a rival without a Dépôt
        for (int i = 0; i < 3; i++)
        {
            final int image = i;
            targets.add(new UiScenarios.Target("tuto-pause-butin-t" + (i + 1), 4, () -> {
                explication(key, "ble", 2);
                rivale(sombreval(fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE), null);
                ExplicationScreen.montrerA(Explication.BUTIN, image * 1000L);
            }));
        }
        targets.add(new UiScenarios.Target("tuto-pause-butin-sans-depot", SETTLE, () -> {
            explication(key, "ble", 2);
            final var sombreval = sombreval(fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE);
            rivale(new fr.kodistan.interregne.network.RivaleSyncPayload(sombreval.nom(), sombreval.pos(), sombreval.phase(), sombreval.messager(), false, Butin.COURONNES, Butin.CAISSES), null);
            ExplicationScreen.montrer(Explication.BUTIN, 0);
        }));
        // An earlier attack took its crates, then all it had but the Influence
        for (final int couronnes : new int[] {Butin.COURONNES - 2 * Butin.PAR_BATIMENT, 0})
        {
            targets.add(new UiScenarios.Target("tuto-pause-butin-" + (couronnes > 0 ? "caisses-prises" : "tout-pris"), SETTLE, () -> {
                explication(key, "ble", 2);
                rivale(pris(couronnes), null);
                ExplicationScreen.montrer(Explication.BUTIN, 0);
            }));
        }
        // The relay's road already open: no last line. Its cart and the kitchen's belt at four moments of their turn, still running
        targets.add(new UiScenarios.Target("tuto-pause-relais-ouverte", SETTLE, () -> {
            explication(key, "ble", 2);
            final Set<String> faites = new java.util.HashSet<>(force.actions());
            faites.add(Parcours.ROUTE);
            appliquer(new TutorialSyncPayload(key, "Bourg-Épine", true, false, false, force.batiments(), faites, force.ouverts(), force.payes(), Set.of(),
              Parcours.DECORATION, 0, "ble"));
            ExplicationScreen.montrer(Explication.RELAIS, 0);
        }));
        for (int i = 0; i < 4; i++)
        {
            final int image = i;
            targets.add(new UiScenarios.Target("tuto-pause-relais-t" + (i + 1), 20, () -> {
                explication(key, "ble", 2);
                ExplicationScreen.montrerA(Explication.RELAIS, image * 1100L);
            }));
            targets.add(new UiScenarios.Target("tuto-pause-cuisine-t" + (i + 1), 20, () -> {
                explication(key, "ble", 2);
                ExplicationScreen.montrerA(Explication.CUISINE, image * 850L);
            }));
        }
        // The light still turning over the crates
        targets.add(new UiScenarios.Target("tuto-pause-depot-tour", 30, () -> {
            explication(key, "pierre", 2);
            ExplicationScreen.montrer(Explication.DEPOT, 0);
            ExplicationScreen.rejouer();
        }));
        for (final boolean equipe : new boolean[] {true, false})
        {
            for (final int soldats : new int[] {2, 0})
            {
                targets.add(new UiScenarios.Target("tuto-messager" + (equipe ? "-equipe" : "") + (soldats == 0 ? "-sans-soldat" : ""), SETTLE, () -> {
                    explication(key, "ble", 2);
                    fr.kodistan.interregne.client.tutorial.MessagerScreen.ouvrir(new fr.kodistan.interregne.network.MessagerPayload("Sombreval", soldats, equipe));
                }));
            }
        }
        // The magic network told, with circles open over the town's nearest buildings in view (one transfer each, as the server tells them)
        targets.add(new UiScenarios.Target("tuto-reseau", SETTLE, () -> {
            apres(key, Set.of(Parcours.SOIN), Parcours.GARNISON);
            mc.setScreen(null);
            Bandeaux.vider();
            Bandeaux.montrer(BandeauPayload.RESEAU, BandeauPayload.RESEAU_TEXTE, false);
            final Vec3 devant = mc.player.position().add(mc.player.getViewVector(1).multiply(1, 0, 1).normalize().scale(22));
            colony.getBuildings().stream().map(IBuildingView::getPosition).sorted(java.util.Comparator.comparingDouble(pos -> pos.distToCenterSqr(devant))).limit(3)
              .forEach(pos -> MagicCircles.receive(new MagicTransferPayload(colony.getID(), pos, pos, MagicTransferPayload.NONE, 20,
                List.of(new ItemStack(Items.BREAD, 8), new ItemStack(Items.OAK_LOG, 8)))));
        }));
        targets.add(new UiScenarios.Target("tuto-bandeau-grand", SETTLE, () -> {
            loger(key, 5);
            mc.setScreen(null);
            Bandeaux.vider();
            Bandeaux.montrer("Bourg-Épine — niveau 2", "Armée, commerce, murailles et carte débloqués", true);
        }));
    }

    /** The Relais' road and its three trades: the card of each, what stands for it when something is missing, then each click. */
    private static void commerce(final List<UiScenarios.Target> targets, final String key, final IColonyView colony)
    {
        final int ouverte = fr.kodistan.interregne.commerce.RelaisStatePayload.Dock.OPEN;
        final int fermee = fr.kodistan.interregne.commerce.RelaisStatePayload.Dock.CLOSED;
        carte(targets, "tuto-carte-route", () -> commerce(key, Parcours.ROUTE_IMPERIALE, true, true));
        carte(targets, "tuto-carte-achat-caisse", () -> commerce(key, Parcours.ACHAT_CAISSE, true, true));
        carte(targets, "tuto-carte-vente-caisse", () -> commerce(key, Parcours.VENTE_CAISSE, true, true));
        carte(targets, "tuto-carte-vente-objet", () -> commerce(key, Parcours.VENTE_OBJET, true, true));
        carte(targets, "tuto-carte-cuisine", () -> {
            commerce(key, Parcours.VENTE_OBJET, true, true);
            final Map<String, List<Integer>> batiments = new HashMap<>(force.batiments());
            batiments.put("townhall", List.of(3));
            batiments.put("kitchen", List.of());
            etat(key, batiments, force.actions(), force.ouverts(), force.payes(), Parcours.CUISINE);
        });
        carte(targets, "tuto-carte-plat", () -> {
            commerce(key, Parcours.VENTE_OBJET, true, true);
            final Map<String, List<Integer>> batiments = new HashMap<>(force.batiments());
            batiments.put("townhall", List.of(3));
            batiments.put("kitchen", List.of(1));
            etat(key, batiments, force.actions(), force.ouverts(), force.payes(), Parcours.CUISINE);
        });
        carte(targets, "tuto-carte-sans-entrepot", () -> commerce(key, Parcours.ACHAT_CAISSE, false, true));
        carte(targets, "tuto-carte-sans-caisse", () -> {
            commerce(key, Parcours.VENTE_CAISSE, true, true);
            GesteHud.forcerManque(true);
        });
        carte(targets, "tuto-carte-sans-depot", () -> {
            commerce(key, Parcours.VENTE_CAISSE, true, false);
            GesteHud.forcerManque(true);
        });

        relais(targets, colony, key, "tuto-route-1-onglet", Parcours.ROUTE_IMPERIALE, Anchors.RELAIS_ONGLET_EMPIRE, null, () -> UiScenarios.relaisTuto(colony, null, fermee, true, true, false, 0));
        relais(targets, colony, key, "tuto-route-2-ouvrir", Parcours.ROUTE_IMPERIALE, Anchors.RELAIS_ROUTE, null, () -> UiScenarios.relaisTuto(colony, "empire", fermee, true, true, false, 0));

        // The purse too thin: what is missing and where the gold is, nothing framed
        relais(targets, colony, key, "tuto-route-3-pauvre", Parcours.ROUTE_IMPERIALE, null, null, () -> UiScenarios.relaisTuto(colony, "empire", fermee, true, true, false, 0, 80));
        // The Relais built while the course is still at « Améliore une habitation »: the window guides all the same
        target(targets, "tuto-route-4-tot", Anchors.RELAIS_ONGLET_EMPIRE, List.of(), () -> {
            apres(key, Set.of(), Parcours.AMELIORER, false);
            final Map<String, List<Integer>> batiments = new HashMap<>(force.batiments());
            batiments.put("relais_commercial", List.of(1));
            etat(key, batiments, force.actions(), force.ouverts(), force.payes(), Parcours.AMELIORER);
            UiScenarios.relaisTuto(colony, null, fermee, true, true, false, 0);
        });

        relais(targets, colony, key, "tuto-achat-1-onglet", Parcours.ACHAT_CAISSE, Anchors.RELAIS_ONGLET_EMPIRE, null, () -> UiScenarios.relaisTuto(colony, null, ouverte, true, true, false, 0));
        relais(targets, colony, key, "tuto-achat-2-ouverte", Parcours.ACHAT_CAISSE, "relais.ouverte", null, () -> UiScenarios.relaisTuto(colony, "empire", ouverte, true, true, true, 0));
        relais(targets, colony, key, "tuto-achat-3-volet", Parcours.ACHAT_CAISSE, Anchors.RELAIS_VOLET_ACHETER, null, () -> UiScenarios.relaisTuto(colony, "empire", ouverte, false, true, false, 0));
        relais(targets, colony, key, "tuto-achat-4-envoyer", Parcours.ACHAT_CAISSE, Anchors.RELAIS_ENVOYER, null, () -> UiScenarios.relaisTuto(colony, "empire", ouverte, true, true, false, 0));

        relais(targets, colony, key, "tuto-vente-caisse-1-onglet", Parcours.VENTE_CAISSE, Anchors.RELAIS_ONGLET_EMPIRE, null, () -> UiScenarios.relaisTuto(colony, null, ouverte, true, false, false, 0));
        relais(targets, colony, key, "tuto-vente-caisse-2-volet", Parcours.VENTE_CAISSE, Anchors.RELAIS_VOLET_VENDRE, null, () -> UiScenarios.relaisTuto(colony, "empire", ouverte, true, false, false, 0));
        relais(targets, colony, key, "tuto-vente-caisse-3-envoyer", Parcours.VENTE_CAISSE, Anchors.RELAIS_ENVOYER, null, () -> UiScenarios.relaisTuto(colony, "empire", ouverte, false, false, false, 0));
        // The page kept a crate the town has none of (opened empty, then another kind harvested): it takes the crate it has
        relais(targets, colony, key, "tuto-vente-caisse-5-autre", Parcours.VENTE_CAISSE, Anchors.RELAIS_ENVOYER, null, () -> {
            caissesForce = List.of(4, 0, 0, 0, 0);
            fr.kodistan.interregne.client.ClientCrateStock.set(caissesForce);
            UiScenarios.relaisTuto(colony, "empire", ouverte, false, false, false, 0);
        });
        relais(targets, colony, key, "tuto-vente-caisse-6-aucune", Parcours.VENTE_CAISSE, null, null, () -> {
            caissesForce = List.of(0, 0, 0, 0, 0);
            fr.kodistan.interregne.client.ClientCrateStock.set(caissesForce);
            UiScenarios.relaisTuto(colony, "empire", ouverte, false, false, false, 0);
        });
        // Two contracts out of two: the button is greyed with its reason, nothing is framed
        relais(targets, colony, key, "tuto-vente-caisse-complet", Parcours.VENTE_CAISSE, null, null, () -> UiScenarios.relaisTuto(colony, "empire", ouverte, false, false, false, 2));

        relais(targets, colony, key, "tuto-vente-objet-1-onglet", Parcours.VENTE_OBJET, Anchors.RELAIS_ONGLET_VENTES, null, () -> UiScenarios.relaisTuto(colony, null, ouverte, true, false, false, 0));
        relais(targets, colony, key, "tuto-vente-objet-2-objet", Parcours.VENTE_OBJET, Anchors.RELAIS_OBJET, null, () -> UiScenarios.relaisTuto(colony, "hdv", ouverte, true, false, false, 0));
        relais(targets, colony, key, "tuto-vente-objet-3-cargaison", Parcours.VENTE_OBJET, Anchors.RELAIS_CARGAISON, Anchors.RELAIS_OBJET,
          () -> UiScenarios.relaisTuto(colony, "hdv", ouverte, true, false, false, 0));
    }

    /** The hut window ignores a click under a still pointer during its first second (Repit). */
    private static final int APRES_REPIT = 28;

    /** One click of the Relais: the frame expected, after a click on {@code clic} when it takes one. */
    private static void relais(final List<UiScenarios.Target> targets, final IColonyView colony, final String key, final String nom, final String suivi,
      @Nullable final String cadre, @Nullable final String clic, final Runnable fenetre)
    {
        target(targets, nom, cadre, clic == null ? List.of() : List.of(new Clic(APRES_REPIT, s -> clic(s, clic))), () -> {
            commerce(key, suivi, true, true);
            caissesForce = List.of(4, 0, 23, 2, 0);
            fr.kodistan.interregne.client.ClientCrateStock.set(caissesForce);
            fenetre.run();
        });
    }

    /** Everything done up to this step of the Relais, the Relais standing. */
    private static void commerce(final String key, final String suivi, final boolean entrepot, final boolean depot)
    {
        final Set<String> faites = new java.util.HashSet<>(Set.of(Parcours.SOIN, Parcours.RECRUTEMENT, Parcours.MURAILLE, Parcours.RECOLTE, Parcours.DECORE, Parcours.LUE));
        for (final String each : List.of(Parcours.ROUTE_IMPERIALE, Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE, Parcours.VENTE_OBJET))
        {
            if (each.equals(suivi))
            {
                break;
            }
            faites.add(each.equals(Parcours.ROUTE_IMPERIALE) ? Parcours.ROUTE : each);
        }
        apres(key, faites, "");
        final Map<String, List<Integer>> batiments = new HashMap<>(force.batiments());
        batiments.put("relais_commercial", List.of(1));
        if (!entrepot)
        {
            batiments.remove("warehouse");
        }
        if (!depot)
        {
            batiments.remove("depot_regional");
        }
        etat(key, batiments, faites, force.ouverts(), force.payes(), suivi);
        GesteHud.forcerManque(false);
    }

    /**
     * A target of the quest card, in the world: the made-up state, the card settled at once (no entry), then its automatic
     * check under the target's name.
     */
    private static void carte(final List<UiScenarios.Target> targets, final String target, final Runnable etat)
    {
        carte(targets, target, SETTLE, etat);
    }

    private static void carte(final List<UiScenarios.Target> targets, final String target, final int attente, final Runnable etat)
    {
        targets.add(new UiScenarios.Target(target, attente, () -> {
            final Minecraft mc = Minecraft.getInstance();
            CarteHud.poser();
            CarteHud.forcerPret(null);
            GesteHud.forcerManque(null);
            caissesForce = null;
            // The test world's own boss bars would push every card down
            CarteHud.forcerBarres(0);
            // Nor the nudge of a player stuck: the captures of a same state follow each other for more than 40 s
            CarteHud.forcerRelance(false);
            Bandeaux.vider();
            carteApres = null;
            rivale(null, null);
            mc.setScreen(null);
            etat.run();
            mc.setScreen(null);
            carteNom = target;
            carteTicks = 0;
            carteControle = Math.min(attente - 4, CHECK_AT + 20);
        }, java.util.Objects::isNull));
    }

    /**
     * The card's check: every word written on lines that fit, the card on the screen, no taller than the mock-ups promise,
     * and no other box of the HUD (edge arrow, its label, gesture, banner) over it.
     */
    private static void controlerCarte(final Minecraft mc)
    {
        final int w = mc.getWindow().getGuiScaledWidth();
        final int h = mc.getWindow().getGuiScaledHeight();
        final List<String> out = new ArrayList<>();
        out.add(carteNom + "_" + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + "_s" + (int) mc.getWindow().getGuiScale());
        final CarteHud.Rendu r = CarteHud.dernierRendu();
        final List<int[]> boites = CarteHud.boites();
        if (r == null)
        {
            // A change of task: the central plate
            if (boites.isEmpty() && (fr.kodistan.interregne.client.zone.PanneauZone.carteCede() || fr.kodistan.interregne.client.hud.ColonyBanner.carteCede()
                                       || fr.kodistan.interregne.client.war.BandeauGuerre.carteCede()))
            {
                out.add("    carte effacée le temps de l'enseigne du haut (aucune place libre à cette taille)");
            }
            else if (boites.isEmpty())
            {
                out.add("    ! ni carte ni plaque à l'écran");
            }
            for (final int[] b : boites)
            {
                out.add((b[0] >= 0 && b[1] >= 0 && b[2] <= w && b[3] <= h ? "    plaque dans-ecran " : "    ! plaque hors de l'écran ") + java.util.Arrays.toString(b));
            }
        }
        else
        {
            final int max = MaquetteCarte.lignesMax(ConsigneMise.Style.A, r.consigne(), r.relance());
            final int[] b = r.boite();
            out.add("    consigne « " + CarteHud.consigneAffichee() + " » · boîte " + java.util.Arrays.toString(b) + " · " + r.mise().lignes() + " ligne(s), " + max
                    + " au plus");
            final List<String> ecarts = ConsigneMise.controler(fr.kodistan.interregne.client.tutorial.consigne.ConsigneDessin.mesure(mc.font), r.mise(), r.place(), max);
            ecarts.forEach(each -> out.add("    ! " + each));
            if (ecarts.isEmpty())
            {
                out.add("    texte-entier");
                out.add("    hauteur");
            }
            out.add(b[0] >= 0 && b[1] >= 0 && b[2] <= w && b[3] <= h - 50 ? "    dans-ecran" : "    ! carte hors de l'écran ou sur la barre d'objets");
            boolean dessus = false;
            for (final int[] o : r.autres())
            {
                if (o[0] < b[2] && b[0] < o[2] && o[1] < b[3] && b[1] < o[3])
                {
                    dessus = true;
                    out.add("    ! une boîte du HUD recouvre la carte : " + java.util.Arrays.toString(o));
                }
            }
            if (!dessus)
            {
                out.add("    rien-dessus (" + r.autres().size() + " boîte(s) du HUD à côté)");
            }
        }
        final Path file = mc.gameDirectory.toPath().resolve("uishot").resolve("tuto-controle.txt");
        try
        {
            Files.write(file, out, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("TutoShots : rapport de la carte non écrit", e);
        }
    }

    private static void target(final List<UiScenarios.Target> targets, final String target, @Nullable final String tip, final List<Clic> steps,
      final Runnable open)
    {
        targets.add(new UiScenarios.Target(target, SETTLE, () -> {
            CarteHud.poser();
            CarteHud.forcerPret(null);
            GesteHud.forcerManque(null);
            caissesForce = null;
            carteNom = null;
            rivale(null, null);
            open.run();
            name = target;
            force = ClientTutorial.state();
            attendu = tip;
            clics = steps;
            ticks = 0;
            bulle = null;
            avant = null;
        }));
    }

    // --- States ---

    private static void sansVille()
    {
        PremierChevalClient.receive(null);
        ClientMusic.setCityZone(null);
        ClientFondation.set(new FondationPayload(FondationLimites.Limites.AUCUNE, List.of()));
        ClientTutorial.setSuspended(false);
        Conseils.oublier();
        appliquer(new TutorialSyncPayload("", "", true, false, false, Map.of(), Set.of(), Set.of(), Set.of(), Set.of(), Parcours.FONDER, 0));
    }

    /** A 40-block imperial city around the player and the default founding limits: he stands inside its walls' square. */
    private static void citeAutour()
    {
        final Minecraft mc = Minecraft.getInstance();
        ClientMusic.setCityZone(CityZone.square(mc.level.dimension().location().toString(), mc.player.getX(), mc.player.getZ() - 10, 20));
        ClientFondation.set(new FondationPayload(new FondationLimites.Limites(300, 900, 3000), List.of()));
    }

    private static void loger(final String key, final int maisons)
    {
        final List<Integer> levels = new ArrayList<>();
        for (int i = 0; i < maisons; i++)
        {
            levels.add(0);
        }
        etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1), "residence", levels), Set.of(), Set.of("townhall", "warehouse"),
          Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK), maisons >= Parcours.HABITATIONS ? Parcours.OR : Parcours.LOGER);
    }

    /** The binôme settled, the five houses placed and the ground shaped once: the path followed. */
    private static void chemins(final String key)
    {
        etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1), "residence", List.of(1, 1, 1, 1, 1)), Set.of(Parcours.INVITATION, Parcours.TERRASSEMENT),
          Set.of("townhall", "warehouse"), Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.BINOME, Parcours.LOGER, Parcours.TERRAFORMATION),
          Parcours.CHEMINS);
    }

    /** The warehouse done, the binôme followed (« 1 / 6 »), or done by « Je joue seul » and the houses followed. */
    private static void binome(final String key, final boolean fait)
    {
        etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), fait ? Set.of(Parcours.INVITATION) : Set.of(), Set.of("townhall", "warehouse"),
          fait ? Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.BINOME) : Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK),
          fait ? Parcours.LOGER : Parcours.BINOME);
    }

    /** The player alone in his town, no invitation out. */
    private static void seul(final IColonyView colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        final var moi = new fr.kodistan.interregne.network.MembresEtatPayload.Membre(mc.player.getUUID(), mc.player.getGameProfile().getName(), true, "", "");
        fr.kodistan.interregne.client.hut.membres.ClientMembres.forcer(new fr.kodistan.interregne.network.MembresEtatPayload(colony.getID(), colony.getName(),
          List.of(moi), List.of(), null, 0, false, false, 2), List.of(), List.of());
    }

    /** Level 2 reached, these actions done (and their objectives paid when whole), {@code suivi} followed. */
    private static void apres(final String key, final Set<String> actions, final String suivi)
    {
        apres(key, actions, suivi, true);
    }

    /** @param ameliore a habitation at level 2, « Améliore une habitation » paid */
    private static void apres(final String key, final Set<String> actions, final String suivi, final boolean ameliore)
    {
        final Map<String, List<Integer>> batiments = new HashMap<>(Map.of("townhall", List.of(2), "warehouse", List.of(1), "residence", List.of(ameliore ? 2 : 1, 1, 1, 1, 1),
          "banque_regionale", List.of(1), "mine_couronnes", List.of(1), "chickenherder", List.of(1), "cook", List.of(1)));
        final Set<String> payes = new java.util.HashSet<>(Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.BINOME, Parcours.LOGER, Parcours.CHEMINS, Parcours.OR,
          Parcours.NOURRIR, Parcours.NIVEAU2));
        if (ameliore)
        {
            payes.add(Parcours.AMELIORER);
        }
        final Set<String> faites = new java.util.HashSet<>(actions);
        faites.add(Parcours.FILONS);
        faites.add(Parcours.CHEMIN);
        faites.add(Parcours.INVITATION);
        if (actions.contains(Parcours.RECRUTEMENT))
        {
            batiments.put("barracks", List.of(1));
            batiments.put("combatacademy", List.of(1));
            payes.add(Parcours.GARNISON);
        }
        if (actions.contains(Parcours.RECOLTE))
        {
            batiments.put("depot_regional", List.of(1));
            payes.add(Parcours.CAISSES);
        }
        if (actions.contains(Parcours.SOIN))
        {
            payes.add(Parcours.DOLEANCES);
        }
        if (actions.contains(Parcours.MURAILLE))
        {
            payes.add(Parcours.MURAILLES);
        }
        if (actions.contains(Parcours.DECORE))
        {
            payes.add(Parcours.DECORATION);
        }
        if (Parcours.FIN.equals(suivi) || suivi.isEmpty())
        {
            // The war act (tuto n°2) comes between the five and the end
            faites.addAll(Set.of(Parcours.REPOUSSE, Parcours.ATTAQUE, Parcours.CONQUETE));
        }
        if (faites.contains(Parcours.REPOUSSE))
        {
            payes.add(Parcours.DEFENSE);
        }
        if (faites.contains(Parcours.CONQUETE))
        {
            payes.add(Parcours.VENGEANCE);
        }
        if (Parcours.FIN.equals(suivi))
        {
            // The end card comes once nothing else is open, the « À découvrir » ones and act 2's leftovers included
            for (final Parcours.Objectif each : Parcours.objectifs())
            {
                if (each.facultatif())
                {
                    each.taches().forEach(t -> batiments.put(t.cle(), List.of(1)));
                    payes.add(each.id());
                }
            }
            faites.add(Parcours.TERRASSEMENT);
            payes.add(Parcours.TERRAFORMATION);
        }
        etat(key, batiments, faites, Set.of("townhall", "warehouse"), payes, suivi);
    }

    /** Everything the pauses of peace tell has happened, in a town of this region and this level; one habitation upgraded, no road yet. */
    private static void explication(final String key, final String region, final int hotel)
    {
        apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT, Parcours.MURAILLE, Parcours.RECOLTE), Parcours.DECORATION);
        final Map<String, List<Integer>> batiments = new HashMap<>(force.batiments());
        batiments.put("townhall", List.of(hotel));
        batiments.put("relais_commercial", List.of(1));
        batiments.put("kitchen", List.of(1));
        final Set<String> faites = new java.util.HashSet<>(force.actions());
        faites.add(Parcours.CARAVANE);
        appliquer(new TutorialSyncPayload(key, "Bourg-Épine", true, false, false, batiments, faites, force.ouverts(), force.payes(), Set.of(),
          Parcours.DECORATION, 0, region));
        rivale(null, null);
        Bandeaux.vider();
    }

    /** The war act's made-up rival (null: none) and diplomacy list (null: the real one). */
    private static void rivale(@Nullable final fr.kodistan.interregne.network.RivaleSyncPayload payload,
      @Nullable final fr.kodistan.interregne.network.DiplomacySyncPayload diplomatie)
    {
        rivaleForce = payload;
        diploForce = diplomatie;
        fr.kodistan.interregne.network.RivaleSyncPayload.lastReceived = payload == null ? fr.kodistan.interregne.network.RivaleSyncPayload.VIDE : payload;
        remettreGuerre();
    }

    private static void remettreGuerre()
    {
        if (rivaleForce != null)
        {
            fr.kodistan.interregne.network.RivaleSyncPayload.lastReceived = rivaleForce;
        }
        if (diploForce != null && fr.kodistan.interregne.client.hut.ClientDiplomacy.of(diploForce.colony()) != diploForce)
        {
            fr.kodistan.interregne.client.hut.ClientDiplomacy.put(diploForce);
        }
    }

    /** The rival town 300 blocks east of the player, in this phase. */
    private static fr.kodistan.interregne.network.RivaleSyncPayload sombreval(final int phase)
    {
        final Minecraft mc = Minecraft.getInstance();
        return new fr.kodistan.interregne.network.RivaleSyncPayload("Sombreval", mc.player.blockPosition().offset(300, 0, 0).asLong(), phase, mc.player.blockPosition().offset(6, 0, 0).asLong(), true,
          Butin.COURONNES, Butin.CAISSES);
    }

    /** The same after an attack that took its crates and left these Couronnes. */
    private static fr.kodistan.interregne.network.RivaleSyncPayload pris(final int couronnes)
    {
        final var sombreval = sombreval(fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE);
        return new fr.kodistan.interregne.network.RivaleSyncPayload(sombreval.nom(), sombreval.pos(), sombreval.phase(), sombreval.messager(), false, couronnes, 0);
    }

    /** The diplomacy list: another town, and the rival in this state. */
    private static fr.kodistan.interregne.network.DiplomacySyncPayload diplomatie(final IColonyView colony, final fr.kodistan.interregne.network.DiplomacySyncPayload.Etat etat)
    {
        final net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.of(rivaleForce.pos());
        final List<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry> lignes = List.of(
          new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(11, "Port-Sombrebois", "Alix", 14, 410, -120, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.NEUTRE, 0),
          new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(21, "Sombreval", "", 9, pos.getX(), pos.getZ(), etat, 2).prix(0, 0));
        return new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 0, 0, 1240L, 150L, 10, lignes, 200L, 0L);
    }

    /** Act 3 done: the war act, these of its actions done, the rival in this phase. */
    private static void guerre(final String key, final Set<String> actions, final int phase)
    {
        final Set<String> faites = new java.util.HashSet<>(Set.of(Parcours.SOIN, Parcours.RECRUTEMENT, Parcours.MURAILLE, Parcours.RECOLTE, Parcours.DECORE));
        faites.addAll(actions);
        apres(key, faites, actions.contains(Parcours.REPOUSSE) ? Parcours.VENGEANCE : Parcours.DEFENSE);
        rivale(sombreval(phase), null);
    }

    private static void etat(final String key, final Map<String, List<Integer>> batiments, final Set<String> actions, final Set<String> ouverts,
      final Set<String> payes, final String suivi)
    {
        ClientTutorial.setSuspended(false);
        Conseils.oublier();
        appliquer(new TutorialSyncPayload(key, "Bourg-Épine", true, false, false, batiments, actions, ouverts, payes, Set.of(), suivi, 0));
    }

    private static void appliquer(final TutorialSyncPayload payload)
    {
        force = payload;
        ClientTutorial.apply(payload);
    }

    private static void construction(final String type)
    {
        final Minecraft mc = Minecraft.getInstance();
        StructurePacks.ensureSelectedPack();
        StylePacks.ensureOfferedSelection();
        final StructurePackMeta pack = StructurePacks.getSelectedPack();
        CatalogueIndex.of(pack.getName(), mc.level.registryAccess()).thenAcceptAsync(entries -> entries.stream()
          .filter(e -> type.equals(e.buildingId())).findFirst().ifPresent(entry -> {
              if (BuildMode.begin(entry, 0))
              {
                  mc.setScreen(new BuildModeScreen(type));
              }
          }), mc);
    }

    private static void clic(final Screen screen, final String anchor)
    {
        final Anchors.Rect r = Anchors.get(anchor);
        if (r == null)
        {
            lignes.add("    ! clic : ancre " + anchor + " absente");
            return;
        }
        final var result = SimulatedMouse.click(screen, r.x() + r.width() / 2.0, r.y() + r.height() / 2.0);
        lignes.add("    clic " + anchor + (result.pressed() ? " passé au jeu" : " ! avalé par le tuto"));
    }

    // --- Checks ---

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (caissesForce != null)
        {
            fr.kodistan.interregne.client.ClientCrateStock.set(caissesForce);
        }
        if (carteNom != null)
        {
            if (force != null && ClientTutorial.state() != force)
            {
                ClientTutorial.apply(force);
            }
            remettreGuerre();
            if (++carteTicks == 6 && carteApres != null)
            {
                carteApres.run();
                carteApres = null;
            }
            if (carteTicks == carteControle)
            {
                controlerCarte(Minecraft.getInstance());
                carteNom = null;
            }
        }
        if (name == null)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        final Screen screen = mc.screen;
        ticks++;
        if (force != null && ClientTutorial.state() != force)
        {
            ClientTutorial.apply(force);
        }
        remettreGuerre();
        for (final Clic each : clics)
        {
            if (each.tick() == ticks && screen != null)
            {
                each.action().accept(screen);
            }
        }
        try
        {
            if (ticks == CHECK_AT)
            {
                controler(mc, screen);
            }
            else if (ticks == HOVER_AT && bulle != null && avant != null)
            {
                final int[] apres = pixels(mc, bulle);
                int differents = 0;
                int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1;
                final int largeur = Math.max(1, largeurPixels);
                for (int i = 0; i < avant.length; i++)
                {
                    if (avant[i] != apres[i])
                    {
                        differents++;
                        x0 = Math.min(x0, i % largeur);
                        x1 = Math.max(x1, i % largeur);
                        y0 = Math.min(y0, i / largeur);
                        y1 = Math.max(y1, i / largeur);
                    }
                }
                lignes.add(differents == 0 ? "    souris : identique"
                  : "    ! souris : " + differents + " pixels changent sous la souris, de " + x0 + "," + y0 + " à " + x1 + "," + y1 + " (px dans la bulle "
                    + largeur + " de large)");
                DevOverrides.hover = new int[] {-1000, -1000};
                ecrire();
                name = null;
            }
        }
        catch (final RuntimeException e)
        {
            lignes.add("    ! erreur " + e);
            ecrire();
            name = null;
        }
    }

    private static void controler(final Minecraft mc, @Nullable final Screen screen)
    {
        final int w = mc.getWindow().getGuiScaledWidth();
        final int h = mc.getWindow().getGuiScaledHeight();
        lignes.add(0, name + "_" + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + "_s" + (int) mc.getWindow().getGuiScale());
        final Conseil conseil = Conseils.dernier(screen);
        if (conseil == null)
        {
            lignes.add(attendu == null ? "    aucun conseil" : "    ! attendu " + attendu + ", aucun conseil");
            ecrire();
            name = null;
            return;
        }
        lignes.add((attendu == null || attendu.equals(conseil.id()) ? "    conseil " : "    ! attendu " + attendu + ", conseil ") + conseil.id());
        final Bulle.Rendu rendu = Conseils.dernierRendu(screen);
        if (rendu.bulle() == null)
        {
            lignes.add(conseil.texte() == null ? "    cadre seul" : "    ! phrase sans bulle");
            if (rendu.cible() != null && (rendu.cible().x() < 0 || rendu.cible().y() < 0 || rendu.cible().x() + rendu.cible().width() > w
              || rendu.cible().y() + rendu.cible().height() > h))
            {
                lignes.add("    ! cadre hors de l'écran");
            }
            ecrire();
            name = null;
            return;
        }
        final Box b = rendu.bulle();
        lignes.add(rendu.cible() != null && b.intersects(rendu.cible()) ? "    ! bulle sur la cible" : "    hors-cible");
        lignes.add(b.x() >= 0 && b.y() >= 0 && b.x() + b.width() <= w && b.y() + b.height() <= h ? "    dans-ecran" : "    ! bulle hors de l'écran " + b);
        lignes.add(entier(conseil.texte(), rendu.lignes()) ? "    texte-entier" : "    ! texte coupé : " + rendu.lignes());
        final int largeur = Bulle.interieur(b.width());
        for (final String line : rendu.lignes())
        {
            if (mc.font.width(line) > largeur + Bulle.CROIX_PLACE)
            {
                lignes.add("    ! ligne plus large que la bulle : " + line);
            }
        }
        // The sheet itself: its rounded corners and shadow let the screen behind show through
        bulle = b.grow(-2);
        avant = pixels(mc, bulle);
        DevOverrides.hover = new int[] {b.x() + b.width() / 2, b.y() + b.height() / 2};
    }

    /**
     * Every word of the sentence (and of the small line) is in the drawn lines, in order.
     */
    static boolean entier(@Nullable final String texte, final List<String> drawn)
    {
        if (texte == null)
        {
            return true;
        }
        final String all = String.join(" ", drawn).replace('\u00A0', ' ').replaceAll("\\s+", " ");
        int from = 0;
        for (final String word : texte.split("\\s+"))
        {
            final int at = all.indexOf(word, from);
            if (at < 0)
            {
                return false;
            }
            from = at + word.length();
        }
        return true;
    }

    private static int largeurPixels;

    private static int[] pixels(final Minecraft mc, final Box b)
    {
        final double scale = mc.getWindow().getGuiScale();
        final int x0 = (int) Math.round(b.x() * scale);
        final int y0 = (int) Math.round(b.y() * scale);
        final int x1 = Math.min(mc.getWindow().getWidth(), (int) Math.round((b.x() + b.width()) * scale));
        final int y1 = Math.min(mc.getWindow().getHeight(), (int) Math.round((b.y() + b.height()) * scale));
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
        {
            largeurPixels = x1 - x0;
            final int[] out = new int[Math.max(0, (x1 - x0) * (y1 - y0))];
            int i = 0;
            for (int y = y0; y < y1; y++)
            {
                for (int x = x0; x < x1; x++)
                {
                    out[i++] = image.getPixelRGBA(x, y);
                }
            }
            return out;
        }
    }

    private static void ecrire()
    {
        final Path file = Minecraft.getInstance().gameDirectory.toPath().resolve("uishot").resolve("tuto-controle.txt");
        try
        {
            Files.write(file, lignes, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("TutoShots : rapport non écrit", e);
        }
        lignes.clear();
    }
}
