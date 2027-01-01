package fr.kodistan.interregne.client.tutorial;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.commerce.MapKey;
import fr.kodistan.interregne.client.hut.DiplomacyKey;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.CrateRows;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.touches.Touches;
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
    /** The world arrow on the screen, when it is the one drawn. */
    @Nullable
    private static int[] flecheMonde;
    /** The HUD hides a part of the world arrow: the small arrow stands for it, and it is not drawn ({@link WorldArrows}). */
    private static boolean remplacee;
    private static boolean dejaRemplacee;
    /** The side of the box its replacement stands on, -1 without any: it stays there while it can, or it jumped at every step (cv7). */
    private static int coteBoite = -1;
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
        final Parcours.Tache tache = GesteHud.tache();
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

    /** The followed upgrade is paid and its site rises: the town hall's, or any other building's once that is the task. */
    static boolean chantierNiveau2()
    {
        final Parcours.Tache tache = ClientTutorial.tache();
        if (tache != null && Parcours.ameliorer(tache))
        {
            final com.minecolonies.api.colony.IColonyView ville = ClientTutorial.colony();
            return ville != null && ville.getBuildings().stream().anyMatch(b -> b.getBuildingLevel() >= 1 && b.isBuilding() && b.getBuildingType() != null
                                                                                    && !b.getBuildingType().getRegistryName().getPath().equals("townhall"));
        }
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

    /** The boxes of the arrow, in the world or on the HUD, and of its label at this frame. */
    public static List<int[]> fleches()
    {
        final List<int[]> out = new ArrayList<>(fleches);
        if (flecheMonde != null)
        {
            out.add(flecheMonde);
        }
        return out;
    }

    static boolean remplaceLaFlecheDuMonde()
    {
        return remplacee;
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
        flecheMonde = null;
        dejaRemplacee = remplacee;
        if (!remplacee)
        {
            coteBoite = -1;
        }
        remplacee = false;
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
            SUITE.retenir(Util.getMillis());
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
        final java.util.Set<String> pauses = Explication.attendues();
        if (!ClientTutorial.vu(Visite.ID) && !fr.kodistan.interregne.client.dev.TutoShots.enCours() && !Explication.tropTot(Visite.ID, now)
              && InterregneHud.zone(InterregneHud.Compteur.OR) != null)
        {
            pauses.add(Parcours.OR);
        }
        if (Bandeaux.occupe() || Bandeaux.autreVisible())
        {
            SUITE.retenir(now);
        }
        final ConsigneSuite.Vue vue = figee != null ? new ConsigneSuite.Vue(null, figee, figeeA, List.of())
                                        : SUITE.image(now, consigne, libre, pauses);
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
            final List<int[]> occupees = ZonesReservees.occupees(minecraft, width, height);
            final List<int[]> obstacles = ZonesReservees.toutes(minecraft, width, height);
            // What he aims at: neither the arrow nor its label over the crosshair
            obstacles.add(new int[] {width / 2 - 4, height / 2 - 4, width / 2 + 4, height / 2 + 4});
            final String type = GesteHud.cibleType();
            final String sortie = libelleSortie(cible);
            // Along the war road the arrow shows the next steps, its label the town or the gate at the end
            final BlockPos but = repere != null ? cible : ClientTutorial.but(cible);
            final int distance = WorldArrows.distance(but);
            final boolean porte = repere == null && !but.equals(ClientTutorial.cibleMonde());
            final String libelle = porte ? nomEtBlocs("Porte", distance) : repere != null ? nomEtBlocs(ClientTutorial.repereNom(), WorldArrows.distance(cible))
              : sortie != null ? sortie : type == null ? blocs(WorldArrows.distance(cible))
                : nomEtBlocs(Cartes.RIVALE.equals(type) ? ClientTutorial.nomRivale() : fr.kodistan.interregne.client.tutorial.conseils.Monde.titre(type), distance);
            // Somebody whose own name floats over his head: close by, the distance is enough, and his name stays readable
            final BlockPos tete = cible.equals(PremierChevalClient.cible()) || ClientTutorial.estMessager(cible) ? cible : null;
            final boolean nomme = tete != null && distance < 32;
            final String court = nomme && distance > 0 ? blocs(distance) : libelle;
            boolean enVue = false;
            if (nomme)
            {
                final double[] nom = WorldArrows.ecran(new Vec3(tete.getX() + 0.5, tete.getY() + 1.35, tete.getZ() + 0.5));
                if (nom != null)
                {
                    obstacles.add(new int[] {(int) (nom[0] * width) - 40, (int) (nom[1] * height) - 6, (int) (nom[0] * width) + 40, (int) (nom[1] * height) + 6});
                }
                enVue = surEcran(WorldArrows.ecran(Vec3.atCenterOf(tete)));
            }
            // He is right there on screen: an arrow at its edge, for a tip just above it, was drawn over his face (G9)
            if (!enVue || surEcran(WorldArrows.ecran(WorldArrows.pointeDessinee(cible))))
            {
                edgeArrow(g, font, width, height, minecraft, WorldArrows.pointeDessinee(cible), WorldArrows.hauteurDessinee(cible) * height, libelle, court,
                  occupees, obstacles);
            }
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
        final Contexte base = new Contexte(ClientTutorial.etat(), ClientTutorial.suivi(), GesteHud.tache(), java.util.Set.of(), Map.of(), false,
          ClientTutorial.villeFondee(), ClientTutorial.etat().vus());
        final Minecraft minecraft = Minecraft.getInstance();
        final Map<String, String> plus = new HashMap<>();
        plus.put("peutAmeliorer", peutAmeliorer() ? "oui" : "non");
        // Stuck in the world (40 s without the wand nor progress) while a building is to go into: the wand is offered too
        plus.put("caleMonde", ClientTutorial.cibleMonde() != null && Secours.caleMonde(true, Secours.depuisMonde()) ? "oui" : "non");
        plus.put("seul", seul() ? "oui" : "non");
        plus.put(Cartes.SANS_CAISSE, GesteHud.sansCaisse() ? "oui" : "non");
        plus.put(Cartes.AUTRE_VILLE, ClientTutorial.autreVille(ClientTutorial.colony()) ? "oui" : "non");
        // Out of the town the wand stays closed: the card does not offer it
        plus.put("horsDeSaVille", GesteHud.horsDeSaVille() ? "oui" : "non");
        plus.put("chantierNiveau2", chantierNiveau2() ? "oui" : "non");
        if (!DiplomacyKey.MAPPING.isUnbound() && DiplomacyKey.ouvreIntendance(minecraft))
        {
            plus.put(Cartes.TOUCHE_INTENDANCE, DiplomacyKey.MAPPING.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT));
        }
        plus.put(Cartes.TOUCHE_DIPLOMATIE, Touches.nom(DiplomacyKey.MAPPING));
        plus.put(Cartes.TOUCHE_ARBRE, Touches.nom("key.puffish_skills.open"));
        if (MapKey.touche() != null)
        {
            plus.put(Cartes.TOUCHE_CARTE, MapKey.touche());
        }
        if (!ClientTutorial.villeFondee() && minecraft.player != null && minecraft.level != null)
        {
            final long attente = fr.kodistan.interregne.client.hut.membres.ClientMembres.attente();
            if (attente > 0)
            {
                plus.put(Cartes.ATTENTE, fr.kodistan.interregne.politics.membres.Regles.duree(attente));
            }
            final String vise = GesteHud.vise(minecraft, null);
            if (vise != null)
            {
                plus.put("vise", vise);
            }
            if (fr.kodistan.interregne.client.colony.ClientFondation.horsEmpire(minecraft.level, minecraft.player.getX(), minecraft.player.getZ()) > 0)
            {
                plus.put("horsEmpire", "oui");
            }
            plus.putAll(ClientTutorial.faitsFondation());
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
            final var joueur = net.minecraft.client.Minecraft.getInstance().player;
            final var refus = joueur == null ? null : fr.kodistan.interregne.client.colony.ClientFondation.refus(joueur.level(), joueur.getBlockX(), joueur.getBlockZ());
            return refus != null && refus.regle() == fr.kodistan.interregne.colony.FondationLimites.Regle.VILLE
                     ? ctx.avecFaits(Map.of(Cartes.TERRAIN, terrain, Cartes.VOISINE, Integer.toString(refus.manque())))
                     : ctx.avecFaits(Map.of(Cartes.TERRAIN, terrain));
        }
        // The same test as the world arrow and the edge arrow: the card names the arrow only while one is drawn
        return ctx.avecFaits(Map.of(Cartes.ENFONCE, ClientTutorial.enfonce(cible) ? "oui" : "non", "cible", type, "distanceCible", Integer.toString(WorldArrows.distance(cible)), "fleche", WorldArrows.cachee(cible) ? "non" : "oui"));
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
            case Parcours.CARTE -> List.of("minecraft:filled_map");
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
            return nomEtBlocs("Marchand de chevaux", WorldArrows.distance(cible));
        }
        final int sortie = ClientTutorial.sortieCite();
        if (cible.equals(ClientTutorial.terrain()))
        {
            return nomEtBlocs("Terrain dégagé", WorldArrows.distance(cible));
        }
        if (sortie <= 0)
        {
            return null;
        }
        return ClientTutorial.dansLesMurs() ? nomEtBlocs("Pont-levis", WorldArrows.distance(cible)) : blocs(sortie);
    }

    private static boolean surEcran(@Nullable final double[] ecran)
    {
        return ecran != null && ecran[0] > 0.02 && ecran[0] < 0.98 && ecran[1] > 0.02 && ecran[1] < 0.98;
    }

    private static String blocs(final int blocs)
    {
        return ArrowAim.blocs(blocs);
    }

    private static String nomEtBlocs(final String nom, final int blocs)
    {
        return ArrowAim.nomEtBlocs(nom, blocs);
    }

    /**
     * The arrow on the screen's edge when the world arrow is off screen; on screen, its label under its tip
     * (« Académie · 50 blocs »: naif-4, 104-109, the arrow seemed to point at the warehouse in front of the academy), or a
     * small arrow beside the box of the HUD that hides it.
     */
    private static void edgeArrow(final GuiGraphics graphics, final Font font, final int width, final int height, final Minecraft minecraft, final Vec3 target,
      final double haut, final String distance, final String court, final List<int[]> occupees, final List<int[]> obstacles)
    {
        final double[] ecran = WorldArrows.ecran(target);
        if (surEcran(ecran))
        {
            final double px = ecran[0] * width;
            final double py = ecran[1] * height;
            double pied = py;
            // Under the card or a banner, the world arrow does not show: another points at it. Over the bottom of the screen
            // its body stands clear: a second one, sideways, said « turn right » of a goal straight ahead (G9)
            for (final int[] box : occupees)
            {
                if (box[3] >= height - 60 || !PlaceFleche.couverte(px, py, haut, box, dejaRemplacee))
                {
                    continue;
                }
                if (py < box[3])
                {
                    remplacee = versLaBoite(graphics, font, width, height, px, py, box, distance, obstacles) || aCote(graphics, font, width, height, px, py, distance, obstacles);
                    return;
                }
                // Its lower part comes out below: the arrow whole, under the box, in its place
                final float cy = box[3] + PlaceFleche.FLECHE / 2f + 9;
                if (PlaceFleche.libre(PlaceFleche.boite((float) px, cy), obstacles))
                {
                    pointe(graphics, (float) px, cy, Math.PI / 2);
                    obstacles.add(PlaceFleche.boite((float) px, cy));
                    remplacee = true;
                    pied = cy + PlaceFleche.FLECHE / 2f;
                }
                else if (aCote(graphics, font, width, height, px, py, distance, obstacles))
                {
                    remplacee = true;
                    return;
                }
                break;
            }
            if (!remplacee)
            {
                // Its head is 1.8 blocks wide for 3 tall
                flecheMonde = new int[] {(int) (px - haut * 0.3), (int) (py - haut), (int) (px + haut * 0.3), (int) py};
                // Its label beside it when not under it, never across it
                obstacles.add(flecheMonde);
            }
            final int[] label = PlaceFleche.sous(px, pied, font.width(court), width, height, obstacles);
            if (label != null)
            {
                etiquette(graphics, font, label, court);
            }
            return;
        }
        final Camera camera = minecraft.gameRenderer.getMainCamera();
        final Vec3 d = target.subtract(camera.getPosition());
        final double horizontal = Math.sqrt(d.x * d.x + d.z * d.z);
        final float dyaw = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) - camera.getYRot());
        final float dpitch = (float) -Math.toDegrees(Math.atan2(d.y, horizontal)) - camera.getXRot();
        final double sx = Math.abs(dyaw) > 90 ? Math.signum(dyaw) : Math.sin(Math.toRadians(dyaw));
        final double sy = Math.abs(dyaw) > 90 ? 0 : Mth.clamp(dpitch / 90.0, -1, 1);
        final double angle = Math.atan2(sy, sx == 0 && sy == 0 ? 1 : sx);
        final double cos = Math.cos(angle);
        final double sin = Math.sin(angle);
        final double halfW = width / 2.0 - PlaceFleche.MARGE;
        final double halfH = height / 2.0 - PlaceFleche.MARGE;
        final double t = Math.min(Math.abs(cos) < 1e-4 ? Double.MAX_VALUE : halfW / Math.abs(cos), Math.abs(sin) < 1e-4 ? Double.MAX_VALUE : halfH / Math.abs(sin));
        final float bordX = (float) (width / 2.0 + cos * t);
        final float bordY = (float) (height / 2.0 + sin * t);
        final float[] place = PlaceFleche.fleche(bordX, bordY, cos, sin, font.width(distance), width, height, obstacles);
        // Pushed away from the edge, it kept the direction it had there: just over the card, « up, left » of a goal on its right
        if (ecran != null && (place[0] != bordX || place[1] != bordY) && aCote(graphics, font, width, height, ecran[0] * width, ecran[1] * height, distance, obstacles))
        {
            return;
        }
        petiteFleche(graphics, font, width, height, place[0], place[1], angle, distance);
    }

    /** No room right beside the box (the bars, the card and the town's sign together): the nearest free place, or only its label showed. */
    private static boolean aCote(final GuiGraphics graphics, final Font font, final int width, final int height, final double px, final double py,
      final String distance, final List<int[]> obstacles)
    {
        final double[] place = PlaceFleche.vers(px, py, font.width(distance), width, height, obstacles);
        if (place != null)
        {
            petiteFleche(graphics, font, width, height, (float) place[0], (float) place[1], place[2], distance);
        }
        return place != null;
    }

    /** The world arrow is under this box of the HUD: a small arrow outside it, on the side nearest to it, points at it. */
    private static boolean versLaBoite(final GuiGraphics graphics, final Font font, final int width, final int height, final double px, final double py, final int[] box,
      final String distance, final List<int[]> obstacles)
    {
        final float half = PlaceFleche.FLECHE / 2f + 9;
        // Each side: its distance to the point, the arrow's centre, its angle (pointing back into the box)
        final double[][] sides = {
          {box[2] - px, box[2] + half, py, Math.PI},
          {px - box[0], box[0] - half, py, 0},
          {box[3] - py, px, box[3] + half, -Math.PI / 2},
          {py - box[1], px, box[1] - half, Math.PI / 2}};
        int best = -1;
        for (int i = 0; i < sides.length; i++)
        {
            final double[] side = sides[i];
            final float cx = (float) side[1];
            final float cy = (float) side[2];
            final boolean fits = cx >= PlaceFleche.MARGE / 2f && cx <= width - PlaceFleche.MARGE / 2f && cy >= PlaceFleche.MARGE / 2f && cy <= height - PlaceFleche.MARGE / 2f;
            // Out of this box is not into the next one: under the action bar line, « 281 blocs » was written on the hotbar
            if (fits && !PlaceFleche.barre(cx, cy, PlaceFleche.texte(cx, cy, Math.cos(side[3]), Math.sin(side[3]), font.width(distance), width, height)) && (best < 0 || rang(i, side) < rang(best, sides[best])) && PlaceFleche.libre(PlaceFleche.boite(cx, cy), obstacles)
                  && PlaceFleche.libre(PlaceFleche.texte(cx, cy, Math.cos(side[3]), Math.sin(side[3]), font.width(distance), width, height), obstacles))
            {
                best = i;
            }
        }
        coteBoite = best;
        if (best >= 0)
        {
            petiteFleche(graphics, font, width, height, (float) sides[best][1], (float) sides[best][2], sides[best][3], distance);
        }
        return best >= 0;
    }

    /** The side it was on, then under the box (« to the left » of a goal straight ahead reads as « turn »), then the nearest. */
    private static double rang(final int cote, final double[] side)
    {
        return cote == coteBoite ? -2000 : cote == 2 ? -1000 : side[0];
    }

    private static void petiteFleche(final GuiGraphics graphics, final Font font, final int width, final int height, final float cx, final float cy, final double angle,
      final String distance)
    {
        pointe(graphics, cx, cy, angle);
        etiquette(graphics, font, PlaceFleche.texte(cx, cy, Math.cos(angle), Math.sin(angle), font.width(distance), width, height), distance);
    }

    private static void pointe(final GuiGraphics graphics, final float cx, final float cy, final double angle)
    {
        final double cos = Math.cos(angle);
        final double sin = Math.sin(angle);
        final float bounce = 2 * (0.5f + 0.5f * Mth.sin(Util.getMillis() / 160f));
        Dessin.fleche(graphics, cx + (float) cos * bounce, cy + (float) sin * bounce, PlaceFleche.FLECHE + 4, (float) angle, HALO, HALO);
        Dessin.fleche(graphics, cx + (float) cos * bounce, cy + (float) sin * bounce, PlaceFleche.FLECHE, (float) angle, Dessin.GOLD, Dessin.GOLD_EDGE);
        fleches.add(PlaceFleche.boite(cx, cy));
    }

    private static void etiquette(final GuiGraphics graphics, final Font font, final int[] label, final String distance)
    {
        graphics.fill(label[0], label[1], label[2], label[3], HALO);
        graphics.drawString(font, distance, label[0] + 2, label[1] + 2, Dessin.GOLD, false);
        fleches.add(label);
    }

    private static boolean hits(final int[] a, final int[] box)
    {
        return PlaceFleche.touche(a, box);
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
