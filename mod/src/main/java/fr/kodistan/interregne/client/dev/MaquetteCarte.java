package fr.kodistan.interregne.client.dev;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.colony.ClientFondation;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Conseils;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.PremierChevalClient;
import fr.kodistan.interregne.client.tutorial.consigne.Changement;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne.Cible;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne.Compteur;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne.Etat;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne.Icone;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne.Ou;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne.Pas;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneDessin;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mise;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Place;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Style;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.colony.FondationPayload;
import fr.kodistan.interregne.ecurie.PremierCheval;
import fr.kodistan.interregne.ecurie.PremierChevalPayload;
import fr.kodistan.interregne.mixin.client.BossHealthOverlayAccessor;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * UiShot {@code maq} targets: the three shapes of the new quest card (tuto-interface, conception 3 and 8) drawn over the
 * world by the code meant for the game ({@code client/tutorial/consigne}), one made-up state per capture, the tutorial
 * itself suspended so today's card stays away. {@code maq-<a|b|c>-<état>} for a state, {@code maq-<a|b|c>-seq-<ms>} and
 * {@code -seqsans-<ms>} for the change of task frozen at a time, {@code maq-actuelle-<état>} for today's card in the same
 * state. Each layout is checked with the game's font: {@code uishot/maq-controle.txt}.
 */
public final class MaquetteCarte
{
    /** A state to photograph. {@code fleche}: the edge arrow that would point at the target, drawn as today's. */
    public record Cas(String id, Consigne consigne, boolean relance, boolean barre)
    {
    }

    private record Scene(String nom, @Nullable Style style, @Nullable Consigne consigne, boolean relance, boolean barre, @Nullable Changement.Sequence sequence,
                         long t)
    {
    }

    private static final String ACTE1 = "Fonde ta ville";
    private static final String ACTE2 = "Vers le niveau 2";
    private static final String ACTE3 = "Fais grandir ta ville";
    private static final String FONDAMENTAUX = "Catalogue › Fondamentaux";
    private static final UUID BARRE = UUID.fromString("5f0e2a8e-6d0b-4c57-9d1b-0a7c61a9c001");
    private static final int VIE = 40;
    /** Times of the change of task photographed, with and without a reward. */
    static final long[] SEQ = {120, 800, 2400, 5400, 5800};
    static final long[] SEQ_SANS = {600, 2600, 3000};

    @Nullable
    private static Scene scene;
    private static int reste;
    private static boolean barrePosee;
    private static final Set<String> controles = new HashSet<>();

    private MaquetteCarte()
    {
    }

    // --- The made-up states ---

    /**
     * Every state of the mock-ups. {@code icones} false leaves the items out (unit tests: the layout only needs to know
     * there is one).
     */
    public static List<Cas> cas(final boolean icones)
    {
        final List<Cas> out = new ArrayList<>();
        final Icone baguette = icone(icones, "structurize:sceptergold");
        final Icone mairie = icone(icones, "minecolonies:blockhuttownhall");
        final Icone entrepot = icone(icones, "minecolonies:blockhutwarehouse");
        final Icone maison = icone(icones, "minecolonies:blockhutcitizen");
        final Icone mine = icone(icones, "interregne:mine_couronnes");
        final Icone academie = icone(icones, "minecolonies:blockhutcombatacademy");
        final Icone selle = icones ? new Icone(new ItemStack(Items.SADDLE), null) : new Icone(null, "ARMY");
        final Icone mur = new Icone(null, "WALLS");

        out.add(new Cas("explorer", new Consigne("Trouve où fonder ta ville", "Puis ouvre la baguette de ton inventaire.",
          "Ouvre la baguette de ton inventaire quand l'endroit te plaît.", baguette, null, List.of(), null, null,
          "Un ami a déjà une ville ? Demande-lui de t'y ajouter.", ACTE1, 0, 2, false, false), false, false));
        out.add(new Cas("cheval", new Consigne("Parle au marchand de chevaux", "Il te portera loin de la cité.", null, selle, null,
          List.of(new Pas("Parle au marchand de chevaux", Etat.EN_COURS), new Pas("Choisis sa robe et son nom", Etat.A_VENIR), new Pas("Monte en selle", Etat.A_VENIR)),
          new Cible("Écuries", 34), null, null, ACTE1, 0, 2, false, false), false, false));
        out.add(new Cas("diriger", new Consigne("Ouvre ton hôtel de ville", "C'est d'ici que tu diriges ta ville.", null, mairie, null, List.of(),
          new Cible("Hôtel de ville", 12), null, null, ACTE1, 1, 2, false, false), false, false));
        final Consigne stock1 = new Consigne("Construis un entrepôt", "Les ressources de ta ville y sont rangées.", null, entrepot, null,
          List.of(new Pas("Construis un entrepôt", Etat.EN_COURS), new Pas("Ouvre ton entrepôt", Etat.A_VENIR)), null, new Ou(FONDAMENTAUX, "FUNDAMENTALS"), null,
          ACTE2, 0, 7, false, false);
        out.add(new Cas("stock1", stock1, false, false));
        out.add(new Cas("chantier", new Consigne("Entrepôt en chantier…", null, null, entrepot, null,
          List.of(new Pas("Construis un entrepôt", Etat.EN_COURS), new Pas("Ouvre ton entrepôt", Etat.A_VENIR)), null, null, null, ACTE2, 0, 7, true, false), false,
          false));
        out.add(new Cas("stock2", ouvreEntrepot(entrepot), false, false));
        final Consigne binome = new Consigne("Invite ton binôme", "À deux, vous dirigez la même ville.", "Hôtel de ville › Membres. Seul ? Dis-le là.", mairie, null,
          List.of(), null, new Ou("Hôtel de ville › Membres", null), null, ACTE2, 1, 7, false, false);
        out.add(new Cas("binome", binome, false, false));
        out.add(new Cas("loger", new Consigne("Place 5 habitations", null, null, maison, new Compteur(2, 5), List.of(), null, new Ou(FONDAMENTAUX, "FUNDAMENTALS"),
          null, ACTE2, 2, 7, false, false), false, false));
        out.add(new Cas("or2", new Consigne("Construis la Mine à couronnes", "Tout se paie en Couronnes.", null, mine, null,
          List.of(new Pas("Construis la Banque régionale", Etat.FAIT), new Pas("Construis la Mine à couronnes", Etat.EN_COURS),
            new Pas("Ramasse l'or de la mine", Etat.A_VENIR)), null, new Ou(FONDAMENTAUX, "FUNDAMENTALS"), null, ACTE2, 4, 7, false, false), false, false));
        out.add(new Cas("toutpret", new Consigne("Améliore ton hôtel de ville", "Débloque l'armée, le commerce et les murailles.", null, mairie, null, List.of(),
          null, new Ou("Hôtel de ville › Améliorer", null), null, ACTE2, 6, 7, false, true), false, false));
        out.add(new Cas("garnison3", new Consigne("Recrute un légionnaire", "Des soldats protègent tes habitants.", null, academie, null,
          List.of(new Pas("Construis la caserne", Etat.FAIT), new Pas("Construis l'académie de combat", Etat.FAIT), new Pas("Recrute un légionnaire", Etat.EN_COURS)),
          new Cible("Académie", 13), null, null, ACTE3, 1, 5, false, false), false, false));
        out.add(new Cas("murailles", new Consigne("Trace une muraille", "Offerte, quelle que soit sa taille : entoure toute ta ville.", null, mur, null, List.of(),
          null, new Ou("Catalogue › Murailles", "WALLS"), null, ACTE3, 2, 5, false, false), false, false));
        out.add(new Cas("fin", new Consigne("Ta ville tient debout !", null, null, null, null,
          List.of(new Pas("Vise le niveau 3.", Etat.IDEE), new Pas("Trouve des alliés : touche G.", Etat.IDEE),
            new Pas("Retourne à la cité impériale : boutiques, arène.", Etat.IDEE)), null, null, "D'autres idées : hôtel de ville › Tutoriel.", ACTE3, 0, 0,
          false, false), false, false));
        // The longest task of the course, with everything a card can carry
        out.add(new Cas("longue", new Consigne("Construis l'académie de combat", "Des soldats protègent tes habitants.", null, academie, null,
          List.of(new Pas("Construis la caserne", Etat.FAIT), new Pas("Construis l'académie de combat", Etat.EN_COURS), new Pas("Recrute un légionnaire", Etat.A_VENIR)),
          null, new Ou("Catalogue › Armée", "ARMY"), null, ACTE3, 1, 5, false, false), false, false));
        out.add(new Cas("relance", binome, true, false));
        out.add(new Cas("relance-explorer", out.get(0).consigne(), true, false));
        out.add(new Cas("barre", stock1, false, true));
        return out;
    }

    private static Consigne ouvreEntrepot(final Icone entrepot)
    {
        return new Consigne("Ouvre ton entrepôt", "Un cadeau t'attend.", null, entrepot, null,
          List.of(new Pas("Construis un entrepôt", Etat.FAIT), new Pas("Ouvre ton entrepôt", Etat.EN_COURS)), new Cible("Entrepôt", 20), null, null, ACTE2, 0, 7,
          false, false);
    }

    /** The change of task with a reward: the warehouse objective paid, then the houses. */
    public static Changement.Sequence sequence(final boolean icones)
    {
        return new Changement.Sequence("Construis un entrepôt", "+10 Couronnes, 16 pains, 3 outils",
          new Consigne("Place 5 habitations", "Un lit libre attire un nouvel habitant.", null, icone(icones, "minecolonies:blockhutcitizen"), new Compteur(0, 5),
            List.of(), null, new Ou(FONDAMENTAUX, "FUNDAMENTALS"), null, ACTE2, 1, 7, false, false));
    }

    /** The change of task with nothing paid: the warehouse stands, it is to be opened. */
    public static Changement.Sequence sequenceSans(final boolean icones)
    {
        return new Changement.Sequence(null, null, ouvreEntrepot(icone(icones, "minecolonies:blockhutwarehouse")));
    }

    /** The lines a card may take on its parchment: the height the mock-ups promise. */
    public static int lignesMax(final Style style, final Consigne c, final boolean relance)
    {
        final boolean idees = c.pas().stream().anyMatch(p -> p.etat() == Etat.IDEE);
        if (idees)
        {
            // Title, three ideas (one on two lines), the note on two; one more for the class line while it shows
            return 4 + (int) c.pas().stream().filter(p -> p.etat() == Etat.IDEE).count();
        }
        if (style == Style.C)
        {
            return relance ? 3 : 1;
        }
        // A task over 25 characters (section 8, point 9 forbids them) costs a line at the tightest scale
        // So does a « où » that names the building after its category (« Fondamentaux › Banque régionale »): the card is 210 wide at most
        return (style == Style.A ? 5 : 6) + (relance ? 1 : 0) + (c.note() != null ? 2 : 0) + (c.texte().length() > 25 ? 1 : 0)
                 + (style != Style.C && c.ou() != null && c.ou().texte().length() > 26 ? 1 : 0);
    }

    private static Icone icone(final boolean icones, final String id)
    {
        if (!icones)
        {
            return new Icone(null, "FUNDAMENTALS");
        }
        final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        return item == Items.AIR ? new Icone(null, "FUNDAMENTALS") : new Icone(new ItemStack(item), null);
    }

    // --- Targets ---

    public static void add(final List<UiScenarios.Target> targets, @Nullable final IColonyView colony)
    {
        // Today's card first: its long waits let the chat lines of the request's commands fade before the mock-ups
        actuelles(targets, colony);
        final List<Cas> tous = cas(true);
        for (final Style style : Style.values())
        {
            final String prefixe = "maq-" + style.name().toLowerCase(java.util.Locale.ROOT) + "-";
            for (final Cas each : tous)
            {
                targets.add(new UiScenarios.Target(prefixe + each.id(), 6,
                  () -> montrer(new Scene(prefixe + each.id(), style, each.consigne(), each.relance(), each.barre(), null, 0)), java.util.Objects::isNull));
            }
            for (final long t : SEQ)
            {
                targets.add(new UiScenarios.Target(prefixe + "seq-" + t, 6, () -> montrer(new Scene(prefixe + "seq-" + t, style, null, false, false, sequence(true), t)),
                  java.util.Objects::isNull));
            }
            for (final long t : SEQ_SANS)
            {
                targets.add(new UiScenarios.Target(prefixe + "seqsans-" + t, 6,
                  () -> montrer(new Scene(prefixe + "seqsans-" + t, style, null, false, false, sequenceSans(true), t)), java.util.Objects::isNull));
            }
        }
    }

    private static void montrer(final Scene s)
    {
        final Minecraft mc = Minecraft.getInstance();
        ClientTutorial.setSuspended(true);
        mc.setScreen(null);
        mc.player.getInventory().selected = 4;
        scene = s;
        reste = VIE;
        barre(s.barre());
    }

    /** A site's bar as the server shows one, known to this client only. */
    static void barre(final boolean voulue)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (voulue == barrePosee)
        {
            return;
        }
        if (voulue)
        {
            final BossEvent event = new BossEvent(BARRE, Component.literal("⚒ Entrepôt · niveau 1"), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS)
            {
            };
            event.setProgress(0.4f);
            mc.gui.getBossOverlay().update(ClientboundBossEventPacket.createAddPacket(event));
        }
        else
        {
            mc.gui.getBossOverlay().update(ClientboundBossEventPacket.createRemovePacket(BARRE));
        }
        barrePosee = voulue;
    }

    // --- Today's card in the same states ---

    private static void actuelles(final List<UiScenarios.Target> targets, @Nullable final IColonyView colony)
    {
        // The zone's sign drops over the card when the made-up city appears: shot once it has left
        actuelle(targets, "cheval", 190, () -> sansVille(true));
        actuelle(targets, "explorer", () -> sansVille(false));
        actuelle(targets, "relance-explorer", () -> sansVille(false));
        if (colony == null)
        {
            return;
        }
        final String key = colony.getDimension().location() + "|" + colony.getID();
        final Set<String> debut = Set.of(Parcours.FONDER, Parcours.DIRIGER);
        actuelle(targets, "diriger", () -> etat(key, Map.of("townhall", List.of(1)), Set.of(), Set.of(), Set.of(Parcours.FONDER), Parcours.DIRIGER));
        actuelle(targets, "stock1", () -> etat(key, Map.of("townhall", List.of(1)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK));
        actuelle(targets, "chantier", () -> etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(0)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK));
        actuelle(targets, "stock2", () -> etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK));
        final Set<String> stock = Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK);
        final Set<String> ouverts = Set.of("townhall", "warehouse");
        actuelle(targets, "binome", () -> etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), ouverts, stock, Parcours.BINOME));
        actuelle(targets, "relance", () -> etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), ouverts, stock, Parcours.BINOME));
        // Today's answer to a paid objective: the small banner, shot while it stands
        actuelle(targets, "seq-800", 16, () -> {
            etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1)), Set.of(), ouverts, stock, Parcours.BINOME);
            fr.kodistan.interregne.client.tutorial.Bandeaux.vider();
            fr.kodistan.interregne.client.tutorial.Bandeaux.montrer("Construis un entrepôt", "+10 Couronnes, 16 pains, 3 outils", false);
        });
        actuelle(targets, "barre", () -> {
            etat(key, Map.of("townhall", List.of(1)), Set.of(), Set.of("townhall"), debut, Parcours.STOCK);
            scene = new Scene("maq-actuelle-barre", null, null, false, true, null, 0);
            barre(true);
        });
        actuelle(targets, "loger", () -> etat(key, Map.of("townhall", List.of(1), "warehouse", List.of(1), "residence", List.of(0, 0)), Set.of(Parcours.INVITATION),
          ouverts, Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.BINOME), Parcours.LOGER));
        actuelle(targets, "or2", () -> etat(key,
          Map.of("townhall", List.of(1), "warehouse", List.of(1), "residence", List.of(1, 1, 1, 1, 1), "banque_regionale", List.of(1)),
          Set.of(Parcours.INVITATION, Parcours.CHEMIN), ouverts,
          Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.BINOME, Parcours.LOGER, Parcours.CHEMINS), Parcours.OR));
        actuelle(targets, "toutpret", () -> etat(key,
          Map.of("townhall", List.of(1), "warehouse", List.of(1), "residence", List.of(1, 1, 1, 1, 1), "banque_regionale", List.of(1), "mine_couronnes", List.of(1),
            "chickenherder", List.of(1), "cook", List.of(1)), Set.of(Parcours.INVITATION, Parcours.CHEMIN, Parcours.FILONS), ouverts,
          Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.BINOME, Parcours.LOGER, Parcours.CHEMINS, Parcours.OR, Parcours.NOURRIR),
          Parcours.NIVEAU2));
        actuelle(targets, "garnison3", () -> apres(key, Set.of(Parcours.SOIN), true, Parcours.GARNISON));
        actuelle(targets, "longue", () -> apres(key, Set.of(Parcours.SOIN), false, Parcours.GARNISON));
        actuelle(targets, "murailles", () -> apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT), true, Parcours.MURAILLES));
        actuelle(targets, "fin", () -> {
            apres(key, Set.of(Parcours.SOIN, Parcours.RECRUTEMENT, Parcours.MURAILLE, Parcours.RECOLTE, Parcours.DECORE), true, Parcours.FIN);
            fr.kodistan.interregne.client.rpg.classes.ClientClasses.forcer(null, false);
        });
    }

    private static void actuelle(final List<UiScenarios.Target> targets, final String id, final Runnable etat)
    {
        actuelle(targets, id, 70, etat);
    }

    private static void actuelle(final List<UiScenarios.Target> targets, final String id, final int attente, final Runnable etat)
    {
        targets.add(new UiScenarios.Target("maq-actuelle-" + id, attente, () -> {
            final Minecraft mc = Minecraft.getInstance();
            // No mock-up drawn, but the boss bars of the test world hidden as in the mock-ups' captures
            scene = new Scene("maq-actuelle-" + id, null, null, false, false, null, 0);
            reste = attente + VIE;
            barre(false);
            mc.player.getInventory().selected = 4;
            mc.setScreen(null);
            etat.run();
        }, java.util.Objects::isNull));
    }

    private static void sansVille(final boolean cheval)
    {
        final Minecraft mc = Minecraft.getInstance();
        PremierChevalClient.receive(null);
        ClientMusic.setCityZone(null);
        ClientFondation.set(new FondationPayload(FondationLimites.Limites.AUCUNE, List.of()));
        if (cheval)
        {
            ClientMusic.setCityZone(CityZone.square(mc.level.dimension().location().toString(), mc.player.getX(), mc.player.getZ() - 10, 20));
            ClientFondation.set(new FondationPayload(new FondationLimites.Limites(300, 900, 3000), List.of()));
            PremierChevalClient.receive(new PremierChevalPayload(PremierCheval.PARLER, mc.player.blockPosition().offset(20, 0, 0)));
        }
        ClientTutorial.setSuspended(false);
        Conseils.oublier();
        ClientTutorial.apply(new TutorialSyncPayload("", "", true, false, false, Map.of(), Set.of(), Set.of(), Set.of(), Set.of(), Parcours.FONDER, 0));
    }

    /** Level 2 reached, these actions done and their objectives paid, {@code suivi} followed. */
    private static void apres(final String key, final Set<String> actions, final boolean academie, final String suivi)
    {
        final Map<String, List<Integer>> batiments = new HashMap<>(Map.of("townhall", List.of(2), "warehouse", List.of(1), "residence", List.of(1, 1, 1, 1, 1),
          "banque_regionale", List.of(1), "mine_couronnes", List.of(1), "chickenherder", List.of(1), "cook", List.of(1), "barracks", List.of(1)));
        final Set<String> payes = new HashSet<>(Set.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.BINOME, Parcours.LOGER, Parcours.CHEMINS,
          Parcours.OR, Parcours.NOURRIR, Parcours.NIVEAU2));
        final Set<String> faites = new HashSet<>(actions);
        faites.addAll(Set.of(Parcours.FILONS, Parcours.CHEMIN, Parcours.INVITATION));
        if (academie)
        {
            batiments.put("combatacademy", List.of(1));
        }
        if (actions.contains(Parcours.RECRUTEMENT))
        {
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
        etat(key, batiments, faites, Set.of("townhall", "warehouse"), payes, suivi);
    }

    private static void etat(final String key, final Map<String, List<Integer>> batiments, final Set<String> actions, final Set<String> ouverts,
      final Set<String> payes, final String suivi)
    {
        PremierChevalClient.receive(null);
        ClientTutorial.setSuspended(false);
        Conseils.oublier();
        // The visit of the counters seen: it would open by itself over the card once the gold objective is paid
        ClientTutorial.apply(new TutorialSyncPayload(key, "Bourg-Épine", true, false, false, batiments, actions, ouverts, payes,
          Set.of(fr.kodistan.interregne.client.tutorial.Visite.ID), suivi, 0));
    }

    // --- Drawing ---

    static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Scene s = scene;
        final Minecraft mc = Minecraft.getInstance();
        if (s == null || s.style() == null || mc.player == null || mc.options.hideGui || mc.screen != null)
        {
            return;
        }
        final Font font = mc.font;
        final int w = g.guiWidth();
        final int h = g.guiHeight();
        // The counters of the top right corner keep their size in real pixels: wider in GUI units at a small scale
        final Place place = new Place(w, h, s.barre() ? sousBarres(mc, h) : 0, w - (int) Math.ceil(164 / mc.getWindow().getGuiScale()));
        final long now = net.minecraft.Util.getMillis();
        if (s.sequence() != null)
        {
            Changement.dessiner(g, font, s.style(), place, s.sequence(), s.t(), now);
            return;
        }
        final Consigne c = s.consigne();
        final Mise mise = ConsigneMise.calculer(ConsigneDessin.mesure(font), s.style(), c, place, s.relance());
        ConsigneDessin.dessiner(g, font, mise, c, now, s.relance() ? 0.85f : 0);
        if (c.cible() != null)
        {
            flecheDeBord(g, font, w, h, s.style() == Style.C ? null : c.cible().texte());
        }
        controler(s, font, mise, place, c);
    }

    private static int sousBarres(final Minecraft mc, final int height)
    {
        final int bars = ((BossHealthOverlayAccessor) mc.gui.getBossOverlay()).interregne$events().size();
        int y = 12;
        for (int i = 0; i < bars && y < height / 3; i++)
        {
            y += 19;
        }
        return bars == 0 ? 0 : y - 4;
    }

    /** Today's edge arrow, standing in for the real one (the tutorial is suspended): it says where, the card says what. */
    private static void flecheDeBord(final GuiGraphics g, final Font font, final int w, final int h, @Nullable final String libelle)
    {
        final int cx = w - 22;
        final int cy = h * 56 / 100;
        Dessin.fleche(g, cx, cy, 22, 0, Dessin.GOLD, Dessin.GOLD_EDGE);
        if (libelle != null)
        {
            final int lw = font.width(libelle);
            final int x = cx - 16 - lw - 4;
            g.fill(x - 3, cy - 6, x + lw + 2, cy + 6, 0xB0000000);
            g.drawString(font, libelle, x, cy - 4, 0xFFFFFFFF, false);
        }
    }

    private static void controler(final Scene s, final Font font, final Mise mise, final Place place, final Consigne c)
    {
        final String cle = s.nom() + "_" + place.largeur() + "x" + place.hauteur();
        if (!controles.add(cle))
        {
            return;
        }
        final List<String> lignes = new ArrayList<>();
        final int[] b = mise.englobante();
        lignes.add(cle + " : boîte " + b[0] + "," + b[1] + " à " + b[2] + "," + b[3] + ", " + mise.lignes() + " ligne(s)");
        for (final String each : ConsigneMise.controler(ConsigneDessin.mesure(font), mise, place, lignesMax(s.style(), c, s.relance())))
        {
            lignes.add("    ! " + each);
        }
        final Path file = Minecraft.getInstance().gameDirectory.toPath().resolve("uishot").resolve("maq-controle.txt");
        try
        {
            Files.write(file, lignes, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("MaquetteCarte : rapport non écrit", e);
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Calque
    {
        private Calque()
        {
        }

        @SubscribeEvent
        public static void onRegisterLayers(final RegisterGuiLayersEvent event)
        {
            event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "maquette_carte"), MaquetteCarte::render);
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Vie
    {
        private Vie()
        {
        }

        /** A scene lasts its capture, no longer: the next target, whatever it is, starts from a clean HUD. */
        @SubscribeEvent
        public static void onTick(final ClientTickEvent.Post event)
        {
            if (scene != null && --reste <= 0)
            {
                scene = null;
                if (Minecraft.getInstance().level != null)
                {
                    barre(false);
                }
                barrePosee = false;
            }
        }

        /** The test world's own boss bars would push every card down: hidden while a scene without a bar is shown. */
        @SubscribeEvent
        public static void onLayer(final RenderGuiLayerEvent.Pre event)
        {
            if (scene != null && !scene.barre() && VanillaGuiLayers.BOSS_OVERLAY.equals(event.getName()))
            {
                event.setCanceled(true);
            }
        }
    }
}
