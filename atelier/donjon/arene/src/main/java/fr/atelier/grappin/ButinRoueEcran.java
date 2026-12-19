// [claude-build] La roue du butin, facon « case opening » : 5 bandes empilees (une par objet gagne, Butin.OBJETS ; Luca 2026-12-19 :
// « rajoute 4 autres lignes »), chacune defile de droite a gauche sous un repere central, ralentit et s'arrete sur son objet, l'une apres
// l'autre ; chaque case est encadree de la couleur de sa rarete (ButinLogique), un clic sonne a chaque case qui passe le
// repere, et l'objet gagne s'illumine a l'arret. Aucun texte. La bande est tiree a chaque ouverture (hasard du client, poids des raretes) et
// l'arret tombe a un endroit different de la case gagnante a chaque fois. Espace passe : les lignes s'arretent d'un coup, puis espace ou un clic ferme ;
// elle se ferme seule apres le dernier arret.
// Ecran de Gacha Addiction (BasicGachaScreen) : il le cree a reception du tirage (OpenGachaScreenPayload) puis lui passe l'objet gagne.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import xiaojin.gachaaddiction.api.ItemStackEntry;
import xiaojin.gachaaddiction.client.gui.screen.BasicGachaScreen;

import fr.atelier.grappin.ButinLogique.Rarete;

public class ButinRoueEcran extends BasicGachaScreen {
    /** Cases d'une bande, et place de la case gagnante (assez loin pour que la bande file longtemps). */
    private static final int CASES = 70, GAGNANTE = 60;
    /** Duree du defilement de la premiere ligne, ecart entre deux arrets, puis temps des objets montres avant de fermer, en secondes. */
    private static final float DUREE = 4.5F, ECART = 0.8F, APRES = 3.0F;

    /** Une ligne : sa bande, son objet et l'endroit ou elle s'arrete dans la case gagnante (-0.4 a 0.4 case). */
    private static final class Ligne {
        final List<ItemStack> bande = new ArrayList<>();
        ItemStack gagne = ItemStack.EMPTY;
        float decalage;
        boolean revelee;
    }

    private final Random hasard = new Random();
    private final List<Ligne> lignes = new ArrayList<>();
    private long debut = -1;
    private float avance;                   // secondes sautees par la touche espace
    private int derniereCase = -1;

    public ButinRoueEcran(Screen ancien, List<ResourceLocation> tables, List<ItemStackEntry> objets) {
        super(Component.empty(), ancien, tables, objets);
    }

    /** La fin du defilement de la ligne i (la derniere : 4,5 + 4 x 0,8 = 7,7 s ; ButinDisparition.DELAI attend apres). */
    static float arret(int i) {
        return DUREE + ECART * i;
    }

    @Override
    public void updateRewards(NonNullList<ItemStack> recompenses) {
        if (debut >= 0 || recompenses.isEmpty()) {
            return;
        }
        int total = itemStackEntries.stream().mapToInt(ItemStackEntry::weight).sum();
        lignes.clear();
        for (ItemStack r : recompenses) {
            Ligne l = new Ligne();
            l.gagne = r.copy();                                // garde la quantite (lot de minerais)
            for (int i = 0; i < CASES; i++) {
                l.bande.add(i == GAGNANTE ? l.gagne : remplissage(total, l.gagne));
            }
            l.decalage = (hasard.nextFloat() - 0.5F) * 0.8F;
            lignes.add(l);
        }
        debut = net.minecraft.Util.getMillis();
    }

    private ItemStack remplissage(int total, ItemStack sinon) {
        if (total > 0) {
            int t = hasard.nextInt(total);
            for (ItemStackEntry e : itemStackEntries) {
                t -= e.weight();
                if (t < 0) {
                    return e.stack().copy();
                }
            }
        }
        return sinon;
    }

    @Override
    protected void refreshWidgets() {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** La position de la bande (en cases) a l'instant t : demarrage vif, freinage long (cubique), arret pile a la duree donnee. */
    static float position(float t, float duree, float arrivee) {
        float p = Mth.clamp(t / duree, 0.0F, 1.0F);
        float freine = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
        return arrivee * freine;
    }

    private float temps() {
        return (net.minecraft.Util.getMillis() - debut) / 1000.0F + avance;
    }

    private float fin() {
        return arret(Math.max(0, lignes.size() - 1));
    }

    @Override
    public void tick() {
        if (debut >= 0 && temps() > fin() + APRES) {
            onClose();
        }
    }

    /** Pendant le defilement, passe a la fin ; apres, ferme. */
    private void passer() {
        if (debut < 0) {
            return;
        }
        float t = temps();
        if (t < fin()) {
            avance += fin() - t;
        } else {
            onClose();
        }
    }

    @Override
    public boolean keyPressed(int touche, int scan, int modificateurs) {
        if (touche == GLFW.GLFW_KEY_SPACE) {
            passer();
            return true;
        }
        return super.keyPressed(touche, scan, modificateurs);
    }

    @Override
    public boolean mouseClicked(double x, double y, int bouton) {
        if (debut >= 0 && temps() > fin()) {
            onClose();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int sx, int sy, float partiel) {
        renderTransparentBackground(g);
        if (debut < 0 || lignes.isEmpty()) {
            return;
        }
        float t = temps();
        int n = lignes.size();
        // une case : 9 visibles en largeur, et les 5 lignes tiennent en hauteur (petite fenetre comprise)
        int cote = Math.max(16, Math.min(48, Math.min(width / 9, (height - 16) / n - 8)));
        int pas = cote + 8;
        int cx = width / 2;
        int haut = height / 2 - (pas * n) / 2;
        int largeur = cote * 9 + 8;
        g.fill(cx - largeur / 2 - 3, haut - 6, cx + largeur / 2 + 3, haut + pas * n - 2, 0xE0101014);
        int premiereEnMouvement = -1;
        for (int k = 0; k < n; k++) {
            Ligne l = lignes.get(k);
            float duree = arret(k);
            float pos = position(t, duree, GAGNANTE + l.decalage);
            boolean arretee = t >= duree;
            if (!arretee && premiereEnMouvement < 0) {
                premiereEnMouvement = k;
                sonsDefilement(pos);
            }
            int cy = haut + k * pas + cote / 2;
            ligne(g, l, pos, arretee, cx, cy, cote, largeur, t);
            if (arretee && !l.revelee) {
                l.revelee = true;
                Rarete r = Butin.rarete(l.gagne);
                float hauteur = r == null ? 1.0F : 0.85F + 0.12F * r.ordinal();
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(BruitagesRacines.BUTIN_REVELE.get(), hauteur, 1.0F));
            }
        }
        // le repere : une ligne doree sur toute la hauteur, et deux pointes
        int bas = haut + pas * n - 8;
        g.fill(cx - 1, haut - 4, cx + 1, bas + 4, 0xFFFFD34D);
        for (int k = 0; k < 5; k++) {
            g.fill(cx - 5 + k, haut - 8 + k, cx + 5 - k, haut - 7 + k, 0xFFFFD34D);
            g.fill(cx - 5 + k, bas + 7 - k, cx + 5 - k, bas + 8 - k, 0xFFFFD34D);
        }
    }

    private void ligne(GuiGraphics g, Ligne l, float pos, boolean arretee, int cx, int cy, int cote, int largeur, float t) {
        g.enableScissor(cx - largeur / 2, cy - cote / 2 - 2, cx + largeur / 2, cy + cote / 2 + 2);
        int premiere = Math.max(0, (int) Math.floor(pos) - 6);
        for (int i = premiere; i < Math.min(l.bande.size(), premiere + 13); i++) {
            float dx = (i - pos) * cote;                      // le repere est au milieu de la case « pos »
            int x0 = Math.round(cx + dx - cote / 2.0F) + 2, y0 = cy - cote / 2;
            ItemStack o = l.bande.get(i);
            Rarete r = Butin.rarete(o);
            int couleur = r == null ? 0x9A9A9A : r.couleur;
            boolean gagnante = arretee && i == GAGNANTE;
            int bord = Math.max(2, cote / 11);
            g.fill(x0, y0, x0 + cote - 4, y0 + cote, 0xFF000000 | assombrir(couleur, gagnante ? 0.6F : 0.22F));
            g.fill(x0, y0 + cote - bord, x0 + cote - 4, y0 + cote, 0xFF000000 | couleur);   // la bande de couleur, en bas
            if (gagnante) {
                int lueur = (int) (128 + 127 * Math.sin(t * 6));
                g.renderOutline(x0 - 1, y0 - 1, cote - 2, cote + 2, (lueur << 24) | couleur);
            }
            var pose = g.pose();
            pose.pushPose();
            float echelle = Math.max(1.0F, (cote - 12) / 16.0F);
            pose.translate(x0 + (cote - 4) / 2.0F - 8 * echelle, y0 + (cote - bord) / 2.0F - 8 * echelle, 0);
            pose.scale(echelle, echelle, 1);
            g.renderItem(o, 0, 0);
            g.renderItemDecorations(font, o, 0, 0);          // la quantite d'un lot de minerais
            pose.popPose();
        }
        g.disableScissor();
    }

    /** Un clic par case qui passe le repere sur la premiere ligne encore en mouvement (plus aigu quand elle ralentit). */
    private void sonsDefilement(float pos) {
        int caseRepere = (int) Math.floor(pos + 0.5F);
        if (caseRepere != derniereCase) {
            if (derniereCase >= 0 && caseRepere > derniereCase) {
                float hauteur = 0.9F + 0.5F * (caseRepere / (float) GAGNANTE);
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(BruitagesRacines.BUTIN_CLIC.get(), hauteur, 0.5F));
            }
            derniereCase = caseRepere;
        }
    }

    private static int assombrir(int rgb, float f) {
        int r = (int) (((rgb >> 16) & 0xFF) * f), v = (int) (((rgb >> 8) & 0xFF) * f), b = (int) ((rgb & 0xFF) * f);
        return (r << 16) | (v << 8) | b;
    }
}
