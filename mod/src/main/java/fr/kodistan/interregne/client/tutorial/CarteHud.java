package fr.kodistan.interregne.client.tutorial;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.CrateRows;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import fr.kodistan.interregne.client.tutorial.consigne.Changement;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneDessin;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mise;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Place;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Style;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneSuite;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The quest card on the HUD (conception tuto-interface, sections 2, 8 and 9: shape A, « La consigne seule »): the one task
 * to do now, at a fixed place in the top left corner, only when no screen is open. Its words come from
 * {@link Cartes#consigne} (pure), its layout from {@link ConsigneMise}, its drawing from {@link ConsigneDessin}; when the
 * task changes, {@link ConsigneSuite} plays {@link Changement} on a plate at the top centre, which then glides here.
 * <p>
 * Also the arrow on the screen's edge when the building to go into is out of sight (the gold arrow in the world shows it
 * once in sight): neither it nor its label is ever drawn over the card or the central plate. The end card « Et
 * maintenant ? » stays until the player opens his town hall, or 3 min.
 */
public final class CarteHud
{
    private static final long FIN_MS = 3 * 60_000;
    private static final long PULSE_MS = 1200;
    private static final int EDGE_ARROW = 22;
    private static final int EDGE_MARGIN = 22;
    private static final int HALO = 0xB0000000;

    /**
     * What was drawn at the last frame, for the captures' checks.
     *
     * @param autres the other boxes of the HUD drawn at that frame (edge arrow, its label, gesture, banners)
     */
    public record Rendu(Consigne consigne, Mise mise, Place place, boolean relance, int[] boite, List<int[]> autres)
    {
    }

    private static final ConsigneSuite SUITE = new ConsigneSuite();
    private static final Map<String, Consigne.Icone> ICONES = new HashMap<>();
    private static long finDepuis;
    private static boolean relance;
    private static long relanceDepuis;
    @Nullable
    private static String texteAffiche;
    /** The central plate drawn at this frame, or null. */
    @Nullable
    private static int[] plaque;
    /** The card drawn at this frame, or null. */
    @Nullable
    private static int[] carte;
    @Nullable
    private static Rendu rendu;
    private static final List<int[]> fleches = new ArrayList<>();
    // Captures: a sequence frozen at a time, the nudge held
    @Nullable
    private static Changement.Sequence figee;
    private static long figeeA;
    @Nullable
    private static Boolean relanceForcee;
    @Nullable
    private static Boolean pretForce;
    @Nullable
    private static Integer barresForcees;

    /** The objective and task the card (or the change of task) told last, see {@link #annoncee}. */
    @Nullable
    private static String dite;
    /** The card settled on screen holds a task to act on: nothing opens nor spreads over it (G8). */
    private static boolean aFaire;
    /** The task of the moment is a wait, as {@link Cartes} wrote it at the last frame. */
    private static boolean enAttente;

    private CarteHud()
    {
    }

    private static String etape()
    {
        final Parcours.Objectif suivi = ClientTutorial.suivi();
        final Parcours.Tache tache = ClientTutorial.tache();
        return (suivi == null ? "" : suivi.id()) + "|" + (tache == null ? "" : tache.cle() + tache.type());
    }

    /**
     * Whether the task of the moment was told: the arrow, the frame and the gesture of a task never come before its words (T1).
     */
    static boolean annoncee()
    {
        return fr.kodistan.interregne.client.dev.TutoShots.enCours() || etape().equals(dite);
    }

    static boolean aFaire()
    {
        return aFaire;
    }

    static boolean chantierNiveau2()
    {
        final IBuildingView hall = ClientTutorial.building("townhall");
        return hall != null && hall.getBuildingLevel() == 1 && hall.isBuilding();
    }

    /** Nothing to do now but wait: a site rises, the rival comes or fights. */
    static boolean attente()
    {
        final Parcours.Tache tache = ClientTutorial.tache();
        if (tache != null && tache.cle().equals(Parcours.REPOUSSE))
        {
            return GesteHud.cibleType() == null;
        }
        return enAttente;
    }

    private static void dire(@Nullable final Consigne montree, @Nullable final Consigne voulue)
    {
        if (montree == null || voulue != null && !montree.texte().equals(voulue.texte()))
        {
            return;
        }
        dite = etape();
        if (Parcours.DOLEANCES.equals(ClientTutorial.suivi() == null ? null : ClientTutorial.suivi().id()))
        {
            ClientTutorial.marquerVu(fr.kodistan.interregne.tutorial.Tutorial.DOLEANCE_DITE);
        }
    }

    // --- What the rest of the HUD may ask ---

    /**
     * The boxes the tutorial holds on the HUD at this frame, {x0, y0, x1, y1} each: the card and, during a change of task,
     * the central plate. Nothing else is to be drawn over them.
     */
    public static List<int[]> boites()
    {
        final List<int[]> out = new ArrayList<>();
        if (carte != null)
        {
            out.add(carte);
        }
        if (plaque != null)
        {
            out.add(plaque);
        }
        return out;
    }

    /** The central plate of a change of task at this frame, or null. */
    @Nullable
    static int[] boitePlaque()
    {
        return plaque;
    }

    /** The card's right edge at this frame, 0 when it is not drawn: the members' notices start right of it. */
    public static int bordDroit()
    {
        return carte == null ? 0 : carte[2];
    }

    /** Where the counters of the top right corner begin: a sign moved off the card stays left of them. */
    public static int droiteLibre()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final int width = minecraft.getWindow().getGuiScaledWidth();
        // The counters' zones are their figures; their plates are 164 real pixels wide (the zone's sign ran over the gold at 854×480)
        final int plaques = width - (int) Math.ceil(164 / minecraft.getWindow().getGuiScale()) - 2;
        return Math.min(plaques, place(minecraft, width, minecraft.getWindow().getGuiScaledHeight()).droiteLibre());
    }

    /** The task written on the HUD now, word for word (the referee's « que dois-tu faire maintenant ? »), or null. */
    @Nullable
    public static String consigneAffichee()
    {
        return texteAffiche;
    }

    /** An objective was paid: its success opens the next change of task (called by {@link Bandeaux} for the server's « ✓ »). */
    static void reussite(final String id, final String texte, final String recompense)
    {
        SUITE.reussite(id, texte, recompense);
    }

    /** A change of task plays or waits its turn. */
    static boolean annonce()
    {
        return SUITE.occupe();
    }

    static boolean enSequence()
    {
        return SUITE.enSequence();
    }

    static void oublier()
    {
        SUITE.oublier();
        dite = null;
        aFaire = false;
        figee = null;
        relanceForcee = null;
        texteAffiche = null;
    }

    /** Captures: the next task sits on the card at once, no entry, nothing frozen. */
    public static void poser()
    {
        SUITE.poser();
        figee = null;
        relanceForcee = null;
        barresForcees = null;
    }

    /** Captures: this change of task, held at {@code t} ms. */
    public static void figer(final Changement.Sequence sequence, final long t)
    {
        figee = sequence;
        figeeA = t;
    }

    /** Captures: the task the card would write for the state of the moment. */
    @Nullable
    public static Consigne consigneDuMoment()
    {
        return Cartes.consigne(contexte(), CarteHud::categorie, CarteHud::icone);
    }

    /** Captures: « the town hall's level 2 can be bought » held (true, false), or read from the town (null). */
    public static void forcerPret(@Nullable final Boolean value)
    {
        pretForce = value;
    }

    /** Captures: the first free row under the boss bars held (0 for no bar), or read from the game (null). */
    public static void forcerBarres(@Nullable final Integer value)
    {
        barresForcees = value;
    }

    /** Captures: the nudge held on (true), or left to the clock (null). */
    public static void forcerRelance(@Nullable final Boolean value)
    {
        relanceForcee = value;
    }

    @Nullable
    public static Rendu dernierRendu()
    {
        return rendu;
    }

    static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        plaque = null;
        carte = null;
        rendu = null;
        fleches.clear();
        if (!ClientTutorial.actif())
        {
            aFaire = false;
            SUITE.oublier();
            texteAffiche = null;
            return;
        }
        if (minecraft.player == null || minecraft.options.hideGui)
        {
            return;
        }
        if (minecraft.screen != null)
        {
            // Never over a window (P6): the change of task waits for it to close
            SUITE.ecran();
            return;
        }
        Secours.monde(ClientTutorial.etat());
        if (figee == null && LimiteHud.message() && SUITE.enSequence())
        {
            // The Empire's red message came up at the frame the task changed (it is drawn after the card): the change of
            // task starts again once it has gone, as after a window, instead of playing under it
            SUITE.ecran();
            return;
        }
        final Font font = minecraft.font;
        final int width = g.guiWidth();
        final int height = g.guiHeight();
        final long now = Util.getMillis();
        final Contexte ctx = contexte();
        // The level-up's banner and its points plate run under the card's right edge (integ-2): no box known, the card waits
        final Consigne consigne = Bandeaux.autreVisible() ? null : Cartes.consigne(ctx, CarteHud::categorie, CarteHud::icone);
        enAttente = consigne != null ? consigne.attente() : enAttente && Bandeaux.autreVisible();
        final Place place = place(minecraft, width, height);
        final ConsigneMise.Mesure mesure = ConsigneDessin.mesure(font);

        // Stuck (P10): the card pulses once and says more
        final boolean cale = relanceForcee != null ? relanceForcee : Secours.caleMonde(true, Secours.depuisMonde());
        if (cale && !relance)
        {
            relanceDepuis = now;
        }
        relance = cale;

        // One after the other: the change of task never plays over the town's sign nor the zone's
        final boolean libre = !Bandeaux.retient() && !fr.kodistan.interregne.client.hud.ColonyBanner.enCours() && !LimiteHud.message()
                                && !fr.kodistan.interregne.client.zone.PanneauZone.enCours();
        final boolean visite = !ClientTutorial.vu(Visite.ID) && !fr.kodistan.interregne.client.dev.TutoShots.enCours()
                                 && InterregneHud.zone(InterregneHud.Compteur.OR) != null;
        final ConsigneSuite.Vue vue = figee != null ? new ConsigneSuite.Vue(null, figee, figeeA, List.of())
                                        : SUITE.image(now, consigne, libre, visite, Parcours.OR);
        vue.sons().forEach(CarteHud::son);
        dire(vue.carte() != null ? vue.carte() : vue.sequence() != null && vue.t() >= Changement.debutAnnonce(vue.sequence()) ? vue.sequence().nouvelle() : null, consigne);
        aFaire = vue.carte() != null && !vue.carte().attente() || vue.sequence() != null && vue.sequence().nouvelle() != null
                   && vue.t() >= Changement.debutAnnonce(vue.sequence()) && !vue.sequence().nouvelle().attente();
        if (vue.sequence() != null)
        {
            final Changement.Sequence s = vue.sequence();
            Changement.dessiner(g, font, Style.A, place, s, vue.t(), now);
            plaque = Changement.plaque(mesure, place, s);
            if (s.nouvelle() != null && vue.t() >= Changement.debutGlisse(s))
            {
                // Gliding: the place it leaves and the one it reaches are both held
                carte = ConsigneMise.calculer(mesure, Style.A, s.nouvelle(), place, false).boite();
            }
            texteAffiche = s.nouvelle() != null && vue.t() >= Changement.debutAnnonce(s) ? ecrit(s.nouvelle()) : s.reussite();
            if (s.nouvelle() != null && vue.t() >= Changement.debutAnnonce(s))
            {
                ClientTutorial.oublierRepere();
            }
        }
        else if (vue.carte() != null && (fr.kodistan.interregne.client.zone.PanneauZone.carteCede()
                                           || fr.kodistan.interregne.client.hud.ColonyBanner.carteCede()))
        {
            // A sign of the top of the screen found no place clear of the card (Duncan's scale 4): the card comes back after it
            texteAffiche = ecrit(vue.carte());
        }
        else if (vue.carte() != null)
        {
            final Consigne c = vue.carte();
            final boolean longue = relance && c.texteLong() != null;
            final Mise mise = ConsigneMise.calculer(mesure, Style.A, c, place, longue);
            // The red message of the Empire's limit stays where it is: the card steps under it
            final int[] limite = LimiteHud.boite();
            final int[] b = mise.boite();
            final int dy = limite != null && hits(b, limite) ? limite[3] + 4 - b[1] : 0;
            final float p = (now - relanceDepuis) / (float) PULSE_MS;
            final float pulse = !longue ? 0 : relanceForcee != null ? 0.85f : p < 1 ? Mth.sin(p * Mth.PI) : 0;
            g.pose().pushPose();
            g.pose().translate(0, dy, 0);
            ConsigneDessin.dessiner(g, font, mise, c, now, pulse);
            g.pose().popPose();
            carte = new int[] {b[0], b[1] + dy, b[2], b[3] + dy};
            texteAffiche = ecrit(c);
            fin(c);
            rendu = new Rendu(c, mise, place, longue, carte, new ArrayList<>());
        }
        else
        {
            texteAffiche = null;
        }

        final BlockPos repere = ClientTutorial.repere();
        final BlockPos cible = repere != null ? repere : ClientTutorial.cibleFleche();
        // Against its wall, or its gesture on screen: no edge arrow either (verif-t3, 010: « 1 bloc » beside « Ouvrir l'hôtel de ville »)
        if (cible != null && !WorldArrows.cachee(cible))
        {
            // Never over the card nor the central plate (P9)
            final List<int[]> obstacles = new ArrayList<>(boites());
            obstacles.add(keyHintsBox(minecraft, width, height));
            // Never on the hearts, the food or the hotbar (naif-5b, 033, 105, 114)
            obstacles.add(barreBox(width, height));
            // Nor on the action bar line, where the city's games write their timer and score (j2-capitale, 102-115)
            obstacles.add(new int[] {width / 2 - 160, height - 82, width / 2 + 160, height - 54});
            // Nor on the counters of the top right corner (UiShot: « Marchand de chevaux · 16 blocs » ran into the gold)
            for (final InterregneHud.Compteur each : InterregneHud.Compteur.values())
            {
                final int[] zone = InterregneHud.zone(each);
                if (zone != null && zone[2] > 0)
                {
                    obstacles.add(new int[] {zone[0], zone[1], zone[0] + zone[2], zone[1] + zone[3]});
                }
            }
            // Never under a banner (T10)
            for (final int[] each : new int[][] {Bandeaux.boitePetit(), Bandeaux.boiteGrand(), LimiteHud.boite(), GesteHud.boite()})
            {
                if (each != null)
                {
                    obstacles.add(each);
                }
            }
            final String type = GesteHud.cibleType();
            final String sortie = libelleSortie(cible);
            final boolean porte = repere == null && !cible.equals(ClientTutorial.cibleMonde());
            final String libelle = porte ? "Porte · " + blocs(WorldArrows.distance(cible)) : repere != null ? ClientTutorial.repereNom() + " · " + blocs(WorldArrows.distance(cible)) : sortie != null ? sortie
              : (type == null ? "" : (Cartes.RIVALE.equals(type) ? ClientTutorial.nomRivale() : fr.kodistan.interregne.client.tutorial.conseils.Monde.titre(type)) + " · ")
                + blocs(WorldArrows.distance(cible));
            edgeArrow(g, font, width, height, minecraft, WorldArrows.pointe(cible), libelle, !WorldArrows.cachee(cible), obstacles);
        }
        if (rendu != null)
        {
            rendu.autres().addAll(fleches);
            for (final int[] each : new int[][] {Bandeaux.boitePetit(), Bandeaux.boiteGrand(), GesteHud.boite(),
              fr.kodistan.interregne.client.zone.PanneauZone.boite(), fr.kodistan.interregne.client.hud.ColonyBanner.boite()})
            {
                if (each != null)
                {
                    rendu.autres().add(each);
                }
            }
        }
    }

    /** The task as the card writes it, its counter included. */
    private static String ecrit(final Consigne c)
    {
        final Consigne.Compteur compteur = c.compteur() != null ? c.compteur() : c.compteurDePas();
        return c.texte() + (compteur == null ? "" : " " + compteur.texte());
    }

    /**
     * The screen as the card needs it: the first free row under the boss bars, and where the counters of the top right
     * corner really begin (their zones as drawn, not an estimate).
     */
    static Place place(final Minecraft minecraft, final int width, final int height)
    {
        int droite = width;
        for (final InterregneHud.Compteur each : InterregneHud.Compteur.values())
        {
            final int[] zone = InterregneHud.zone(each);
            if (zone != null && zone[2] > 0)
            {
                droite = Math.min(droite, zone[0]);
            }
        }
        final int haut = Bandeaux.haut(minecraft);
        return new Place(width, height, barresForcees != null ? barresForcees : haut > 6 ? haut : 0, droite);
    }

    private static void son(final ConsigneSuite.Son son)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSoundManager() == null)
        {
            return;
        }
        // Two short, low sounds: the success, then the new task
        minecraft.getSoundManager().play(son == ConsigneSuite.Son.REUSSITE ? SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f, 0.35f)
          : SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.1f, 0.45f));
    }

    /**
     * The card's context: the pure state, and whether the town hall's level 2 can be bought now (crates in the warehouse
     * or carried, and the Couronnes) for « Tu as tout ! ».
     */
    static Contexte contexte()
    {
        final Contexte base = new Contexte(ClientTutorial.etat(), ClientTutorial.suivi(), ClientTutorial.tache(), java.util.Set.of(), Map.of(), false,
          ClientTutorial.villeFondee(), ClientTutorial.etat().vus());
        final Minecraft minecraft = Minecraft.getInstance();
        final Map<String, String> plus = new HashMap<>();
        plus.put("peutAmeliorer", peutAmeliorer() ? "oui" : "non");
        // Stuck in the world (40 s without the wand nor progress) while a building is to go into: the wand is offered too
        plus.put("caleMonde", ClientTutorial.cibleMonde() != null && Secours.caleMonde(true, Secours.depuisMonde()) ? "oui" : "non");
        plus.put("seul", seul() ? "oui" : "non");
        plus.put("chantierNiveau2", chantierNiveau2() ? "oui" : "non");
        if (!ClientTutorial.villeFondee() && minecraft.player != null && minecraft.level != null)
        {
            final String vise = GesteHud.vise(minecraft, null);
            if (vise != null)
            {
                plus.put("vise", vise);
            }
            if (fr.kodistan.interregne.client.colony.ClientFondation.horsEmpire(minecraft.level, minecraft.player.getX(), minecraft.player.getZ()) > 0)
            {
                plus.put("horsEmpire", "oui");
            }
        }
        if (fr.kodistan.interregne.client.rpg.classes.ClientClasses.connu())
        {
            plus.put("classe", fr.kodistan.interregne.client.rpg.classes.ClientClasses.recue() != null ? "oui" : "non");
        }
        if (ClientTutorial.phaseRivale() != fr.kodistan.interregne.network.RivaleSyncPayload.AUCUNE)
        {
            plus.putAll(ClientTutorial.faitsRivale());
        }
        final Contexte ctx = base.avecFaits(plus);
        final String type = GesteHud.cibleType();
        final BlockPos cible = ClientTutorial.cibleMonde();
        final Map<String, String> cheval = PremierChevalClient.faits();
        if (!cheval.isEmpty())
        {
            final Map<String, String> faits = new HashMap<>(cheval);
            faits.put("fleche", cible != null && !WorldArrows.cachee(cible) ? "oui" : "non");
            if (cible != null)
            {
                faits.put("distanceCible", Integer.toString(WorldArrows.distance(cible)));
            }
            return ctx.avecFaits(faits);
        }
        final int sortie = ClientTutorial.sortieCite();
        final String terrain = cible != null && cible.equals(ClientTutorial.terrain()) ? "oui" : "non";
        if (sortie > 0)
        {
            return ctx.avecFaits(Map.of(Cartes.TERRAIN, terrain, Cartes.SORTIE, Integer.toString(sortie), "dansLesMurs", ClientTutorial.dansLesMurs() ? "oui" : "non",
              "fleche", cible != null && !WorldArrows.cachee(cible) ? "oui" : "non"));
        }
        if (type == null || cible == null)
        {
            return ctx.avecFaits(Map.of(Cartes.TERRAIN, terrain));
        }
        // The same test as the world arrow and the edge arrow: the card names the arrow only while one is drawn
        return ctx.avecFaits(Map.of("cible", type, "distanceCible", Integer.toString(WorldArrows.distance(cible)), "fleche", WorldArrows.cachee(cible) ? "non" : "oui"));
    }

    /**
     * The town has one member and no invitation out: its « binôme » was done by « Je joue seul ».
     */
    private static boolean seul()
    {
        final fr.kodistan.interregne.network.MembresEtatPayload membres = fr.kodistan.interregne.client.hut.membres.ClientMembres.etat();
        return membres != null && membres.membres().size() < 2 && membres.sorties().isEmpty();
    }

    /**
     * Whether the town hall's level 2 can be bought now: crates there (warehouse, carried) and Couronnes (8.7).
     */
    public static boolean peutAmeliorer()
    {
        if (pretForce != null)
        {
            return pretForce;
        }
        final IBuildingView hall = ClientTutorial.building("townhall");
        final Minecraft minecraft = Minecraft.getInstance();
        if (hall == null || hall.getBuildingLevel() != 1 || hall.isBuilding() || minecraft.player == null)
        {
            return false;
        }
        try
        {
            final long owned = Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory())) + ClientTreasury.of(hall.getColony());
            return owned >= BuildCosts.forLevel("townhall", 2) && CrateRows.forBuilding(hall, true).stream().allMatch(CrateRows.Row::available);
        }
        catch (final RuntimeException e)
        {
            return false;
        }
    }

    @Nullable
    static Cartes.Categorie categorie(final String type)
    {
        try
        {
            if (!BuildingUnlocks.known(type))
            {
                return null;
            }
            final CatalogueIndex.Need need = CatalogueIndex.Need.of(BuildingUnlocks.groupOf(type));
            return new Cartes.Categorie(need.label(), need.name());
        }
        catch (final RuntimeException e)
        {
            return null;
        }
    }

    /**
     * The icon before the task: the building's hut block, the wand, the saddle; its catalogue category's icon when the block
     * has no item of that name.
     */
    @Nullable
    static Consigne.Icone icone(final String quoi)
    {
        if (ICONES.containsKey(quoi))
        {
            return ICONES.get(quoi);
        }
        final List<String> ids = switch (quoi)
        {
            case "baguette" -> List.of("structurize:sceptergold");
            case "selle" -> List.of("minecraft:saddle");
            case "epee" -> List.of("minecraft:iron_sword");
            case "bouclier" -> List.of("minecraft:shield");
            case "residence" -> List.of("minecolonies:blockhutcitizen");
            default -> List.of("minecolonies:blockhut" + quoi, InterregneMod.MODID + ":" + quoi, InterregneMod.MODID + ":blockhut" + quoi);
        };
        Consigne.Icone icone = null;
        for (final String id : ids)
        {
            final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
            if (item != Items.AIR)
            {
                icone = new Consigne.Icone(new ItemStack(item), null);
                break;
            }
        }
        if (icone == null)
        {
            final Cartes.Categorie categorie = categorie(quoi);
            icone = categorie == null ? null : new Consigne.Icone(null, categorie.id());
        }
        ICONES.put(quoi, icone);
        return icone;
    }

    /** The end card (its lines are ideas) is read after 3 min on screen. */
    private static void fin(final Consigne c)
    {
        if (c.pas().stream().noneMatch(p -> p.etat() == Consigne.Etat.IDEE))
        {
            finDepuis = 0;
            return;
        }
        final long now = Util.getMillis();
        if (finDepuis == 0)
        {
            finDepuis = now;
        }
        else if (now - finDepuis >= FIN_MS)
        {
            ClientTutorial.finLue();
        }
    }

    // --- The arrow on the screen's edge ---

    /**
     * The arrow's label on the way out of the imperial city: the card's own figure once past the drawbridge, and the bridge
     * named inside the walls (j1-decouvre: card and arrow read 458/470, 286/295, 177/190, and 500 against 240 in the city).
     */
    @Nullable
    private static String libelleSortie(final BlockPos cible)
    {
        if (PremierChevalClient.cible() != null)
        {
            return "Marchand de chevaux · " + blocs(WorldArrows.distance(cible));
        }
        final int sortie = ClientTutorial.sortieCite();
        if (cible.equals(ClientTutorial.terrain()))
        {
            return "Terrain dégagé · " + blocs(WorldArrows.distance(cible));
        }
        if (sortie <= 0)
        {
            return null;
        }
        return ClientTutorial.dansLesMurs() ? "Pont-levis · " + blocs(WorldArrows.distance(cible)) : blocs(sortie);
    }

    static String blocs(final int blocs)
    {
        return blocs + (blocs > 1 ? " blocs" : " bloc");
    }

    /**
     * The arrow on the screen's edge when the target is off screen; on screen, the world arrow's label under its tip
     * (« Académie · 50 blocs »: naif-4, 104-109, the arrow seemed to point at the warehouse in front of the academy).
     */
    private static void edgeArrow(final GuiGraphics graphics, final Font font, final int width, final int height, final Minecraft minecraft, final Vec3 target,
      final String distance, final boolean monde, final List<int[]> obstacles)
    {
        final Camera camera = minecraft.gameRenderer.getMainCamera();
        final Vec3 eye = camera.getPosition();
        final Vec3 d = target.subtract(eye);
        final double horizontal = Math.sqrt(d.x * d.x + d.z * d.z);
        final float yawTo = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        final float pitchTo = (float) -Math.toDegrees(Math.atan2(d.y, horizontal));
        final float dyaw = Mth.wrapDegrees(yawTo - camera.getYRot());
        final float dpitch = pitchTo - camera.getXRot();
        final double vfov = minecraft.options.fov().get();
        final double aspect = (double) width / Math.max(1, height);
        final double hfov = Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(vfov / 2)) * aspect));
        if (Math.abs(dyaw) < hfov / 2 * 0.85 && Math.abs(dpitch) < vfov / 2 * 0.85)
        {
            // On screen: the world arrow shows it, unless the card, a banner or the key hints sit over it (naif-2, 127)
            if (monde && !cacheeSous(graphics, font, width, height, camera, d, vfov, hfov, distance, obstacles))
            {
                sousLaFleche(graphics, font, width, height, camera, d, vfov, hfov, distance, barreBox(width, height));
            }
            return;
        }
        final double sx = Math.abs(dyaw) > 90 ? Math.signum(dyaw) : Math.sin(Math.toRadians(dyaw));
        final double sy = Math.abs(dyaw) > 90 ? 0 : Mth.clamp(dpitch / 90.0, -1, 1);
        final double angle = Math.atan2(sy, sx == 0 && sy == 0 ? 1 : sx);
        final double cos = Math.cos(angle);
        final double sin = Math.sin(angle);
        final double halfW = width / 2.0 - EDGE_MARGIN;
        final double halfH = height / 2.0 - EDGE_MARGIN;
        final double t = Math.min(Math.abs(cos) < 1e-4 ? Double.MAX_VALUE : halfW / Math.abs(cos), Math.abs(sin) < 1e-4 ? Double.MAX_VALUE : halfH / Math.abs(sin));
        float cx = (float) (width / 2.0 + cos * t);
        float cy = (float) (height / 2.0 + sin * t);
        final int dw = font.width(distance);
        int[] label = label(cx, cy, cos, sin, dw, width, height);
        for (final int[] box : obstacles)
        {
            if (hits(arrowBox(cx, cy), box) || hits(label, box))
            {
                final float half = EDGE_ARROW / 2f + 3 + 4;
                final float above = box[1] - half;
                final float below = box[3] + half;
                final boolean aboveFits = above >= EDGE_MARGIN / 2f;
                final boolean belowFits = below <= height - EDGE_MARGIN / 2f;
                cy = aboveFits && (!belowFits || Math.abs(cy - above) <= Math.abs(cy - below)) ? above : belowFits ? below : cy;
                label = label(cx, cy, cos, sin, dw, width, height);
            }
        }
        if (cos < 0)
        {
            // A card reaching down to the hotbar leaves no room above nor below it, and the arrow came back over its text
            // (« Récolte les caisses » unreadable): it goes to the card's right, above the action bar line
            for (final int[] box : obstacles)
            {
                if (hits(arrowBox(cx, cy), box) || hits(label, box))
                {
                    final float half = EDGE_ARROW / 2f + 3 + 4;
                    cx = box[2] + half + 1;
                    cy = Math.min(box[3], height - 82 - 4) - half;
                    label = label(cx, cy, cos, sin, dw, width, height);
                    break;
                }
            }
        }
        final float bounce = 2 * (0.5f + 0.5f * Mth.sin(Util.getMillis() / 160f));
        Dessin.fleche(graphics, cx + (float) cos * bounce, cy + (float) sin * bounce, EDGE_ARROW + 4, (float) angle, HALO, HALO);
        Dessin.fleche(graphics, cx + (float) cos * bounce, cy + (float) sin * bounce, EDGE_ARROW, (float) angle, Dessin.GOLD, Dessin.GOLD_EDGE);
        graphics.fill(label[0], label[1], label[2], label[3], HALO);
        graphics.drawString(font, distance, label[0] + 2, label[1] + 2, Dessin.GOLD, false);
        fleches.add(arrowBox(cx, cy));
        fleches.add(label);
    }

    /**
     * The world arrow is on screen but under a box of the HUD: a small arrow just outside that box points at it, from the
     * box's side nearest to it.
     */
    private static boolean cacheeSous(final GuiGraphics graphics, final Font font, final int width, final int height, final Camera camera, final Vec3 d,
      final double vfov, final double hfov, final String distance, final List<int[]> obstacles)
    {
        final Vec3 look = new Vec3(camera.getLookVector());
        final double forward = d.dot(look);
        if (forward <= 0.1)
        {
            return true;
        }
        final double px = width / 2.0 - d.dot(new Vec3(camera.getLeftVector())) / forward / Math.tan(Math.toRadians(hfov / 2)) * width / 2.0;
        final double py = height / 2.0 - d.dot(new Vec3(camera.getUpVector())) / forward / Math.tan(Math.toRadians(vfov / 2)) * height / 2.0;
        for (final int[] box : obstacles)
        {
            if (px < box[0] - 4 || px > box[2] + 4 || py < box[1] - 4 || py > box[3] + 4)
            {
                continue;
            }
            final float half = EDGE_ARROW / 2f + 6;
            // Each side: its distance to the point, the arrow's centre, its angle (pointing back into the box)
            final double[][] sides = {
              {box[2] - px, box[2] + half, py, Math.PI},
              {px - box[0], box[0] - half, py, 0},
              {box[3] - py, px, box[3] + half, -Math.PI / 2},
              {py - box[1], px, box[1] - half, Math.PI / 2}};
            double[] best = null;
            for (final double[] side : sides)
            {
                final boolean fits = side[1] >= EDGE_MARGIN / 2.0 && side[1] <= width - EDGE_MARGIN / 2.0 && side[2] >= EDGE_MARGIN / 2.0
                                     && side[2] <= height - EDGE_MARGIN / 2.0;
                // Out of this box is not into the next one: under the action bar line, « 281 blocs » was written on the hotbar
                if (fits && (best == null || side[0] < best[0]) && libre(side, font.width(distance), width, height, box, obstacles))
                {
                    best = side;
                }
            }
            if (best == null)
            {
                return true;
            }
            final float cx = (float) best[1];
            final float cy = (float) Mth.clamp(best[2], EDGE_MARGIN, height - EDGE_MARGIN);
            final double cos = Math.cos(best[3]);
            final double sin = Math.sin(best[3]);
            final int[] label = label(cx, cy, cos, sin, font.width(distance), width, height);
            final float bounce = 2 * (0.5f + 0.5f * Mth.sin(Util.getMillis() / 160f));
            Dessin.fleche(graphics, cx + (float) cos * bounce, cy + (float) sin * bounce, EDGE_ARROW + 4, (float) best[3], HALO, HALO);
            Dessin.fleche(graphics, cx + (float) cos * bounce, cy + (float) sin * bounce, EDGE_ARROW, (float) best[3], Dessin.GOLD, Dessin.GOLD_EDGE);
            graphics.fill(label[0], label[1], label[2], label[3], HALO);
            graphics.drawString(font, distance, label[0] + 2, label[1] + 2, Dessin.GOLD, false);
            fleches.add(arrowBox(cx, cy));
            fleches.add(label);
            return true;
        }
        return false;
    }

    private static boolean libre(final double[] side, final int dw, final int width, final int height, final int[] box, final List<int[]> obstacles)
    {
        final float cx = (float) side[1];
        final float cy = (float) Mth.clamp(side[2], EDGE_MARGIN, height - EDGE_MARGIN);
        final int[] texte = label(cx, cy, Math.cos(side[3]), Math.sin(side[3]), dw, width, height);
        for (final int[] autre : obstacles)
        {
            if (autre != box && (hits(arrowBox(cx, cy), autre) || hits(texte, autre)))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * The world arrow's label, just under its tip on screen: the building's name and the distance.
     */
    private static void sousLaFleche(final GuiGraphics graphics, final Font font, final int width, final int height, final Camera camera, final Vec3 d,
      final double vfov, final double hfov, final String distance, final int[] barre)
    {
        final double forward = d.dot(new Vec3(camera.getLookVector()));
        if (forward <= 0.1)
        {
            return;
        }
        final double px = width / 2.0 - d.dot(new Vec3(camera.getLeftVector())) / forward / Math.tan(Math.toRadians(hfov / 2)) * width / 2.0;
        final double py = height / 2.0 - d.dot(new Vec3(camera.getUpVector())) / forward / Math.tan(Math.toRadians(vfov / 2)) * height / 2.0;
        final int dw = font.width(distance);
        final int lx = Mth.clamp((int) Math.round(px) - dw / 2, 2, width - dw - 2);
        int ly = Mth.clamp((int) Math.round(py) + 8, 2, height - 10);
        if (hits(new int[] {lx - 2, ly - 2, lx + dw + 2, ly + 9}, barre))
        {
            ly = Math.min(ly, barre[1] - 15);
        }
        // Nor over the card or the central plate: just under them
        for (final int[] box : boites())
        {
            if (hits(new int[] {lx - 2, ly - 2, lx + dw + 2, ly + 9}, box))
            {
                ly = box[3] + 7;
            }
        }
        graphics.fill(lx - 2, ly - 2, lx + dw + 2, ly + 9, HALO);
        graphics.drawString(font, distance, lx, ly, Dessin.GOLD, false);
        fleches.add(new int[] {lx - 2, ly - 2, lx + dw + 2, ly + 9});
    }

    private static int[] label(final float cx, final float cy, final double cos, final double sin, final int dw, final int width, final int height)
    {
        final double arrowHalf = EDGE_ARROW / 2.0 + 2;
        final double clearX = arrowHalf + dw / 2.0 + 4;
        final double clearY = arrowHalf + 8.5;
        final double k = Math.min(Math.abs(cos) < 1e-4 ? Double.MAX_VALUE : clearX / Math.abs(cos), Math.abs(sin) < 1e-4 ? Double.MAX_VALUE : clearY / Math.abs(sin));
        final int lx = Mth.clamp((int) Math.round(cx - cos * k) - dw / 2, 2, width - dw - 2);
        final int ly = Mth.clamp((int) Math.round(cy - sin * k) - 4, 2, height - 10);
        return new int[] {lx - 2, ly - 2, lx + dw + 2, ly + 9};
    }

    /**
     * Where InterregneHud's key hints sit on the right edge ({@code left, top, right, bottom}).
     */
    private static int[] keyHintsBox(final Minecraft minecraft, final int width, final int height)
    {
        boolean skillTree = false;
        for (final KeyMapping mapping : minecraft.options.keyMappings)
        {
            if ("key.puffish_skills.open".equals(mapping.getName()))
            {
                skillTree = true;
                break;
            }
        }
        final int tabs = skillTree ? 2 : 1;
        final double guiScale = minecraft.getWindow().getGuiScale();
        final double scale = guiScale > 2 ? 1.95 / guiScale : 1;
        final double stack = (tabs * 20 + (tabs - 1) * 2) * scale;
        final int left = (int) Math.floor(width - (4 + 52 + 5 + 1 + 16 + 2) * scale);
        final int top = (int) Math.floor(height / 2.0 - stack / 2 - scale);
        return new int[] {left, top, width, (int) Math.ceil(top + stack + 2 * scale)};
    }

    /**
     * The vanilla hotbar with the hearts, armour and food rows above it ({@code left, top, right, bottom}).
     */
    private static int[] barreBox(final int width, final int height)
    {
        return new int[] {width / 2 - 91, height - 50, width / 2 + 91, height};
    }

    private static int[] arrowBox(final float cx, final float cy)
    {
        final int r = EDGE_ARROW / 2 + 4;
        return new int[] {Math.round(cx) - r, Math.round(cy) - r, Math.round(cx) + r, Math.round(cy) + r};
    }

    private static boolean hits(final int[] a, final int[] box)
    {
        return a[0] < box[2] + 4 && box[0] - 4 < a[2] && a[1] < box[3] + 4 && box[1] - 4 < a[3];
    }

    // --- Wiring ---

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Calque
    {
        private Calque()
        {
        }

        @SubscribeEvent
        public static void onRegisterLayers(final RegisterGuiLayersEvent event)
        {
            event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tuto_carte"), CarteHud::render);
            event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tuto_geste"), GesteHud::render);
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Ouvertures
    {
        private Ouvertures()
        {
        }

        /**
         * The end card is read once the player opens his town hall.
         */
        @SubscribeEvent
        public static void onOpening(final ScreenEvent.Opening event)
        {
            final var suivi = ClientTutorial.actif() ? ClientTutorial.suivi() : null;
            if (event.getNewScreen() instanceof ColonyHubScreen && suivi != null && suivi.id().equals(fr.kodistan.interregne.tutorial.Parcours.FIN))
            {
                // The card sent him here (« hôtel de ville › Tutoriel »): this hub frames its Tutoriel tool (hesitation 6)
                finIci = new java.lang.ref.WeakReference<>(event.getNewScreen());
                ClientTutorial.finLue();
            }
        }
    }

    private static java.lang.ref.WeakReference<net.minecraft.client.gui.screens.Screen> finIci = new java.lang.ref.WeakReference<>(null);

    /**
     * Whether this hub was opened while the end card « Et maintenant ? » showed.
     */
    public static boolean finIci(@Nullable final net.minecraft.client.gui.screens.Screen screen)
    {
        return screen != null && finIci.get() == screen;
    }
}
