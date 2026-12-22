package fr.kodistan.interregne.client.tutorial;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.CrateRows;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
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
 * The card on the HUD (conception tuto-refonte 3.1): the big goal and the followed objective with its tasks, in the top
 * left corner, only when no screen is open. Its words come from {@link Cartes} (pure); here they are drawn, with small motions: the
 * card drops in when the followed objective changes, a tick lands on what was just done, a counter climbs.
 * <p>
 * Also the arrow on the screen's edge when the building to go into is out of sight (the gold arrow in the world shows it
 * once in sight). The end card « Et maintenant ? » stays until the player opens his town hall, or 3 min.
 */
public final class CarteHud
{
    private static final int PAD   = 6;
    private static final int LINE  = 10;
    private static final int MAX_W = 150;
    private static final int MIN_W = 96;
    private static final long GLISSE_MS = 260;
    private static final long COMPTE_MS = 450;
    private static final long FIN_MS = 3 * 60_000;
    private static final int EDGE_ARROW = 22;
    private static final int EDGE_MARGIN = 22;
    private static final int HALO = 0xB0000000;

    /** When each line turned done, for its tick's landing. */
    private static final Map<String, Long> faitA = new HashMap<>();
    private static final Map<String, Carte.Marque> marques = new HashMap<>();
    /** Counters climbing: the value shown before and when it changed. */
    private static final Map<String, int[]> comptes = new HashMap<>();
    private static final Map<String, Long> compteA = new HashMap<>();
    @Nullable
    private static String suiviAffiche;
    private static long suiviDepuis;
    private static long finDepuis;

    private CarteHud()
    {
    }

    /** The card's box last drawn, {x0, y0, x1, y1}. */
    @Nullable
    private static int[] derniere;

    static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.screen != null || !ClientTutorial.actif())
        {
            return;
        }
        Secours.monde(ClientTutorial.etat());
        final Font font = minecraft.font;
        final int width = g.guiWidth();
        final int height = g.guiHeight();
        final Contexte ctx = contexte();
        // A banner announces the step done: the card steps down under it while they would overlap, instead of leaving the
        // screen for seconds (tuto-refonte, hesitation 4); it only steps aside when there is no room left below
        final int[] bandeau = Bandeaux.boitePetit();
        // The level-up's banner and its points plate run under the card's right edge (integ-2): no box known, the card waits
        final boolean cache = Bandeaux.autreVisible();
        final int sous = sous(width, bandeau, Bandeaux.boiteGrand(), LimiteHud.boite());
        final Carte carte = cache ? null : Cartes.carte(ctx, CarteHud::categorie);
        int[] box = null;
        if (carte != null)
        {
            box = dessiner(g, font, width, height, carte, ctx, sous);
            if (box != null)
            {
                derniere = box;
                fin(carte);
            }
        }
        final BlockPos cible = ClientTutorial.cibleMonde();
        // Against its wall, or its gesture on screen: no edge arrow either (verif-t3, 010: « 1 bloc » beside « Ouvrir l'hôtel de ville »)
        if (cible != null && !WorldArrows.cachee(cible))
        {
            final List<int[]> obstacles = new ArrayList<>();
            if (box != null)
            {
                obstacles.add(box);
            }
            obstacles.add(keyHintsBox(minecraft, width, height));
            // Never on the hearts, the food or the hotbar (naif-5b, 033, 105, 114)
            obstacles.add(barreBox(width, height));
            // Nor on the action bar line, where the city's games write their timer and score (j2-capitale, 102-115)
            obstacles.add(new int[] {width / 2 - 160, height - 82, width / 2 + 160, height - 54});
            // Never under a banner (T10)
            if (bandeau != null)
            {
                obstacles.add(bandeau);
            }
            final int[] grand = Bandeaux.boiteGrand();
            if (grand != null)
            {
                obstacles.add(grand);
            }
            if (LimiteHud.boite() != null)
            {
                obstacles.add(LimiteHud.boite());
            }
            final String type = GesteHud.cibleType();
            final String sortie = libelleSortie(cible);
            final String libelle = sortie != null ? sortie
              : (type == null ? "" : fr.kodistan.interregne.client.tutorial.conseils.Monde.titre(type) + " · ") + blocs(WorldArrows.distance(cible));
            edgeArrow(g, font, width, height, minecraft, WorldArrows.pointe(cible), libelle, !WorldArrows.cachee(cible), obstacles);
        }
    }

    /**
     * The lowest edge of a banner that would cover the card's column (+4), 0 when none does.
     */
    private static int sous(final int width, final int[]... boites)
    {
        final int right = 4 + largeur(width) + 4;
        int sous = 0;
        for (final int[] b : boites)
        {
            if (b != null && b[0] < right)
            {
                sous = Math.max(sous, b[3] + 4);
            }
        }
        return sous;
    }

    private static int largeur(final int width)
    {
        return Math.min(width - 8, Math.max(MIN_W, Math.min(MAX_W, width / 3)));
    }

    /**
     * The card's context: the pure state, and whether the town hall's level 2 can be bought now (crates in the warehouse
     * or carried, and the Couronnes) for « Tu as tout ! ».
     */
    static Contexte contexte()
    {
        final Contexte base = new Contexte(ClientTutorial.etat(), ClientTutorial.suivi(), ClientTutorial.tache(), java.util.Set.of(), Map.of(), false,
          ClientTutorial.villeFondee(), ClientTutorial.etat().vus());
        final Map<String, String> plus = new HashMap<>();
        plus.put("peutAmeliorer", peutAmeliorer() ? "oui" : "non");
        // Stuck in the world (40 s without the wand nor progress) while a building is to go into: the wand is offered too
        plus.put("caleMonde", ClientTutorial.cibleMonde() != null && Secours.caleMonde(true, Secours.depuisMonde()) ? "oui" : "non");
        plus.put("seul", seul() ? "oui" : "non");
        if (fr.kodistan.interregne.client.rpg.classes.ClientClasses.connu())
        {
            plus.put("classe", fr.kodistan.interregne.client.rpg.classes.ClientClasses.recue() != null ? "oui" : "non");
        }
        final Contexte ctx = base.avecFaits(plus);
        final String type = GesteHud.cibleType();
        final BlockPos cible = ClientTutorial.cibleMonde();
        final Map<String, String> cheval = PremierChevalClient.faits();
        if (!cheval.isEmpty())
        {
            final Map<String, String> faits = new HashMap<>(cheval);
            faits.put("fleche", cible != null && !WorldArrows.cachee(cible) ? "oui" : "non");
            return ctx.avecFaits(faits);
        }
        final int sortie = ClientTutorial.sortieCite();
        if (sortie > 0)
        {
            return ctx.avecFaits(Map.of(Cartes.SORTIE, Integer.toString(sortie), "dansLesMurs", ClientTutorial.dansLesMurs() ? "oui" : "non",
              "fleche", cible != null && !WorldArrows.cachee(cible) ? "oui" : "non"));
        }
        if (type == null || cible == null)
        {
            return ctx;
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

    private static void fin(final Carte carte)
    {
        if (!carte.fin())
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

    // --- Drawing ---

    private record Rang(List<FormattedCharSequence> lignes, int couleur, @Nullable Carte.Ligne ligne, int retrait, boolean icone)
    {
    }

    /**
     * Draws the card on the left edge and returns its box ({@code left, top, right, bottom}); null when, pushed under a
     * banner ({@code sous}), it would run into the hotbar.
     */
    @Nullable
    static int[] dessiner(final GuiGraphics g, final Font font, final int width, final int height, final Carte carte, final Contexte ctx, final int sous)
    {
        final long now = Util.getMillis();
        final String id = ctx.suivi() == null ? "" : ctx.suivi().id();
        if (!id.equals(suiviAffiche))
        {
            suiviAffiche = id;
            suiviDepuis = now;
        }
        final int cw = largeur(width);
        final int inner = cw - 2 * PAD;
        final List<Rang> rangs = new ArrayList<>();
        if (carte.but() != null)
        {
            // The objectives done fold into the header: « Passe ta ville au niveau 2  2 / 4 »
            final int avanceW = carte.avance() == null ? 0 : font.width(carte.avance()) + 6;
            rangs.add(new Rang(font.split(Component.literal(Dessin.insecables(carte.but())).withStyle(ChatFormatting.BOLD), inner - avanceW), Palette.AMBER_TEXT, null, 0, false));
        }
        for (final Carte.Ligne l : carte.lignes())
        {
            if (carte.fin())
            {
                rangs.add(new Rang(font.split(Component.literal(Dessin.insecables(l.texte())), inner - 9), Palette.INK, l, 9, false));
                continue;
            }
            final String text = l.texte() + (l.compte() != null && l.marque() != Carte.Marque.SUIVI ? "  " + l.compte() : "");
            final Component c = l.marque() == Carte.Marque.SUIVI ? Component.literal(text).withStyle(ChatFormatting.BOLD) : Component.literal(text);
            rangs.add(new Rang(font.split(c, inner - 10), l.marque() == Carte.Marque.FAIT ? Palette.MUTED : Palette.INK, l, 10, false));
            if (l.marque() == Carte.Marque.SUIVI && carte.detail() != null)
            {
                detail(rangs, font, inner, carte.detail(), ctx, false);
            }
        }
        final boolean liste = !carte.lignes().isEmpty() && !carte.fin();
        if (carte.detail() != null && (!liste || carte.lignes().stream().noneMatch(l -> l.marque() == Carte.Marque.SUIVI)))
        {
            // The goal followed itself (« Passe ta ville au niveau 2 ») already heads the card: once (naif-4, 083)
            detail(rangs, font, inner, carte.detail(), ctx, !carte.detail().titre().equals(carte.but()));
        }
        if (carte.note() != null)
        {
            rangs.add(new Rang(font.split(Component.literal(Dessin.insecables(carte.note())), inner), Palette.MUTED, null, 0, false));
        }
        int ch = hauteur(rangs);
        // Anchored top left, above the chat, never cut by the screen's edge: a change of objective rises it in from a few
        // pixels lower instead of sliding it in from the left (tour 1, T4: caught half outside the screen)
        final float glisse = Dessin.doux((now - suiviDepuis) / (float) GLISSE_MS);
        final int x = 4;
        // Never under a site's bar at the top centre (naif-3, 156): below the bars when its right edge would reach them
        final boolean barres = x + cw >= width / 2 - 100 && Bandeaux.haut(Minecraft.getInstance()) > 6;
        final int y = Math.max(sous, (barres ? Bandeaux.haut(Minecraft.getInstance()) + 2 : 4)) + Math.round((1 - glisse) * 6);
        // Never over the hearts and the hotbar: the objectives to come leave first, from the last one
        while (x + cw > width / 2 - 91 && y + ch > height - 40)
        {
            int dernier = rangs.size() - 1;
            while (dernier >= 0 && !(rangs.get(dernier).retrait() == 10 && rangs.get(dernier).ligne() != null
              && rangs.get(dernier).ligne().marque() != Carte.Marque.SUIVI))
            {
                dernier--;
            }
            if (dernier < 0)
            {
                break;
            }
            rangs.remove(dernier);
            ch = hauteur(rangs);
        }
        if (sous > 0 && y + ch > height - 52)
        {
            return null;
        }
        Dessin.parchemin(g, x, y, x + cw, y + ch, false);
        g.fill(x + 3, y + 2, x + cw - 3, y + 3, Dessin.alpha(Dessin.GOLD_DARK, 0.55f));
        if (carte.but() != null && carte.avance() != null)
        {
            g.drawString(font, carte.avance(), x + cw - PAD - font.width(carte.avance()), y + PAD - 1, Palette.MUTED, false);
        }
        int ly = y + PAD - 1;
        for (final Rang r : rangs)
        {
            if (r.ligne() != null)
            {
                marque(g, x + PAD, ly, r.ligne(), r.retrait() >= 20, carte.fin(), now);
            }
            int rx = x + PAD + r.retrait();
            if (r.icone() && carte.detail() != null && carte.detail().icone() != null)
            {
                icone(g, carte.detail().icone(), rx, ly - 1);
                rx += 11;
            }
            for (final FormattedCharSequence line : r.lignes())
            {
                g.drawString(font, line, rx, ly, r.couleur(), false);
                ly += LINE;
            }
            ly += 2;
        }
        return new int[] {x, y, x + cw, y + ch};
    }

    private static int hauteur(final List<Rang> rangs)
    {
        return 2 * PAD - 4 + rangs.stream().mapToInt(r -> r.lignes().size() * LINE + 2).sum();
    }

    /**
     * The followed objective unfolded: its title when there is no list, its reason, its tasks with a climbing counter,
     * where to do it.
     */
    private static void detail(final List<Rang> rangs, final Font font, final int inner, final Carte.Detail d, final Contexte ctx, final boolean titre)
    {
        if (titre)
        {
            rangs.add(new Rang(font.split(Component.literal(Dessin.insecables(d.titre())).withStyle(ChatFormatting.BOLD), inner), Palette.INK, null, 0, false));
        }
        if (d.raison() != null)
        {
            rangs.add(new Rang(font.split(Component.literal(Dessin.insecables(d.raison())), inner - 10), Palette.MUTED, null, 10, false));
        }
        final boolean plusieurs = d.taches().size() > 1;
        for (final Carte.Ligne t : d.taches())
        {
            if (!plusieurs && t.marque() == Carte.Marque.FAIT)
            {
                continue;
            }
            final String compte = t.compte() == null ? "" : "  " + compte(t);
            final String text = t.texte() + compte;
            rangs.add(new Rang(font.split(Component.literal(Dessin.insecables(text)), inner - 20), t.marque() == Carte.Marque.FAIT ? Palette.MUTED : Palette.INK, t, 20, false));
        }
        if (d.ou() != null)
        {
            final boolean icone = d.icone() != null;
            rangs.add(new Rang(font.split(Component.literal(Dessin.insecables(d.ou())), inner - 10 - (icone ? 11 : 0)), Palette.AMBER_TEXT, null, 10, icone));
        }
    }

    /**
     * « 2/5 », climbing from the value shown before over {@link #COMPTE_MS}.
     */
    private static String compte(final Carte.Ligne t)
    {
        final String[] parts = t.compte().split("/");
        try
        {
            final int value = Integer.parseInt(parts[0]);
            final long now = Util.getMillis();
            final int[] before = comptes.get(t.id());
            if (before == null)
            {
                comptes.put(t.id(), new int[] {value, value});
                compteA.put(t.id(), 0L);
                return t.compte();
            }
            if (before[1] != value)
            {
                before[0] = before[1];
                before[1] = value;
                compteA.put(t.id(), now);
            }
            final float k = Dessin.doux((now - compteA.getOrDefault(t.id(), 0L)) / (float) COMPTE_MS);
            return Math.round(before[0] + (before[1] - before[0]) * k) + "/" + parts[1];
        }
        catch (final RuntimeException e)
        {
            return t.compte();
        }
    }

    private static void marque(final GuiGraphics g, final int x, final int y, final Carte.Ligne l, final boolean tache, final boolean fin, final long now)
    {
        // A task may share its objective's id (« binome »): told apart by the row's indent, not by the id
        final String cle = tache ? "tache:" + l.id() : l.id();
        final Carte.Marque before = marques.put(cle, l.marque());
        if (l.marque() == Carte.Marque.FAIT && before != null && before != Carte.Marque.FAIT)
        {
            faitA.put(cle, now);
        }
        if (fin)
        {
            g.fill(x + 2, y + 3, x + 5, y + 6, Dessin.GOLD_DARK);
            return;
        }
        // The detail's tasks are indented: their mark sits at 10
        final int mx = x + (tache ? 10 : 0);
        switch (l.marque())
        {
            case FAIT ->
            {
                final Long at = faitA.get(cle);
                final float land = at == null ? 1 : Dessin.doux(Math.min(1f, (now - at) / 350f));
                Dessin.coche(g, mx + 3.5f, y + 3.5f, 1.8f - 0.8f * land, Palette.GREEN);
            }
            case SUIVI ->
            {
                // A small gold triangle that breathes
                final int color = Dessin.mix(Dessin.GOLD_DARK, Dessin.GOLD, 0.5f + 0.5f * Mth.sin(now / 300f));
                for (int i = 0; i < 4; i++)
                {
                    g.fill(mx + 1 + i, y + i, mx + 2 + i, y + 7 - i, color);
                }
            }
            case A_FAIRE ->
            {
                g.fill(mx + 1, y + 1, mx + 6, y + 2, Palette.RULE);
                g.fill(mx + 1, y + 5, mx + 6, y + 6, Palette.RULE);
                g.fill(mx + 1, y + 1, mx + 2, y + 6, Palette.RULE);
                g.fill(mx + 5, y + 1, mx + 6, y + 6, Palette.RULE);
            }
        }
    }

    private static final java.util.Set<String> OBJECTIFS = java.util.Set.of(fr.kodistan.interregne.tutorial.Parcours.DIRIGER,
      fr.kodistan.interregne.tutorial.Parcours.STOCK, fr.kodistan.interregne.tutorial.Parcours.BINOME, fr.kodistan.interregne.tutorial.Parcours.LOGER,
      fr.kodistan.interregne.tutorial.Parcours.OR, fr.kodistan.interregne.tutorial.Parcours.NOURRIR, fr.kodistan.interregne.tutorial.Parcours.CAISSES,
      fr.kodistan.interregne.tutorial.Parcours.DOLEANCES, fr.kodistan.interregne.tutorial.Parcours.GARNISON, fr.kodistan.interregne.tutorial.Parcours.CHEMINS, fr.kodistan.interregne.tutorial.Parcours.MURAILLES,
      fr.kodistan.interregne.tutorial.Parcours.DECORATION);

    private static void icone(final GuiGraphics g, final String need, final int x, final int y)
    {
        try
        {
            final CatalogueIndex.Need n = CatalogueIndex.Need.valueOf(need);
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(10 / 16f, 10 / 16f, 1);
            g.renderItem(n.icon(), 0, 0);
            g.pose().popPose();
        }
        catch (final IllegalArgumentException e)
        {
            // Unknown category: no icon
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
                if (fits && (best == null || side[0] < best[0]))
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
            return true;
        }
        return false;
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
        graphics.fill(lx - 2, ly - 2, lx + dw + 2, ly + 9, HALO);
        graphics.drawString(font, distance, lx, ly, Dessin.GOLD, false);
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
