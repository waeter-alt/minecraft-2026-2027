package fr.kodistan.interregne.client.ecurie;

import fr.kodistan.interregne.client.dev.PlayDriver;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.ecurie.EcurieActionPayload;
import fr.kodistan.interregne.ecurie.EcurieActionPayload.Action;
import fr.kodistan.interregne.ecurie.EcurieStatePayload;
import fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette;
import fr.kodistan.interregne.ecurie.EcurieStatePayload.Vue;
import fr.kodistan.interregne.ecurie.Ecuries;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.Style;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.UUID;

/**
 * The boxes: the player's horses side by side, the sheet of each, its looks, its sale. The same window serves the imperial
 * stables and, once that hut exists, the ones of the player's city ({@code contexte.ville}), which add their level's bonuses.
 */
final class BoxScreen extends EcranEcurie
{
    enum Page
    {
        BOX, FICHE, STYLE, VENDRE
    }

    private static final int NUIT = 0xFF6C86C8;

    private Page  page = Page.BOX;
    @Nullable
    private UUID  sel;
    @Nullable
    private Style brouillon;
    /** The look is at the server: its answer closes the page. */
    private boolean attente;
    private long    recu  = Util.getMillis();
    private boolean arrete;
    private float   soin  = -99;
    /** UiShot: the active horse is out, whatever the exhibition says. */
    @Nullable
    private Boolean dehorsFige;
    /** The cart the mount will leave hitched to, picked on its sheet; none again for another horse. */
    private Charrette attelage = Charrette.AUCUNE;

    BoxScreen(final EcurieStatePayload etat)
    {
        super("Tes chevaux", etat);
    }

    /** For UiShot. */
    BoxScreen montrer(final Page page, final int rang, final Onglet onglet)
    {
        this.page = page;
        this.onglet = onglet;
        this.arrete = true;
        sel = etat.montures().get(rang).id();
        brouillon = etat.montures().get(rang).style();
        return this;
    }

    /** For UiShot: this cart is picked on the sheet. */
    BoxScreen attelage(final Charrette charrette)
    {
        attelage = charrette;
        return this;
    }

    /** For UiShot: the active horse is out of its box. */
    BoxScreen dehors()
    {
        dehorsFige = true;
        return this;
    }

    @Override
    String gardien()
    {
        return Ecuries.PALEFRENIER;
    }

    @Override
    void maj(final EcurieStatePayload neuf)
    {
        final Vue avant = choisi();
        final boolean souffrait = avant != null && reste(avant) > 0;
        etat = neuf;
        recu = Util.getMillis();
        final Vue vue = choisi();
        final boolean oui = neuf.contexte().refus().isEmpty();
        if (vue == null)
        {
            aller(Page.BOX);
        }
        else if (oui && attente && page == Page.STYLE)
        {
            son("horse_snort", 0.5F);
            aller(Page.FICHE);
        }
        else if (oui && souffrait && reste(vue) == 0)
        {
            soin = horloge();
            eclater();
            son("horse_neigh", 0.5F);
        }
        attente = false;
    }

    @Nullable
    private Vue choisi()
    {
        return sel == null ? null : etat.vue(sel);
    }

    private void aller(final Page vers)
    {
        page = vers;
        soin = -99;
        page();
    }

    private void ouvrir(final Vue vue)
    {
        if (!vue.id().equals(sel))
        {
            sel = vue.id();
            attelage = Charrette.AUCUNE;
            sansTour();
        }
        aller(Page.FICHE);
    }

    private void style(final Vue vue, final Onglet o)
    {
        clic();
        brouillon = vue.style();
        onglet = o;
        aller(Page.STYLE);
    }

    private void voisin(final int sens)
    {
        final int rang = etat.montures().indexOf(choisi());
        ouvrir(etat.montures().get(Math.floorMod(rang + sens, etat.montures().size())));
    }

    /** Seconds of rest left. */
    private float reste(final Vue vue)
    {
        return Math.max(0, vue.repos().reste() - (arrete ? 0 : (Util.getMillis() - recu) / 1000F));
    }

    private static String duree(final float secondes)
    {
        return Ecuries.duree((long) Math.ceil(secondes));
    }

    private float part(final Vue vue)
    {
        return 1 - reste(vue) / Math.max(1, vue.repos().duree());
    }

    private boolean active(final Vue vue)
    {
        return etat.active().filter(vue.id()::equals).isPresent();
    }

    /**
     * Whether this active horse is out of its box, at the town's Écurie: its box shows no horse in the exhibition. A horse
     * beyond the places has no box to tell: the server answers.
     */
    private boolean dehors(final Vue vue)
    {
        if (dehorsFige != null)
        {
            return dehorsFige && active(vue);
        }
        if (!etat.contexte().ville() || !active(vue))
        {
            return false;
        }
        final var expo = ExpositionClient.ecurie();
        if (expo == null)
        {
            return false;
        }
        final var box = expo.box(etat.montures().indexOf(vue));
        return box == null || box.cheval().isEmpty();
    }

    private void envoyer(final Action action, final Vue vue, final int cout)
    {
        oublierRefus();
        PacketDistributor.sendToServer(new EcurieActionPayload(etat.entity(), action, vue.id(), cout));
    }

    @Override
    @Nullable
    Style saisie()
    {
        return page == Page.STYLE && onglet == Onglet.NOM ? brouillon : null;
    }

    @Override
    void saisir(final Style style)
    {
        brouillon = style;
    }

    @Override
    boolean retour()
    {
        switch (page)
        {
            case VENDRE, STYLE -> aller(Page.FICHE);
            case FICHE -> aller(Page.BOX);
            default -> {
                return false;
            }
        }
        oublierRefus();
        return true;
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
        final Vue vue = choisi();
        if (vue == null || page == Page.BOX)
        {
            box();
            return;
        }
        switch (page)
        {
            case STYLE -> style(vue);
            case VENDRE -> vendre(vue);
            default -> fiche(vue);
        }
    }

    // ------------------------------------------------------------------------------------------------ The row of boxes

    private void box()
    {
        final boolean ville = etat.contexte().ville();
        final int niveau = etat.contexte().niveau();
        final int w = Math.min(width - 12, 640);
        final int h = Math.min(height - 12, ville ? 372 : 350);
        final String compte = etat.montures().size() + "/" + Ecuries.places(niveau);
        final int lc = 13 + larg(compte);
        final int[] f = fenetre(w, h, ville ? (w > 380 ? "Écurie de ta ville · niv. " : "Écurie · niv. ") + niveau : "Tes chevaux", lc + 8, null);
        final int iw = w - 14;
        final int ix = f[0] + 7;
        int cy = f[1] + 24;
        icone("tete", f[2] - lc - 6, f[1] + 5, 11);
        texte(compte, f[2] - lc + 7, f[1] + 7, Palette.GOLD_TEXT, false, true);
        if (dans(f[2] - lc - 8, f[1] + 3, lc + 4, 16))
        {
            infobulle("Tes chevaux / tes places");
        }
        if (ville)
        {
            cy += bonus(ix, cy, iw, niveau);
        }
        final int bas = f[1] + h - 16;
        final int ch = (bas - cy - 6) / 2;
        final float cw = (iw - 12) / 4F;
        final int haut = cy;
        for (int i = 0; i < Ecuries.PLACES_MAX; i++)
        {
            final int rang = i;
            fondu(doux((depuis() - 0.045F * i) / 0.35F),
              () -> place(rang, Math.round(ix + rang % 4 * (cw + 4)), haut + rang / 4 * (ch + 4), Math.round(cw), ch, niveau));
        }
        pied(f[0], iw, bas, w);
        refus(f[0] + 10, f[1] + h - 2, w - 20);
    }

    private void pied(final int x, final int iw, final int bas, final int w)
    {
        final String longue = "Tu retrouves les mêmes chevaux dans toutes les écuries.";
        centre(larg(longue) <= iw - 6 ? longue : "Les mêmes dans toutes les écuries.", x + w / 2F, bas + 3, Palette.MUTED);
    }

    /** What the city's stables bring, level after level. */
    private int bonus(final int x, final int y, final int w, final int niveau)
    {
        final int repos = Ecuries.repos(niveau) / 60;
        final String[] icones = {"tete", "horloge", "fer", "route"};
        final String[] mots = {Ecuries.places(niveau) + " places", repos + " min", "+10 %", "Partout"};
        final int[] niveaux = {1, 1, Ecuries.NIVEAU_FERRE, Ecuries.NIVEAU_MAX};
        final String[] aides = {"Autant de chevaux à toi, dans toutes les écuries.",
          "Un cheval blessé revient en " + repos + " min, au lieu de " + Ecuries.repos(0) / 60 + " à la cité.",
          "Ferré de frais : il va plus vite pendant " + Ecuries.FERRE_MINUTES + " min en sortant de l'écurie.", "Change de monture où que tu sois, sauf en combat."};
        final float l = (w - 9) / 4F;
        for (int i = 0; i < 4; i++)
        {
            final boolean ok = niveau >= niveaux[i];
            final int px = Math.round(x + i * (l + 3));
            final int pw = Math.round(l);
            final String s = ok ? mots[i] : "niv. " + niveaux[i];
            final int tx = Math.round(px + (pw - 15 - larg(s)) / 2F);
            final int f = ok ? Palette.GREEN_SOFT : Palette.PAPER_DARK;
            plaque(px, y, px + pw, y + 18, f, ok ? Palette.GREEN : Palette.RULE, f);
            final String icone = icones[i];
            fondu(ok ? 1 : 0.45F, () -> icone(icone, tx, y + 3, 12));
            texte(s, tx + 15, y + 5, ok ? Palette.INK : Palette.MUTED);
            if (dans(px, y, pw, 18))
            {
                infobulle(ok ? aides[i] : aides[i] + " Écurie niveau " + niveaux[i] + ".");
            }
        }
        return 22;
    }

    private void place(final int i, final int px, final int py, final int pw, final int ph, final int niveau)
    {
        final int sc = ph - 29;
        final int ly = py + ph - 27;
        final float mx = px + pw / 2F;
        if (i < etat.montures().size())
        {
            occupee(etat.montures().get(i), i, px, py, pw, ph);
            return;
        }
        final boolean sur = dans(px, py, pw, ph);
        if (i >= Ecuries.places(niveau))
        {
            plaque(px, py, px + pw, py + ph, 0xFF17110D, Palette.EDGE, 0xFF2A1D14);
            decouper(px + 2, py + 2, pw - 4, ph - 4, () -> {
                tuile("dark_oak_planks", px + 2, py + 2, pw - 4, ph - 4, 1, sur ? 0.5F : 0.62F);
                tuile("iron_block", px + 2, Math.round(py + ph * 0.16F), pw - 4, 5, 1, 0.68F);
                tuile("iron_block", px + 2, Math.round(py + ph * 0.6F), pw - 4, 5, 1, 0.68F);
            });
            icone("cadenas", Math.round(mx - 9), Math.round(py + sc / 2F - 7), 18);
            fond(px + 2, ly, px + pw - 2, py + ph - 2, 0xE01C130C);
            final String b = "niv. " + Ecuries.niveauPlace(i);
            if (larg("Écurie " + b) < pw - 8)
            {
                centre("Écurie " + b, mx, ly + 9, 0xFFB89A70, false, true);
            }
            else
            {
                centre("Écurie", mx, ly + 4, 0xFFB89A70, false, true);
                centre(b, mx, ly + 14, 0xFFB89A70, false, true);
            }
            if (sur)
            {
                infobulle("Monte l'écurie de ta ville au niveau " + Ecuries.niveauPlace(i) + " pour ouvrir cette place.");
            }
            return;
        }
        plaque(px, py, px + pw, py + ph, 0xFF17110D, sur ? Palette.RULE : Palette.EDGE, 0xFF3A2A1E);
        stalle(px + 2, py + 2, pw - 4, sc, 0xFFFFD98A, sur ? 0.5F : 0.15F, 0.05F);
        fond(px + 2, ly, px + pw - 2, py + ph - 2, 0xFF2A1D14);
        centre(larg("Place libre") < pw - 6 ? "Place libre" : "Libre", mx, ly + 9, PAILLE, false, true);
        if (sur)
        {
            infobulle("Le marchand de chevaux de la cité en vend.");
        }
    }

    private void occupee(final Vue vue, final int i, final int px, final int py, final int pw, final int ph)
    {
        final Race r = vue.race();
        final float re = reste(vue);
        final boolean repos = re > 0;
        final boolean moi = active(vue);
        final float t = horloge();
        final int sc = ph - 29;
        final int ly = py + ph - 27;
        final float mx = px + pw / 2F;
        final String nom = vue.nom();
        final boolean sur = zone(px, py, pw, ph, () -> {
            clic();
            son("horse_snort", 0.4F);
            ouvrir(vue);
        });
        PlayDriver.seen(nom, px, py, pw, ph, true);
        plaque(px, py, px + pw, py + ph, 0xFF17110D, moi ? OR_FONCE : sur ? OR : Palette.EDGE, 0xFF3A2A1E);
        stalle(px + 2, py + 2, pw - 4, sc, repos ? NUIT : r.couleur, sur ? 1 : moi ? 0.8F : 0.12F, repos ? 0.12F : 0);
        decouper(px + 2, py + 2, pw - 4, sc, () -> {
            final int pied = Math.max(5, Math.round(ph * 0.05F));
            final float k = cheval("box-" + vue.id(), r, vue.style(), px + 2, py + 2, pw - 4, sc,
              Pose.de(pied, 45, haut(vue.style()), -0.95F + (sur ? Mth.sin(t * 0.8F) * 0.3F : 0)).trot(sur && !repos));
            if (moi || sur && !repos)
            {
                braises(t, moi ? OR : r.couleur, px + 4, px + pw - 4, ly - 4, ph * 0.6F, 14, i + 3);
            }
            if (repos)
            {
                dort(t, mx - k * 15, py + 2 + sc - pied - k * 37);
            }
        });
        fond(px + 2, ly, px + pw - 2, py + ph - 2, sur ? melange(0xFF2A1D14, r.couleur, 0.4F) : 0xFF2A1D14);
        fond(px + 2, ly, px + pw - 2, ly + 1, voile(repos ? NUIT : r.couleur, 0.8F));
        centre(larg(nom) < pw - 4 ? nom : r.court, mx, ly + 4, sur ? Palette.WHITE : melange(r.couleur, 0xFFFFFFFF, 0.45F), larg(nom, true) < pw - 6, true);
        final int y2 = ly + 15;
        if (repos)
        {
            final String s = duree(re);
            final int tx = Math.round(mx - (11 + larg(s)) / 2F);
            icone("horloge", tx, y2 - 1, 9);
            texte(s, tx + 11, y2, 0xFFA9C0FF, false, true);
            fond(px + 2, ly - 2, px + pw - 2, ly, 0xA0000000);
            fond(px + 2, ly - 2, px + 2 + (pw - 4) * part(vue), ly, 0xFF8FA8F0);
        }
        else if (moi)
        {
            centre(larg("Ta monture") < pw - 6 ? "Ta monture" : "En selle", mx, y2, OR, false, true);
            contour(px + 1, py + 1, pw - 2, ph - 2, melange(OR_FONCE, OR, 0.5F + 0.5F * Mth.sin(t * 3.85F)));
        }
        else
        {
            centre(sur ? r.role : "Au box", mx, y2, PAILLE, false, true);
        }
    }

    // ------------------------------------------------------------------------------------------------ One horse

    private record Geste(@Nullable String icone, String mot, int gain, @Nullable String pourquoi, Runnable action)
    {
    }

    private void fiche(final Vue vue)
    {
        final Race r = vue.race();
        final float re = reste(vue);
        final boolean repos = re > 0;
        final boolean moi = active(vue);
        final int w = Math.min(width - 12, 580);
        final int h = Math.min(height - 12, 290);
        final int[] f = fenetre(w, h, vue.nom(), 46, this::retour);
        if (etat.montures().size() > 1)
        {
            fleches(f[2], f[1], this::voisin);
        }
        final int sw = Math.round(w * (w > 400 ? 0.5F : 0.45F));
        final int sx = f[0] + 6;
        final int sy = f[1] + 24;
        final int sh = h - 30;
        final float[] pose = scene("scene", r, vue.style(), sx, sy, sw, sh, 12, repos);
        ecriteau(vue.nom(), sx + sw / 2F, sy + sh - 20, Palette.GOLD_TEXT);
        if (repos)
        {
            dort(horloge(), sx + sw / 2F - pose[0] * 14, pose[1] - pose[0] * 37);
        }
        if (moi)
        {
            puce(sx + 6, sy + 6, "Ta monture", OR_FONCE, Palette.WHITE);
        }
        else
        {
            puce(sx + 6, sy + 6, repos ? "Au repos" : "Au box", 0xB0241811, repos ? 0xFFC7D4FF : 0xFFE8D6B0);
        }
        gerbe(horloge() - soin, sx + sw / 2F, sy + sh * 0.55F, 0xFF9BE070, 90, 4, 0.9F);

        final int rx = sx + sw + 8;
        final int rw = f[0] + w - 8 - rx;
        final int bas = f[1] + h - 6;
        texte(r.nom, rx, sy + 1, Palette.INK, true, false);
        final String robe = vue.style().nomRobe(r).toLowerCase(Locale.ROOT);
        if (larg(r.nom, true) + larg(robe) + 8 <= rw)
        {
            texte(robe, rx + rw - larg(robe), sy + 1, Palette.MUTED);
        }
        int cy = stats(r, rx, sy + 14, rw, height > 260 ? 13 : 11);
        fond(rx, cy, rx + rw, cy + 1, Palette.RULE);
        cy = lien(vue, rx, cy + 4, rw) + 4;

        final java.util.List<Geste> gestes = new java.util.ArrayList<>();
        gestes.add(new Geste("armure", "Apparence", 0, null, () -> style(vue, Onglet.ROBE)));
        gestes.add(new Geste("etiquette", "Renommer", 0, null, () -> style(vue, Onglet.NOM)));
        if (etat.contexte().ville())
        {
            if (!repos && dehors(vue))
            {
                gestes.add(new Geste("selle", "Ranger", 0, null, () -> {
                    clic();
                    son("horse_snort", 0.4F);
                    envoyer(Action.RANGER, vue, 0);
                }));
            }
        }
        else
        {
            gestes.add(new Geste(null, "Revendre", vue.offert() ? 0 : Ecuries.revente(r), vue.offert() ? "Ton premier cheval ne se revend pas." : null, () -> {
                clic();
                aller(Page.VENDRE);
            }));
        }
        // The mount leaves from here: which cart it pulls is picked above its button
        final boolean rangee = moi && !repos;
        final Charrette charrette = attelage == Charrette.CHARIOT && !vue.trait() ? Charrette.AUCUNE : attelage;
        final boolean porte = charrette != Charrette.AUCUNE && enMain(charrette) > 0;
        final int achat = rangee && charrette != Charrette.AUCUNE && !porte ? charrette.prix : 0;
        final boolean ligne = bas - cy < 22 * gestes.size() + 24 + (repos ? 26 : 0) + (rangee ? 22 + partBanque(achat) : 0);
        final int ha = ligne ? 22 : 22 * gestes.size();
        final int by = bas - ha - 22 - (repos ? partBanque(Ecuries.SOIN) : achat > 0 ? partBanque(achat) : 0);
        final int l = gestes.size() == 3 ? (rw - 64) / 2 : (rw - 3) / 2;
        for (int i = 0; i < gestes.size(); i++)
        {
            if (ligne)
            {
                geste(gestes.get(i), rx + i * (l + 3), bas - 20, i < 2 ? l : rw - 2 * l - 6, false);
            }
            else
            {
                geste(gestes.get(i), rx, bas - ha + 2 + i * 22, rw, true);
            }
        }
        if (repos)
        {
            final String s = "Il revient dans " + duree(re);
            icone("horloge", rx, cy, 10);
            texte(larg(s) + 14 <= rw ? s : duree(re), rx + 14, cy + 1, Palette.INK);
            fond(rx, cy + 13, rx + rw, cy + 18, Palette.RULE);
            fond(rx + 1, cy + 14, rx + 1 + (rw - 2) * part(vue), cy + 17, 0xFF5E78C4);
            boutonPrix(rx, by, rw, 20, "Soigner", Ecuries.SOIN, () -> envoyer(Action.SOIGNER, vue, Ecuries.SOIN));
        }
        else if (moi)
        {
            attelages(vue, rx, by - 22, rw);
            if (charrette == Charrette.AUCUNE)
            {
                bouton(rx, by, rw, 20, rw > 130 ? "Partir en selle" : "En selle", true, null, () -> {
                    son("horse_snort", 0.6F);
                    envoyer(Action.PARTIR, vue, 0);
                });
            }
            else if (porte)
            {
                bouton(rx, by, rw, 20, rw > 130 ? "Partir attelé" : "Atteler", true, null, () -> atteler(vue, charrette, 0));
            }
            else
            {
                boutonPrix(rx, by, rw, 20, rw > 150 ? "Acheter et atteler" : "Atteler", achat, () -> atteler(vue, charrette, achat));
            }
        }
        else
        {
            bouton(rx, by, rw, 20, rw > 130 ? "En faire ma monture" : "Le monter", true, null, () -> {
                son("horse_neigh", 0.5F);
                soin = horloge();
                eclater();
                envoyer(Action.CHOISIR, vue, 0);
            });
        }
        refus(f[0] + 10, f[1] + h - 2, w - 20);
    }

    // ------------------------------------------------------------------------------------------------ Its cart

    private static int enMain(final Charrette charrette)
    {
        final var player = Minecraft.getInstance().player;
        return player == null ? 0 : charrette.dans(player.getInventory());
    }

    /** The cart's item as the mod draws it, by its type; empty without the mod. */
    private static ItemStack objet(final Charrette charrette)
    {
        final var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(Charrette.OBJET));
        if (item == Items.AIR)
        {
            return ItemStack.EMPTY;
        }
        final CompoundTag type = new CompoundTag();
        type.putString("Type", charrette.id);
        final CompoundTag tag = new CompoundTag();
        tag.put("Cart", type);
        final ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private void atteler(final Vue vue, final Charrette charrette, final int cout)
    {
        son("horse_snort", 0.6F);
        oublierRefus();
        PacketDistributor.sendToServer(EcurieActionPayload.atteler(etat.entity(), vue.id(), charrette, cout));
    }

    /** None, the cart, the large cart: picked here, hitched as the horse leaves. The large one is locked to a draft horse. */
    private void attelages(final Vue vue, final int x, final int y, final int w)
    {
        final Charrette[] choix = Charrette.values();
        final float l = (w - 6) / 3F;
        for (int i = 0; i < choix.length; i++)
        {
            final Charrette c = choix[i];
            final int px = Math.round(x + i * (l + 3));
            final int pw = Math.round(x + i * (l + 3) + l) - px;
            final boolean interdit = c == Charrette.CHARIOT && !vue.trait();
            final boolean pris = !interdit && (attelage == c || c == Charrette.AUCUNE && attelage == Charrette.CHARIOT && !vue.trait());
            final int n = enMain(c);
            final boolean sur = interdit ? dans(px, y, pw, 20) : zone(px, y, pw, 20, () -> {
                clic();
                attelage = c;
            });
            PlayDriver.seen(c.nom, px, y, pw, 20, !interdit);
            final int f = interdit ? Palette.PAPER_DARK : pris ? Palette.GREEN_SOFT : sur ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
            plaque(px, y, px + pw, y + 20, f, pris ? Palette.GREEN : interdit ? Palette.EDGE : Palette.RULE, f);
            final String mot = larg(c.nom) + (c == Charrette.AUCUNE ? 0 : 15) <= pw - 6 ? c.nom : c == Charrette.CHARIOT ? "Chariot" : c.nom;
            final boolean icone = c != Charrette.AUCUNE && larg(mot) + 15 <= pw - 6;
            int tx = Math.round(px + (pw - larg(mot) - (icone ? 15 : 0)) / 2F);
            if (icone)
            {
                final ItemStack stack = objet(c);
                fondu(interdit ? 0.45F : 1, () -> objet(stack, Math.round(px + (pw - larg(mot) - 15) / 2F), y + 3, 13));
                tx += 15;
            }
            texte(Ui.fit(font, mot, pw - 4), Math.max(px + 2, tx), y + 6, interdit ? Palette.MUTED : Palette.INK);
            if (interdit)
            {
                icone("cadenas", px + pw - 10, y + 1, 8);
            }
            else if (n > 0 && c != Charrette.AUCUNE)
            {
                texte("×" + n, px + pw - 3 - larg("×" + n), y + 1, Palette.GREEN, false, false);
            }
            if (sur)
            {
                infobulle(interdit ? "Réservé aux chevaux de trait."
                  : c == Charrette.AUCUNE ? "Il part sans charrette."
                  : (n > 0 ? "Tu en as " + n + " : elle est attelée au départ." : "Achetée et attelée au départ.")
                    + " Un cheval attelé ne vient pas quand tu siffles." + (c == Charrette.CHARIOT ? " Réservé aux chevaux de trait." : ""));
            }
        }
    }

    /** Icon and word; the icon alone when it is too narrow. */
    private void geste(final Geste a, final int x, final int y, final int w, final boolean montant)
    {
        final boolean ok = a.pourquoi == null;
        final int gain = montant ? a.gain : 0;
        final boolean sur = ok ? zone(x, y, w, 20, a.action) : dans(x, y, w, 20);
        PlayDriver.seen(a.mot, x, y, w, 20, ok);
        final int f = !ok ? Palette.PAPER_DARK : sur ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
        final int lg = gain > 0 ? 8 + largPrix(gain) : 0;
        final int li = a.icone == null ? 0 : 18;
        final boolean mot = a.icone == null || larg(a.mot) + li + 4 + lg <= w - 6;
        plaque(x, y, x + w, y + 20, f, ok ? Palette.RULE : Palette.EDGE, f);
        int tx = Math.round(x + (w - (mot ? li + larg(a.mot) : 14) - lg) / 2F);
        if (a.icone != null)
        {
            icone(a.icone, tx, y + 3, 14);
            tx += 18;
        }
        if (mot)
        {
            texte(Ui.fit(font, a.mot, w - 4), Math.max(x + 2, tx), y + 6, ok ? Palette.INK : Palette.MUTED);
            tx += larg(a.mot) + 6;
        }
        if (gain > 0)
        {
            prix(gain, tx, y + 6, Palette.GREEN, false);
        }
        if (sur && (!ok || !mot))
        {
            infobulle(ok ? a.mot : a.pourquoi);
        }
    }

    // ------------------------------------------------------------------------------------------------ Its looks, its name

    private void style(final Vue vue)
    {
        final Race r = vue.race();
        final Style c = brouillon == null ? vue.style() : brouillon;
        final int w = Math.min(width - 12, 600);
        final int h = Math.min(height - 12, 300);
        final int[] f = fenetre(w, h, w > 380 ? "L'apparence de " + vue.nom() : "Son apparence", 0, this::retour);
        final int sw = Math.round(w * (w > 400 ? 0.5F : 0.44F));
        final int sx = f[0] + 6;
        final int sy = f[1] + 24;
        final int sh = h - 30;
        scene("scene", r, c, sx, sy, sw, sh, 12, false);
        ecriteau(c.appele(r), sx + sw / 2F, sy + sh - 20, Palette.GOLD_TEXT);
        final int rx = sx + sw + 8;
        final int rw = f[0] + w - 8 - rx;
        final int by = f[1] + h - 26 - (c.equals(vue.style()) ? 0 : partBanque(Ecuries.changement(vue.style(), c)));
        final int cy = onglets(rx, sy, rw);
        panneau(r, c, rx, cy, rw, by - 5 - cy, vue.style().armure(), this::saisir);
        if (c.equals(vue.style()))
        {
            bouton(rx, by, rw, 20, "Valider", true, "Tu n'as rien changé.", () -> {
            });
        }
        else
        {
            final int cout = Ecuries.changement(vue.style(), c);
            boutonPrix(rx, by, rw, 20, "Valider", cout, () -> {
                if (!attente)
                {
                    clic();
                    attente = true;
                    oublierRefus();
                    PacketDistributor.sendToServer(new EcurieActionPayload(etat.entity(), Action.STYLE, vue.id(), r.name(), c, cout));
                }
            });
        }
        refus(f[0] + 10, f[1] + h - 2, w - 20);
    }

    // ------------------------------------------------------------------------------------------------ Its sale

    private void vendre(final Vue vue)
    {
        final int[] souris = ouEstLaSouris();
        souris(false, 0, 0);
        fiche(vue);
        dessus(souris[0], souris[1]);

        final Race r = vue.race();
        final int gain = Ecuries.revente(r);
        final int w = Math.min(240, width - 24);
        final int hs = Mth.clamp(height - 130, 50, 90);
        final int h = 21 + hs + 52;
        final int x = (width - w) / 2;
        final int y = (height - h) / 2 + Math.round(12 * (1 - rebond(depuis() / 0.26F)));
        parchemin(x, y, x + w, y + h);
        centre("Revendre " + vue.nom() + " ?", x + w / 2F, y + 8, Palette.INK, true, false);
        final int sy = y + 23;
        plaque(x + 10, y + 21, x + w - 10, y + 21 + hs, 0xFF17110D, Palette.EDGE, 0xFF3A2A1E);
        stalle(x + 12, sy, w - 24, hs - 4, r.couleur, 0.4F, 0);
        decouper(x + 12, sy, w - 24, hs - 4, () -> cheval("vendre", r, vue.style(), x + 12, sy, w - 24, hs - 4, Pose.de(7, 46, haut(vue.style()), -1.05F)));
        centre("Tu ne le retrouveras pas.", x + w / 2F, y + 27 + hs, Palette.MUTED);

        final int by = y + h - 26;
        final int bw = (w - 24) / 2;
        final boolean sur = zone(x + 10, by, bw, 20, () -> {
            clic();
            envoyer(Action.REVENDRE, vue, 0);
        });
        PlayDriver.seen("Vendre", x + 10, by, bw, 20, true);
        final int fond = sur ? Palette.RED_SOFT : Palette.PAPER_LIGHT;
        final int tx = Math.round(x + 10 + (bw - larg("Vendre") - 8 - larg("+") - largPrix(gain)) / 2F);
        plaque(x + 10, by, x + 10 + bw, by + 20, fond, Palette.RED, fond);
        texte("Vendre", tx, by + 6, Palette.RED);
        texte("+", tx + larg("Vendre") + 6, by + 6, Palette.GREEN);
        prix(gain, tx + larg("Vendre") + 8 + larg("+"), by + 6, Palette.GREEN, false);
        bouton(x + 14 + bw, by, bw, 20, "Le garder", true, null, () -> {
            clic();
            retour();
        });
        refus(4, Math.min(height - 2, y + h + 18), width - 8);
    }
}
