package fr.kodistan.interregne.client.ecurie;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.ecurie.EcurieActionPayload;
import fr.kodistan.interregne.ecurie.EcurieStatePayload;
import fr.kodistan.interregne.ecurie.Ecuries;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.Style;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The horse dealer's window: the eight breeds, a breed's sheet, the horse made to the player's taste, the bill, and the horse
 * bursting out of its box.
 */
final class AchatScreen extends EcranEcurie
{
    enum Page
    {
        GALERIE, FICHE, PERSO, CONFIRME, ARRIVE
    }

    /** Seconds into the reveal: the door opens, then the horse stops and rears. */
    private static final float OUVRE = 1.15F;
    private static final float STOP  = 2.05F;

    private static final float[] SABOTS = {0.01F, 0.22F, 0.5F, 0.72F, 0.95F, 1.2F, 1.38F, 1.55F, 1.72F, 1.88F};

    private final Map<Race, Style> choix = new EnumMap<>(Race.class);

    private Page  page  = Page.GALERIE;
    private Race  race  = Race.ISLANDAIS;
    /** The order is at the server: the button does not send it twice. */
    private boolean attente;
    private float   entendu;

    AchatScreen(final EcurieStatePayload etat)
    {
        super("Marchand de chevaux", etat);
        for (final Race r : Race.values())
        {
            choix.put(r, Style.neuf(r));
        }
    }

    /** For UiShot. */
    AchatScreen montrer(final Page page, final Race race, @Nullable final Style style, final Onglet onglet)
    {
        this.page = page;
        this.race = race;
        this.onglet = onglet;
        if (style != null)
        {
            choix.put(race, style);
        }
        return this;
    }

    @Override
    String gardien()
    {
        // His own face is still to be drawn: he borrows the pedlar's, as his body does
        return "colporteur";
    }

    @Override
    void maj(final EcurieStatePayload neuf)
    {
        etat = neuf;
        attente = false;
        if (neuf.ecran() == EcurieStatePayload.Ecran.ARRIVEE)
        {
            entendu = 0;
            aller(Page.ARRIVE);
        }
    }

    private void aller(final Page vers)
    {
        page = vers;
        page();
    }

    private void choisir(final Race r)
    {
        if (r != race)
        {
            race = r;
            sansTour();
        }
        aller(Page.FICHE);
    }

    private boolean gratuit(final Race r)
    {
        return etat.contexte().cadeau() && r == Race.ISLANDAIS;
    }

    private int total()
    {
        return Ecuries.total(race, choix.get(race), etat.contexte().cadeau());
    }

    @Override
    @Nullable
    Style saisie()
    {
        return page == Page.PERSO && onglet == Onglet.NOM ? choix.get(race) : null;
    }

    @Override
    void saisir(final Style style)
    {
        choix.put(race, style);
    }

    @Override
    boolean retour()
    {
        switch (page)
        {
            case CONFIRME -> aller(Page.PERSO);
            case PERSO -> aller(Page.FICHE);
            case FICHE -> aller(Page.GALERIE);
            default -> {
                return false;
            }
        }
        oublierRefus();
        return true;
    }

    private void voisin(final int sens)
    {
        choisir(Race.values()[Math.floorMod(race.ordinal() + sens, Race.values().length)]);
    }

    @Override
    public boolean keyPressed(final int key, final int scan, final int modifiers)
    {
        if (page == Page.FICHE && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT))
        {
            clic();
            voisin(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    void dessiner()
    {
        switch (page)
        {
            case GALERIE -> galerie();
            case FICHE -> fiche();
            case PERSO -> perso();
            case CONFIRME -> confirme();
            case ARRIVE -> arrive();
        }
    }

    // ------------------------------------------------------------------------------------------------ The eight breeds

    private void galerie()
    {
        final boolean offert = etat.contexte().cadeau();
        final int w = Math.min(width - 12, 640);
        final int h = Math.min(height - 12, 350);
        final int[] f = fenetre(w, h, offert ? "Ton premier cheval" : "Choisis ton cheval", 0, null);
        final int ix = f[0] + 7;
        final int iw = w - 14;
        int cy = f[1] + 24;
        if (offert)
        {
            cy += 18 + Ui.banner(g, font, ix, cy, iw, Ui.State.OK, "Récupère ta monture offerte !", "Personnalise-la, choisis sa robe et son nom.");
        }
        final int bas = f[1] + h - 16;
        final int ch = (bas - cy - 6) / 2;
        final float cw = (iw - 12) / 4F;
        Race survole = null;
        for (final Race r : Race.values())
        {
            final int i = r.ordinal();
            final int px = Math.round(ix + i % 4 * (cw + 4));
            final int py = cy + i / 4 * (ch + 4);
            final int pw = Math.round(cw);
            final boolean sur = zone(px, py, pw, ch, () -> {
                clic();
                son("horse_snort", 0.4F);
                choisir(r);
            });
            fr.kodistan.interregne.client.dev.PlayDriver.seen(r.nom, px, py, pw, ch, true);
            if (sur)
            {
                survole = r;
            }
            fondu(doux((depuis() - 0.055F * i) / 0.42F), () -> carte(r, px, py, pw, ch, sur, offert));
        }
        final String phrase = survole == null ? "Clique sur un cheval pour le découvrir."
                                : larg(survole.phrase) <= iw ? survole.phrase : survole.role + " : " + survole.capacite.toLowerCase(Locale.ROOT);
        centre(phrase, f[0] + w / 2F, bas + 3, survole == null ? Palette.MUTED : Palette.INK);
        refus(f[0] + 10, f[1] + h - 2, w - 20);
    }

    private void carte(final Race r, final int px, final int py, final int pw, final int ch, final boolean sur, final boolean offert)
    {
        final boolean cadeau = gratuit(r);
        final float t = horloge();
        final int bl = 27;
        final int i = r.ordinal();
        plaque(px, py, px + pw, py + ch, 0xFF17110D, sur ? OR : cadeau ? OR_FONCE : Palette.EDGE, 0xFF3A2A1E);
        stalle(px + 2, py + 2, pw - 4, ch - bl - 2, r.couleur, sur ? 1 : cadeau ? 0.8F : 0.1F, offert && !cadeau && !sur ? 0.16F : 0);
        decouper(px + 2, py + 2, pw - 4, ch - bl - 2, () -> {
            cheval("galerie-" + r, r, choix.get(r), px + 2, py + 2, pw - 4, ch - bl - 2,
              Pose.de(Math.max(5, Math.round(ch * 0.05F)), 45, 41, -0.95F + (sur ? Mth.sin(t * 0.8F) * 0.3F : 0)).trot(sur));
            if (sur || cadeau)
            {
                braises(t, cadeau ? OR : r.couleur, px + 4, px + pw - 4, py + ch - bl - 4, ch * 0.6F, 14, i + 3);
            }
        });
        final int ly = py + ch - bl;
        fond(px + 2, ly, px + pw - 2, py + ch - 2, sur ? melange(0xFF2A1D14, r.couleur, 0.4F) : 0xFF2A1D14);
        fond(px + 2, ly, px + pw - 2, ly + 1, voile(r.couleur, 0.8F));
        final String nom = larg(r.nom, true) < pw - 6 || larg(r.nom) < pw - 4 ? r.nom : r.court;
        centre(nom, px + pw / 2F, ly + 4, sur ? Palette.WHITE : melange(r.couleur, 0xFFFFFFFF, 0.45F), larg(nom, true) < pw - 6, true);
        final int py2 = ly + 15;
        final int lp = largPrix(r.prix);
        if (cadeau)
        {
            centre("Gratuit", px + pw / 2F, py2, OR, true, true);
            contour(px + 1, py + 1, pw - 2, ch - 2, melange(OR_FONCE, OR, 0.5F + 0.5F * Mth.sin(t * 3.85F)));
        }
        else if (larg(r.role) + lp + 16 <= pw)
        {
            texte(r.role, px + 6, py2, PAILLE, false, true);
            prix(r.prix, px + pw - 5 - lp, py2, Palette.GOLD_TEXT, true);
        }
        else
        {
            prix(r.prix, Math.round(px + (pw - lp) / 2F), py2, Palette.GOLD_TEXT, true);
        }
    }

    // ------------------------------------------------------------------------------------------------ A breed

    private void fiche()
    {
        final Race r = race;
        final Style c = choix.get(r);
        final int w = Math.min(width - 12, 580);
        final int h = Math.min(height - 12, 330);
        final int[] f = fenetre(w, h, r.nom, 46, this::retour);
        fleches(f[2], f[1], this::voisin);
        final int sw = Math.round(w * (w > 400 ? 0.5F : 0.45F));
        final int sx = f[0] + 6;
        final int sy = f[1] + 24;
        final int sh = h - 30;
        scene("scene", r, c, sx, sy, sw, sh, 0, false);
        puce(sx + 6, sy + 6, r.role, melange(0xFF2A1D14, r.couleur, 0.35F), Palette.WHITE);
        final String robes = r.robes.size() + " robes";
        puce(sx + sw - 14 - larg(robes), sy + 6, robes, 0xB0241811, 0xFFE8D6B0);
        final String glisse = sw > 170 ? "‹ glisse pour le tourner ›" : "‹ glisse ›";
        puce(Math.round(sx + (sw - larg(glisse) - 8) / 2F), sy + sh - 15, glisse, 0xB0241811, 0xFFE8D6B0);

        final int rx = sx + sw + 8;
        final int rw = f[0] + w - 8 - rx;
        final int by = f[1] + h - 26 - (gratuit(r) ? 0 : partBanque(r.prix));
        int cy = para(r.phrase, rx, sy + 1, rw, Palette.INK) + 4;
        cy = stats(r, rx, cy, rw, height > 300 ? 13 : 11) + 2;
        fond(rx, cy, rx + rw, cy + 1, Palette.RULE);
        cy += 5;
        final int bas = capacite(r, rx, cy, rw, by - cy - (width < 400 ? 44 : 64)) + 3;
        if (by - 5 - bas >= 20)
        {
            grilleRobes(r, c, rx, bas, rw, by - 5 - bas, this::saisir);
        }
        final Runnable suite = () -> {
            clic();
            onglet = Onglet.ROBE;
            aller(Page.PERSO);
        };
        if (gratuit(r))
        {
            bouton(rx, by, rw, 20, rw > 150 ? "Gratuit : personnalise-le" : "Il est gratuit !", true, null, suite);
        }
        else
        {
            boutonPrix(rx, by, rw, 20, "Personnaliser", r.prix, suite);
        }
    }

    // ------------------------------------------------------------------------------------------------ To the player's taste

    private void perso()
    {
        final Style c = choix.get(race);
        final int w = Math.min(width - 12, 600);
        final int h = Math.min(height - 12, 300);
        final int[] f = fenetre(w, h, w > 380 ? "Ton cheval, à ton image" : "À ton image", 0, this::retour);
        final int sw = Math.round(w * (w > 400 ? 0.5F : 0.44F));
        final int sx = f[0] + 6;
        final int sy = f[1] + 24;
        final int sh = h - 30;
        scene("scene", race, c, sx, sy, sw, sh, 12, false);
        ecriteau(c.appele(race), sx + sw / 2F, sy + sh - 20, c.nom().isBlank() ? 0xFFB89A70 : Palette.GOLD_TEXT);
        final int rx = sx + sw + 8;
        final int rw = f[0] + w - 8 - rx;
        final int by = f[1] + h - 26 - partBanque(total());
        final int cy = onglets(rx, sy, rw);
        panneau(race, c, rx, cy, rw, by - 5 - cy, null, this::saisir);
        boutonPrix(rx, by, rw, 20, total() > 0 ? "Acheter" : "Le prendre", total(), () -> {
            clic();
            aller(Page.CONFIRME);
        });
    }

    // ------------------------------------------------------------------------------------------------ The bill

    private void confirme()
    {
        final int[] souris = ouEstLaSouris();
        souris(false, 0, 0);
        perso();
        dessus(souris[0], souris[1]);

        final Style c = choix.get(race);
        final int cout = total();
        record Ligne(String quoi, int combien, String mot)
        {
        }
        final List<Ligne> lignes = new ArrayList<>();
        lignes.add(new Ligne(race.nom + ", " + c.nomRobe(race).toLowerCase(Locale.ROOT), gratuit(race) ? 0 : race.prix, "Gratuit"));
        lignes.add(new Ligne("Selle" + (c.tapis().isEmpty() ? "" : ", tapis") + (c.sacoches() ? " et sacoches" : ""), 0, "Compris"));
        if (!c.armure().isEmpty())
        {
            lignes.add(new Ligne(nomArmure(c.armure()), Ecuries.ARMURES.get(c.armure()), ""));
        }
        final int w = Math.min(260, width - 24);
        final int hs = Mth.clamp(height - 100 - lignes.size() * 12, 50, 100);
        final int h = 21 + hs + 6 + lignes.size() * 12 + 18 + 24 + partBanque(cout);
        final int x = (width - w) / 2;
        final int y = (height - h) / 2 + Math.round(12 * (1 - rebond(depuis() / 0.26F)));
        parchemin(x, y, x + w, y + h);
        centre((cout > 0 ? "Acheter " : "Prendre ") + (c.nom().isBlank() ? "ce cheval" : c.nom().strip()) + " ?", x + w / 2F, y + 8, Palette.INK, true, false);
        int cy = y + 21;
        plaque(x + 10, cy, x + w - 10, cy + hs, 0xFF17110D, Palette.EDGE, 0xFF3A2A1E);
        stalle(x + 12, cy + 2, w - 24, hs - 4, race.couleur, 0.8F, 0);
        final int sy = cy + 2;
        decouper(x + 12, sy, w - 24, hs - 4, () -> cheval("confirme", race, c, x + 12, sy, w - 24, hs - 4, Pose.de(7, 46, haut(c), -1.05F)));
        cy += hs + 6;
        for (final Ligne l : lignes)
        {
            texte(l.quoi, x + 12, cy, Palette.INK);
            if (l.combien > 0)
            {
                prix(l.combien, x + w - 12 - largPrix(l.combien), cy, Palette.INK, false);
            }
            else
            {
                texte(l.mot, x + w - 12 - larg(l.mot), cy, Palette.GREEN);
            }
            cy += 12;
        }
        fond(x + 12, cy, x + w - 12, cy + 1, Palette.RULE);
        cy += 4;
        if (cout > 0)
        {
            final CitePurse avoir = bourse();
            final boolean manque = !avoir.canPay(cout);
            final long reste = manque ? avoir.missing(cout) : avoir.left(cout);
            final int encre = manque ? Palette.RED : Palette.MUTED;
            texte(manque ? "Il te manque" : "Il te restera", x + 12, cy, encre);
            prix(reste, x + w - 12 - largPrix(reste), cy, encre, false);
        }
        else
        {
            centre("Il est à toi pour toujours.", x + w / 2F, cy, Palette.MUTED);
        }
        final int by = y + h - 24 - partBanque(cout);
        final int bw = (w - 24) / 2;
        boutonPrix(x + 10, by, bw, 18, cout > 0 ? "Payer" : "Je le prends", cout, () -> {
            if (!attente)
            {
                attente = true;
                oublierRefus();
                PacketDistributor.sendToServer(new EcurieActionPayload(etat.entity(), EcurieActionPayload.Action.ACHETER, Util.NIL_UUID, race.name(), c, cout));
            }
        });
        bouton(x + 14 + bw, by, bw, 18, "Retour", false, null, () -> {
            clic();
            retour();
        });
        refus(4, Math.min(height - 2, y + h + 18), width - 8);
    }

    // ------------------------------------------------------------------------------------------------ Here it comes

    private void bruits(final float t)
    {
        for (final float quand : SABOTS)
        {
            if (entendu < quand && t >= quand && minecraft != null)
            {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.HORSE_GALLOP, 1, quand > OUVRE ? 0.8F : 0.25F + quand * 0.5F));
            }
        }
        if (entendu < OUVRE && t >= OUVRE)
        {
            son("charge_thud", 0.8F);
        }
        if (entendu < STOP - 0.1F && t >= STOP - 0.1F)
        {
            son("horse_neigh", 0.75F);
        }
        entendu = t;
    }

    private void arrive()
    {
        final float t = depuis();
        bruits(t);
        final EcurieStatePayload.Vue vue = etat.cible().map(etat::vue).orElse(null);
        final Race r = vue == null ? race : vue.race();
        final Style c = vue == null ? choix.get(race) : vue.style();
        final boolean offert = vue != null && vue.offert();
        final float u = t - STOP;
        final float mx = width / 2F;
        final String nom = c.appele(r).toUpperCase(Locale.ROOT);
        final int kt = Math.max(1, Math.min(height >= 260 ? 3 : 2, (width - 20) / Math.max(1, larg(nom, true))));
        final int sol = height - 72;
        final int hautT = 26 + 8 * kt;
        final float grand = Math.min((sol - hautT) / Math.max(46, haut(c) + 3), width / 62F);
        final float o = doux((t - OUVRE) / 0.3F);
        final float dw = Math.min(width * 0.86F, height * 1.2F);
        final float px = mx - dw / 2;
        final float dh = sol - 8;
        zone(0, 0, width, height, null);
        fond(0, 0, width, height, 0xFF0B0705);
        tuile("dark_oak_planks", 0, 0, width, sol, 2, 0.72F);
        tuile("coarse_dirt", 0, sol, width, height - sol, 2, 0.55F);
        tuile("stripped_spruce_log", px - 10, 0, 10, sol, 1, 0.35F);
        tuile("stripped_spruce_log", px + dw, 0, 10, sol, 1, 0.35F);
        tuile("stripped_spruce_log", px - 10, 0, dw + 20, 8, 1, 0.35F);
        final float tremble = t < OUVRE ? Mth.sin(t * 70) * 1.8F * Math.abs(Mth.sin(t * 9)) * t : 0;
        degrade(px, 8, px + dw, sol, melange(0xFFFFE9B0, r.couleur, 0.25F), melange(0xFFE0A040, r.couleur, 0.35F));
        halo(mx, sol * 0.6F, dh * 0.9F, dh * 0.9F, 0xFFFFFFFF, 0.5F * o, false);
        quad(px, sol, px + dw, sol, px + dw * 1.25F, height, px - dw * 0.25F, height, voile(0xFFD98A, 0.5F * o + 0.08F), voile(0xFFD98A, 0));
        if (u > 0)
        {
            fond(0, 0, width, height, voile(0x0B0705, 0.62F * doux(u / 0.8F)));
            rayons(mx, sol - (sol - hautT) * 0.5F, height * 0.95F * doux(u / 0.5F), r.couleur, t, 0.55F + 0.35F * (float) Math.exp(-u));
        }
        final float lw = dw / 2 * (1 - 0.86F * o);
        for (int s = 0; s < 2; s++)
        {
            final float lx = s == 1 ? px + dw - lw + tremble : px + tremble;
            tuile("spruce_planks", lx, 8, lw, dh, 2, 0.3F + 0.3F * o);
            tuile("iron_block", lx, Math.round(8 + dh * 0.2F), lw, 7, 1, 0.55F);
            tuile("iron_block", lx, Math.round(8 + dh * 0.75F), lw, 7, 1, 0.55F);
            fond(lx, 8, lx + lw, 10, 0xA0000000);
            fond(s == 1 ? lx : lx + lw - 2, 8, s == 1 ? lx + 2 : lx + lw, sol, 0xA0000000);
        }
        if (t < OUVRE)
        {
            final float f = 0.4F + 0.6F * Math.abs(Mth.sin(t * 9));
            halo(mx, sol * 0.55F, dh * 0.5F, dh * 0.5F, OR, 0.35F * f, true);
            fond(mx - 1 + tremble, 8, mx + 1 + tremble, sol, voile(0xFFE9B0, f));
        }
        if (t > OUVRE - 0.05F)
        {
            final float q = Mth.clamp((t - OUVRE) / (STOP - OUVRE), 0, 1);
            final float k = grand * (0.28F + 0.72F * q * q);
            final float cabre = u > 0 ? (float) Math.pow(Math.max(0, Math.sin(Mth.clamp(u / 1.5F, 0, 1) * Math.PI)), 0.7) : 0;
            final float secousse = u > 0 ? Mth.sin(u * 60) * 2.5F * (float) Math.exp(-u * 7) : 0;
            final float lacet = -0.15F - (u > 0 ? 0.8F * doux((u - 0.1F) / 1.3F) + (u > 1.6F ? Mth.sin((u - 1.6F) * 0.5F) * 0.35F : 0) : 0);
            ombreSol(mx, sol + 2, k * 16);
            chevalLibre("arrive", r, c, mx + secousse, sol, k, lacet, u > 0 ? 0 : 1, cabre, true, 0.1F);
        }
        braises(t, r.couleur, mx - height * 0.5F, mx + height * 0.5F, sol, height * 0.8F, 34, 5);
        if (u < 0)
        {
            return;
        }
        gerbe(u, mx, sol - 4, 0xFFE8C070, 70, 11, 0.8F);
        gerbe(u, mx, sol * 0.55F, r.couleur, 110, 9, 1.25F);
        fond(0, 0, width, height, voile(0xFFFFFF, 0.7F * (float) Math.exp(-u * 8)));
        final float e = rebond(u / 0.4F);
        fondu(u / 0.2F, () -> {
            // A capital's accent rises 3 font pixels above its line: clear of the line over it
            final int ty = offert ? 15 + 3 * kt : 22;
            if (offert)
            {
                centre("TON PREMIER CHEVAL", mx, 4, melange(r.couleur, 0xFFFFFFFF, 0.55F), false, true);
            }
            agrandir(mx, ty + 4 * kt, (1.7F - 0.7F * e) * kt, () -> centre(nom, mx, ty + 4 * kt - 4, Palette.GOLD_TEXT, true, true));
            final float l = doux((u - 0.2F) / 0.5F) * Math.min(130, width * 0.36F);
            fond(mx - l, ty + 8 * kt + 3, mx + l, ty + 8 * kt + 4, OR);
        });
        final float v = u - 1.1F;
        if (v > 0)
        {
            fondu(v / 0.3F, () -> presente(r, c, vue, mx, v));
        }
    }

    private void presente(final Race r, final Style c, @Nullable final EcurieStatePayload.Vue vue, final float mx, final float v)
    {
        final String s = r.nom + ", " + (c.palmiche(r) ? "robe " : "") + c.nomRobe(r).toLowerCase(Locale.ROOT);
        final String[] mots = {virgule(r.vitesse) + " b/s", virgule(r.saut), String.valueOf(r.coeurs), String.valueOf(r.coffre)};
        final String[] icones = {"vitesse", "saut", "coeur", "coffre"};
        int l2 = -8;
        for (final String mot : mots)
        {
            l2 += 19 + larg(mot);
        }
        final int w = Math.min(width - 12, Math.max(l2, larg(s, true)) + 24);
        final int x = Math.round(mx - w / 2F);
        final int y = height - 64 + Math.round((1 - doux(v / 0.35F)) * 14);
        parchemin(x, y, x + w, y + 34);
        centre(s, mx, y + 7, Palette.INK, larg(s, true) < w - 10, false);
        int ix = Math.round(mx - l2 / 2F);
        for (int i = 0; i < 4; i++)
        {
            icone(icones[i], ix, y + 19, 9);
            texte(mots[i], ix + 11, y + 20, Palette.INK);
            ix += 19 + larg(mots[i]);
        }
        if (v > 0.2F)
        {
            bouton(Math.round(mx) - 92, height - 25, 104, 20, "En selle !", true, null, () -> {
                if (vue != null)
                {
                    oublierRefus();
                    son("horse_snort", 0.6F);
                    PacketDistributor.sendToServer(new EcurieActionPayload(etat.entity(), EcurieActionPayload.Action.PARTIR, vue.id(), 0));
                }
            });
            bouton(Math.round(mx) + 16, height - 25, 76, 20, "Au box", false, null, () -> {
                clic();
                onClose();
            });
            refus(4, y - 4, width - 8);
        }
    }
}
