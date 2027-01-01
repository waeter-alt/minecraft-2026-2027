package fr.kodistan.interregne.client.arena.reapparition;

import fr.kodistan.interregne.arena.SalleDepart;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.tutorial.WorldArrows;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What the respawn screen draws over the film, and where the mouse can click on it. */
public final class EcranMort
{
    private static final int BLANC = 0xFFFFFF;
    private static final int ROUGE = 0xFF5A48;
    private static final int OR = 0xFFC940;
    private static final int ENCRE = 0x1A120A;
    private static final int FOND = 0xE00C0907;
    private static final int COTE_LOSANGE = 19;
    /** Between a mark and the edge of the window. */
    private static final int MARGE = 22;
    private static final int RAYON_CLIC = 34;

    /** Under the mouse: a room of the list, or one of the two keys. */
    public static final int RIEN = -1;
    public static final int GAUCHE = -2;
    public static final int DROITE = -3;

    private record Marque(double x, double y, double rayon, int salle)
    {
    }

    private record Cadre(double x0, double y0, double x1, double y1, int cle)
    {
    }

    private final FilmReapparition film;
    private final List<Marque> salles = new ArrayList<>();
    private final List<Cadre> cadres = new ArrayList<>();

    public EcranMort(final FilmReapparition film)
    {
        this.film = film;
    }

    /** Real pixels. */
    public int sous(final double x, final double y)
    {
        for (final Cadre cadre : cadres)
        {
            if (x >= cadre.x0() && x < cadre.x1() && y >= cadre.y0() && y < cadre.y1())
            {
                return cadre.cle();
            }
        }
        int proche = RIEN;
        double mieux = Double.MAX_VALUE;
        for (final Marque marque : salles)
        {
            final double distance = Math.hypot(x - marque.x(), y - marque.y());
            if (distance < marque.rayon() && distance < mieux)
            {
                mieux = distance;
                proche = marque.salle();
            }
        }
        return proche;
    }

    public void dessiner(final GuiGraphics graphics, final Font font, final double sourisX, final double sourisY)
    {
        final Pinceau p = new Pinceau(graphics, font);
        salles.clear();
        cadres.clear();
        if (film.plan() == null)
        {
            // No film behind: the player still waits at the death view point
            p.rect(0, 0, p.largeur, p.hauteur, 0x99000000);
        }
        elimine(p);
        p.alpha = film.interfaceVisible();
        if (p.alpha > 0.01)
        {
            choix(p, sourisX, sourisY);
        }
        p.alpha = film.noir();
        if (p.alpha > 0.003)
        {
            p.rect(0, 0, p.largeur, p.hauteur, 0xFF080503);
        }
        p.fin();
    }

    private void elimine(final Pinceau p)
    {
        final double t = film.temps();
        final double reste = 1 - Trajet.lisse(Trajet.MORTE, Trajet.MORTE + 0.4, t);
        if (reste <= 0.003)
        {
            return;
        }
        final double entree = Trajet.lisse(0, 0.25, t);
        p.alpha = reste * entree;
        p.voile(0xBF5A0604);
        final String tueur = film.mort().killer();
        final double haut = p.hauteur * 116 / 720.0;
        final double bas = haut + (tueur.isEmpty() ? 108 : 150) * p.f;
        p.bande(p.largeur / 2.0, haut, bas, 740 * p.f, 0xC70A0705);
        final String titre = "Éliminé";
        final int normale = p.taille(9);
        // Falls into place from almost twice its size
        final int taille = Math.max(normale, (int) Math.round(normale * Trajet.mi(1.7, 1, entree)));
        final double milieu = haut + 54 * p.f;
        p.texte(titre, p.largeur / 2.0, milieu - taille * 3.5, taille, ROUGE);
        if (!tueur.isEmpty())
        {
            final String par = "par " + tueur;
            int petite = p.taille(4);
            while (petite > 1 && p.large(par, petite) > 560 * p.f)
            {
                petite--;
            }
            p.texte(par, p.largeur / 2.0, haut + 106 * p.f, petite, BLANC);
        }
    }

    private void choix(final Pinceau p, final double sourisX, final double sourisY)
    {
        final PlanArene plan = film.plan();
        final int couleur = plan == null ? BLANC : plan.salles().get(film.choisie()).couleur().rgb();
        final List<double[]> pris = new ArrayList<>();
        // The bottom first, for the marks to stay clear of it
        p.degrade(p.bas(500), p.bas(640), 0x00080604, 0xED080604);
        p.rect(0, p.bas(640), p.largeur, p.hauteur, 0xED080604);

        if (plan != null)
        {
            if (plan.cadrage().autresSalles())
            {
                for (int i = 0; i < plan.salles().size(); i++)
                {
                    placerSalle(p, plan, i, pris);
                }
            }
            objectif(p, plan, pris);
            final double[] mort = placer(p, film.mort().death().add(0, 2, 0), 0, pris, true);
            if (mort != null)
            {
                p.losange(mort[0], mort[1], COTE_LOSANGE * p.f, 4 * p.f, FOND, 0xFF000000 | BLANC);
                p.icone(Icone.CRANE, mort[0], mort[1], p.taille(2), 0xFF000000 | BLANC, false);
            }
            // Last, over the two marks that only inform
            final int vise = sous(sourisX, sourisY);
            for (final Marque marque : salles)
            {
                final int rgb = plan.salles().get(marque.salle()).couleur().rgb();
                final boolean survol = vise == marque.salle();
                p.losange(marque.x(), marque.y(), COTE_LOSANGE * p.f, 4 * p.f, survol ? 0xFF000000 | rgb : FOND, 0xFF000000 | rgb);
                p.icone(Icone.ICI, marque.x(), marque.y(), p.taille(2), 0xFF000000 | (survol ? ENCRE : rgb), false);
            }
            p.texte(plan.salles().get(film.choisie()).couleur().nom(), p.largeur / 2.0, p.bas(612), p.taille(5), couleur);
            touche(p, Minecraft.getInstance().options.keyLeft, GAUCHE, couleur, sourisX, sourisY);
            touche(p, Minecraft.getInstance().options.keyRight, DROITE, couleur, sourisX, sourisY);
        }
        minuteur(p, couleur);
    }

    private void placerSalle(final Pinceau p, final PlanArene plan, final int i, final List<double[]> pris)
    {
        if (i == film.choisie())
        {
            return;
        }
        final PlanArene.Salle salle = plan.salles().get(i);
        final SalleDepart choisie = plan.salles().get(film.choisie()).couleur();
        // The room across the arena is seen from higher: its mark under the flag, not over it
        final boolean enFace = Math.floorMod(salle.couleur().ordinal() - choisie.ordinal(), 4) == 2;
        final double toit = Minecraft.getInstance().level == null ? salle.mat().y : Toits.mat(Minecraft.getInstance().level, plan, i);
        final double[] at = placer(p, new Vec3(salle.mat().x, toit + (enFace ? -3 : 3.5), salle.mat().z), 0, pris, false);
        if (at != null)
        {
            salles.add(new Marque(at[0], at[1], RAYON_CLIC * p.f, i));
        }
    }

    private void objectif(final Pinceau p, final PlanArene plan, final List<double[]> pris)
    {
        String id = null;
        Vec3 pos = null;
        final ArenaGimmickPayload etat = GimmickHudLayer.state();
        final boolean su = etat != null && etat.arena().equals(plan.id());
        if (su && !etat.objectives().isEmpty())
        {
            id = etat.objectives().getFirst().id();
            pos = etat.objectives().getFirst().pos();
        }
        else if (!plan.objectifs().isEmpty() && (!su || plan.objectifs().getFirst().positions().size() == 1))
        {
            // Not out yet: where it will be, unless it could be anywhere
            final BlockPos premiere = plan.objectifs().getFirst().positions().getFirst();
            id = plan.objectifs().getFirst().id();
            pos = Vec3.atBottomCenterOf(premiere);
        }
        if (id == null)
        {
            return;
        }
        final Vec3 repere = switch (plan.id())
        {
            // On top of the dome: at the bottom of the lake it would fall on the chosen room
            case "abysses" -> new Vec3(pos.x, 118.5, pos.z);
            case "feu" -> pos.add(0, 9, 0);
            case "tenebres" -> pos.add(0, 2.5, 0);
            default -> pos.add(0, 4, 0);
        };
        final String nom = Component.translatable("interregne.arena.objective." + id).getString();
        final int taille = p.taille(2);
        final double demi = p.large(nom, taille) / 2.0;
        final double[] at = placer(p, repere, demi, pris, true);
        if (at == null)
        {
            return;
        }
        p.losange(at[0], at[1], COTE_LOSANGE * p.f, 4 * p.f, FOND, 0xFF000000 | OR);
        p.icone(Icone.de(id), at[0], at[1], taille, 0xFF000000 | OR, false);
        p.texte(nom, at[0], at[1] - (COTE_LOSANGE * 1.42 + 20) * p.f, taille, OR);
    }

    /**
     * Where a mark goes: on its point of the world, brought back into the window, off the timer and the bottom; one that
     * {@code cede} also steps off the marks already there.
     *
     * @param demiNom half the width of the name written over it, 0 without one
     */
    @Nullable
    private static double[] placer(final Pinceau p, final Vec3 point, final double demiNom, final List<double[]> pris, final boolean cede)
    {
        final double[] ecran = WorldArrows.ecran(point);
        if (ecran == null)
        {
            return null;
        }
        final double demi = (COTE_LOSANGE * 1.42 + 6) * p.f;
        final double cote = Math.max(demi, demiNom + 6 * p.f);
        final double bord = cote + MARGE * p.f;
        final double nom = demiNom > 0 ? 24 * p.f : 0;
        double x = ecran[0] * p.largeur;
        double y = ecran[1] * p.hauteur;
        for (int essai = 0; essai < 12; essai++)
        {
            x = Math.max(bord, Math.min(p.largeur - bord, x));
            final boolean sousMinuteur = Math.abs(x - p.largeur / 2.0) < 44 * p.f + cote;
            y = Math.max(demi + nom + (sousMinuteur ? 92 * p.f : 0), Math.min(p.bas(585) - demi, y));
            double[] gene = null;
            for (final double[] autre : cede ? pris : List.<double[]>of())
            {
                final double ecartX = demi + Math.max(autre[2], demiNom > 0 ? cote : demi);
                if (Math.abs(x - autre[0]) < ecartX && y + demi > autre[1] - demi - autre[3] && y - demi - nom < autre[1] + demi)
                {
                    gene = autre;
                    break;
                }
            }
            if (gene == null)
            {
                break;
            }
            // Down when there is room under it, sideways otherwise
            final double dessous = gene[1] + demi * 2 + nom + 1;
            if (dessous <= p.bas(585) - demi)
            {
                y = dessous;
            }
            else
            {
                x = gene[0] + (x < gene[0] ? -1 : 1) * (demi + Math.max(gene[2], cote) + 1);
            }
        }
        x = Math.max(bord, Math.min(p.largeur - bord, x));
        final double[] at = {x, y, demiNom > 0 ? cote : demi, nom};
        pris.add(at);
        return at;
    }

    private void touche(final Pinceau p, final KeyMapping touche, final int cle, final int couleur, final double sourisX, final double sourisY)
    {
        final boolean gauche = cle == GAUCHE;
        final String nom = touche.isUnbound() ? "" : touche.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
        int taille = p.taille(3);
        // The keys grow outwards, never over the name of the room; the arrow must stay in the window
        final double place = p.x(424) - 80 * p.f;
        while (taille > 1 && p.large(nom, taille) + 20 * p.f > place)
        {
            taille--;
        }
        final double large = Math.max(48 * p.f, p.large(nom, taille) + 20 * p.f);
        final double x0 = gauche ? p.x(424) - large : p.x(856);
        final double x1 = x0 + large;
        final double y0 = p.bas(608);
        final double y1 = p.bas(656);
        final double milieu = (y0 + y1) / 2;
        final double fleche = gauche ? x0 - 30 * p.f : x1 + 30 * p.f;
        final Cadre zone = new Cadre(gauche ? fleche - 30 * p.f : x0, y0 - 18 * p.f, gauche ? x1 : fleche + 30 * p.f, y1 + 18 * p.f, cle);
        cadres.add(zone);
        final boolean survol = sous(sourisX, sourisY) == cle;
        final double bord = Math.max(1, Math.round(3 * p.f));
        p.rect(x0, y0, x1, y1, 0xFF000000 | couleur);
        p.rect(Math.floor(x0) + bord, Math.floor(y0) + bord, Math.floor(x1) - bord, Math.floor(y1) - bord, 0xFF000000 | (survol ? couleur : 0x0C0907));
        if (nom.isEmpty())
        {
            // Unbound: the arrow of the keyboard always works
            p.icone(Icone.FLECHE, (x0 + x1) / 2, milieu, p.taille(2), 0xFF000000 | (survol ? ENCRE : BLANC), !gauche);
        }
        else
        {
            p.texte(nom, (x0 + x1) / 2, milieu - taille * 3.5, taille, survol ? ENCRE : BLANC);
        }
        p.icone(Icone.FLECHE, fleche, milieu, p.taille(4), 0xFF000000 | couleur, !gauche);
    }

    private void minuteur(final Pinceau p, final int couleur)
    {
        final double x = p.largeur / 2.0;
        final double y = 52 * p.f;
        p.disque(x, y, 37 * p.f, 0xD10A0705);
        p.couronne(x, y, 26.5 * p.f, 33.5 * p.f, 60, 0, 1, 0xFF3A3126, 0xFF3A3126);
        p.couronne(x, y, 26.5 * p.f, 33.5 * p.f, 60, 0, film.reste() / film.duree(), 0xFF000000 | couleur, 0xFF000000 | couleur);
        final int taille = p.taille(4);
        p.texte(String.valueOf(Math.max(1, (int) Math.ceil(film.reste()))), x, y - taille * 3.5, taille, BLANC);
    }
}
