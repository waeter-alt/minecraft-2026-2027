package fr.kodistan.interregne.client.hut.guerre;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.PlayDriver;
import fr.kodistan.interregne.client.hut.ClientDiplomacy;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Conseils;
import fr.kodistan.interregne.client.tutorial.conseils.Batiments;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.DiplomacySyncPayload;
import fr.kodistan.interregne.network.RivaleSyncPayload;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.tutorial.Rivale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * « Attaquer » a town: the soldiers to send, what the war brings and costs, and one button with the whole price inside. The
 * troops leave on that click; the window then becomes {@link MarcheScreen}.
 */
public final class AttaquerScreen extends EcranGuerre
{
    private static final String[] NOMS = { "Légionnaires", "Archères" };
    private static final int PAS = 16;
    private static final int ICONE = 10;
    private static final long REFUS_MS = 6000;
    private static final long REPONSE_MS = 5000;
    private static final int ROUGE_SURVOL = 0xFFBF3A3A;
    private static final int ROUGE_CLAIR = 0xFFD65A4C;
    private static final int ROUGE_TEXTE = 0xFFFFF3DC;

    static
    {
        // Registered with its own window: the course's table (Contenu) only holds those that were there before the tutorial
        Conseils.enregistrer(AttaquerScreen.class, (screen, ctx) -> Batiments.attaquer(ctx));
    }

    private final Troupe[] portraits = new Troupe[2];
    @Nullable
    private int[] choix;
    private boolean envoye;
    private long envoyeA;
    @Nullable
    private DiplomacySyncPayload syncEnvoi;
    @Nullable
    private String refus;
    private long refusA;

    private AttaquerScreen(final IColonyView ville, final DiplomacySyncPayload.Entry cible, @Nullable final Screen parent)
    {
        super(ville, cible.id(), Component.literal("Attaquer " + cible.name()), parent);
    }

    public static void ouvrir(final IColonyView ville, final DiplomacySyncPayload.Entry cible, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new AttaquerScreen(ville, cible, parent));
    }

    @Override
    String titreCourt()
    {
        return "Attaquer";
    }

    @Override
    protected void init()
    {
        super.init();
        for (int i = 0; i < 2; i++)
        {
            portraits[i] = portraits[i] != null ? portraits[i] : Troupe.de(i == 1, Troupe.niveau(ville, i == 1), false);
        }
    }

    @Override
    public void tick()
    {
        final DiplomacySyncPayload.Entry cible = entree();
        if (cible == null || cible.etat() == DiplomacySyncPayload.Etat.ALLIEE)
        {
            quitter();
            return;
        }
        if (cible.etat().guerre())
        {
            MarcheScreen.ouvrir(ville, cible, null);
            return;
        }
        if (envoye && (sync() != syncEnvoi || Util.getMillis() - envoyeA > REPONSE_MS))
        {
            envoye = false;
        }
        ClientDiplomacy.rafraichirSiEcheance(ville.getID());
        for (final Troupe portrait : portraits)
        {
            if (portrait != null)
            {
                portrait.tick();
            }
        }
    }

    /** The server's no, which goes to the chat behind this window. */
    private void refuser(final String texte)
    {
        refus = texte;
        refusA = Util.getMillis();
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Refus
    {
        @SubscribeEvent
        public static void onChat(final ClientChatReceivedEvent.System event)
        {
            if (Minecraft.getInstance().screen instanceof AttaquerScreen ecran && ecran.envoye && !event.isOverlay()
                  && TextColor.fromLegacyFormat(ChatFormatting.RED).equals(event.getMessage().getStyle().getColor()))
            {
                ecran.refuser(event.getMessage().getString());
            }
        }
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final DiplomacySyncPayload sync = sync();
        final DiplomacySyncPayload.Entry cible = entree();
        if (sync == null || cible == null)
        {
            return;
        }
        final boolean rivale = rivale(cible);
        final int[] max = { sync.legionAvailable(), sync.archersAvailable() };
        if (choix == null)
        {
            choix = max.clone();
        }
        choix[0] = Math.min(choix[0], max[0]);
        choix[1] = Math.min(choix[1], max[1]);

        final int boutonH = bouton(graphics, mouseX, mouseY, sync, cible, max, rivale);
        final int bas = enjeux(graphics, y0 + h - 6 - boutonH - 6, cible, rivale) - 6;

        // The two towns on either side, the soldiers between them
        final int haut = y0 + 26;
        final int place = bas - haut;
        final int colonne = Math.min(120, w / 4 - 8);
        final int carte = Math.min(130, (w - 16 - 2 * colonne - 12) / 2);
        final List<Component> moi = nom(ville.getName(), colonne);
        final List<Component> elle = nom(cible.name(), colonne);
        final int drapeau = Math.max(16, Math.min(colonne - 16, (place - 10 - 10 * Math.max(moi.size(), elle.size())) / 2));
        final int gauche = x0 + 6 + colonne / 2;
        final int droite = x0 + w - 6 - colonne / 2;
        Drapeau.grand(graphics, ClientDiplomacy.drapeau(ville.getID()), gauche, haut + 3, drapeau);
        Drapeau.grand(graphics, ClientDiplomacy.drapeau(autre), droite, haut + 3, drapeau);
        nom(graphics, moi, gauche, haut + 2 * drapeau + 9);
        nom(graphics, elle, droite, haut + 2 * drapeau + 9);
        final int cx = x0 + w / 2;
        soldats(graphics, mouseX, mouseY, cx - 3 - carte, haut, carte, place, 0, max[0], rivale ? Rivale.RENFORTS_LEGION.size() : 0);
        soldats(graphics, mouseX, mouseY, cx + 3, haut, carte, place, 1, max[1], rivale ? Rivale.RENFORTS_ARCHERES.size() : 0);
    }

    private void soldats(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int largeur, final int hauteur, final int genre,
      final int max, final int renforts)
    {
        Ui.card(graphics, x, y, largeur, hauteur, false, false, false);
        final int cx = x + largeur / 2;
        final boolean choisir = max > 0 || renforts == 0;
        final int texteH = 13 + (choisir ? 19 : 0) + (renforts > 0 ? 12 : 0);
        final int imageH = hauteur - texteH - 4;
        graphics.fill(x + 3, y + 3, x + largeur - 3, y + 3 + imageH, Palette.LEATHER);
        if (portraits[genre] != null)
        {
            graphics.enableScissor(x + 3, y + 3, x + largeur - 3, y + 3 + imageH);
            portraits[genre].dessiner(graphics, cx, y + imageH - 1, Math.round(imageH * 0.84F), Troupe.TROIS_QUARTS);
            if (choix[genre] + renforts == 0)
            {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.fill(x + 3, y + 3, x + largeur - 3, y + 3 + imageH, 0xB05C3A21);
                graphics.pose().popPose();
            }
            graphics.disableScissor();
        }
        int ty = y + imageH + 7;
        graphics.drawString(font, NOMS[genre], cx - font.width(NOMS[genre]) / 2, ty, Palette.INK, false);
        ty += 11;
        if (choisir)
        {
            bouton(graphics, mouseX, mouseY, x + 5, ty, PAS, PAS, "-", Ui.ButtonStyle.SECONDARY, choix[genre] > 0, () -> choix[genre]--);
            bouton(graphics, mouseX, mouseY, x + largeur - 5 - PAS, ty, PAS, PAS, "+", Ui.ButtonStyle.SECONDARY, choix[genre] < max, () -> choix[genre]++);
            final Component compte = gras(choix[genre] + "/" + max);
            graphics.drawString(font, compte, cx - font.width(compte) / 2, ty + 4, max == 0 ? Palette.MUTED : Palette.INK, false);
            ty += 19;
        }
        if (renforts > 0)
        {
            final String texte = "+" + renforts + " renforts";
            graphics.drawString(font, texte, cx - font.width(texte) / 2, ty + 1, Palette.GREEN, false);
        }
    }

    private record Enjeu(@Nullable Icon icone, int genre, String texte)
    {
        static final int OR = 0;
        static final int INFLUENCE = 1;
        static final int CAISSES = 2;
    }

    /** « Si tu gagnes » and « Si tu perds », side by side, ending at {@code bas}; against the rival nothing is lost. Returns their top. */
    private int enjeux(final GuiGraphics graphics, final int bas, final DiplomacySyncPayload.Entry cible, final boolean rivale)
    {
        final List<Enjeu> gains = new ArrayList<>();
        // The rival gives a fixed total: an attack that failed may have taken all of one
        if (!rivale || RivaleSyncPayload.lastReceived.couronnes() > 0)
        {
            gains.add(new Enjeu(null, Enjeu.OR, "Ses couronnes"));
        }
        if (!rivale || RivaleSyncPayload.lastReceived.caisses() > 0)
        {
            gains.add(new Enjeu(Icon.of(Crate.values()[0].item()), Enjeu.CAISSES, "Ses caisses"));
        }
        gains.add(new Enjeu(null, Enjeu.INFLUENCE, "+" + Config.WAR_VICTORY_INFLUENCE.get()));
        final int pourcent = Config.WAR_TRIBUTE_PERCENT.get();
        final List<Enjeu> pertes = List.of(new Enjeu(null, Enjeu.OR, (cible.tributSiPerdu() > 0 ? "-" : "") + Wallet.format(cible.tributSiPerdu()) + ", "
          + (pourcent == 25 ? "le quart" : pourcent + " %") + " de ton Trésor"));
        final int x = x0 + 8;
        final int largeur = rivale ? w - 16 : (w - 22) / 2;
        final int hauteur = 17 + 12 * (rivale ? lignes(gains, largeur) : Math.max(lignes(gains, largeur), lignes(pertes, largeur)));
        final int haut = bas - hauteur;
        enjeu(graphics, x, haut, largeur, hauteur, "Si tu gagnes", Palette.GREEN_SOFT, gains);
        if (!rivale)
        {
            enjeu(graphics, x0 + w - 8 - largeur, haut, largeur, hauteur, "Si tu perds", Palette.RED_SOFT, pertes);
        }
        return haut;
    }

    private int lignes(final List<Enjeu> enjeux, final int largeur)
    {
        return poser(null, 0, 0, largeur, enjeux);
    }

    private void enjeu(final GuiGraphics graphics, final int x, final int y, final int largeur, final int hauteur, final String titre, final int fond, final List<Enjeu> enjeux)
    {
        Ui.plate(graphics, x, y, x + largeur, y + hauteur, fond, Palette.EDGE, fond);
        graphics.drawString(font, gras(titre), x + 6, y + 4, Palette.INK, false);
        poser(graphics, x + 6, y + 15, largeur, enjeux);
    }

    /** Lays the stakes in rows, an icon before each; returns how many rows they take. */
    private int poser(@Nullable final GuiGraphics graphics, final int x, final int y, final int largeur, final List<Enjeu> enjeux)
    {
        final int place = largeur - 12;
        int px = 0;
        int rang = 0;
        for (final Enjeu enjeu : enjeux)
        {
            final List<FormattedCharSequence> lignes = new ArrayList<>(font.split(Component.literal(enjeu.texte()), place - ICONE - 3));
            final int pris = ICONE + 3 + lignes.stream().mapToInt(font::width).max().orElse(0);
            if (px > 0 && px + pris > place)
            {
                px = 0;
                rang++;
            }
            if (graphics != null)
            {
                final int ly = y + rang * 12;
                switch (enjeu.genre())
                {
                    case Enjeu.OR -> Ui.coinTight(graphics, x + px, ly - 1, ICONE);
                    case Enjeu.INFLUENCE -> Ui.influence(graphics, x + px, ly - 1, ICONE);
                    default -> enjeu.icone().draw(graphics, x + px, ly - 2, ICONE + 1);
                }
                for (int i = 0; i < lignes.size(); i++)
                {
                    graphics.drawString(font, lignes.get(i), x + px + ICONE + 3, ly + i * 10, Palette.INK, false);
                }
            }
            rang += lignes.size() - 1;
            px += pris + 10;
        }
        return rang + 1;
    }

    /** What keeps the troops home besides the price, or null. */
    @Nullable
    private String empechement(final DiplomacySyncPayload sync, final DiplomacySyncPayload.Entry cible, final int[] max, final boolean rivale)
    {
        if (refus != null && Util.getMillis() - refusA < REFUS_MS)
        {
            return refus;
        }
        if (!Membership.isMember(ville, minecraft.player))
        {
            return "Réservé aux membres de la ville";
        }
        if (rivale)
        {
            return ClientTutorial.phaseRivale() == RivaleSyncPayload.VENGEANCE ? null : "Repousse d'abord son attaque";
        }
        final int bouclier = ClientDiplomacy.bouclier(ville.getID(), cible);
        if (bouclier > 0)
        {
            return "Protégée encore " + ClientDiplomacy.duree(bouclier);
        }
        for (final DiplomacySyncPayload.Entry autre : sync.entries())
        {
            if (autre.etat().guerre() && autre.attaquante())
            {
                return "Tes troupes attaquent déjà " + autre.name();
            }
        }
        return max[0] + max[1] == 0 ? "Aucun garde : achète-en à l'Académie de combat ou à l'Archerie"
                 : choix[0] + choix[1] == 0 ? "Choisis des troupes" : null;
    }

    /** The one button, what it takes inside; returns its height. */
    private int bouton(final GuiGraphics graphics, final int mouseX, final int mouseY, final DiplomacySyncPayload sync, final DiplomacySyncPayload.Entry cible, final int[] max,
      final boolean rivale)
    {
        final String non = empechement(sync, cible, max, rivale);
        final long influence = ClientDiplomacy.influence(sync);
        final long argent = ClientDiplomacy.argent(sync);
        final boolean manqueInfluence = influence < cible.prixInfluence();
        final boolean manqueOr = argent < cible.prixRoute();
        final boolean actif = non == null && !manqueInfluence && !manqueOr && !envoye;
        final int revanche = ClientDiplomacy.revanche(ville.getID(), cible);

        final Component verbe;
        if (non != null)
        {
            verbe = Component.literal(non);
        }
        else if (revanche > 0 && cible.prixInfluence() == 0 && cible.prixRoute() == 0)
        {
            verbe = gras("Attaquer gratuitement : " + ClientDiplomacy.duree(revanche));
        }
        else
        {
            verbe = gras("Attaquer");
        }
        final Component etoiles = non != null || cible.prixInfluence() <= 0 ? null : gras(prix(influence, cible.prixInfluence()));
        final Component pieces = non != null || cible.prixRoute() <= 0 ? null : gras(prix(argent, cible.prixRoute()));
        final List<FormattedCharSequence> lignes = font.split(verbe, w - 32);
        final int texteW = lignes.stream().mapToInt(font::width).max().orElse(0);
        final int contenu = texteW + (etoiles == null ? 0 : 10 + ICONE + 3 + font.width(etoiles)) + (pieces == null ? 0 : 10 + ICONE + 3 + font.width(pieces));
        final int bw = Math.min(w - 16, Math.max(150, contenu + 20));
        final int bh = 10 + 10 * lignes.size();
        final int bx = x0 + (w - bw) / 2;
        final int by = y0 + h - 6 - bh;
        final boolean survol = Ui.inside(mouseX, mouseY, bx, by, bw, bh);

        PlayDriver.seen("Attaquer", bx, by, bw, bh, actif);
        final int fond = !actif ? Palette.PAPER_DARK : survol ? ROUGE_SURVOL : Palette.RED;
        Ui.plate(graphics, bx, by, bx + bw, by + bh, fond, Palette.EDGE, actif ? ROUGE_CLAIR : fond);
        final int encre = actif ? ROUGE_TEXTE : non != null && !envoye ? Palette.RED : Palette.MUTED;
        int x = bx + (bw - contenu) / 2;
        final int ty = by + 6;
        for (int i = 0; i < lignes.size(); i++)
        {
            graphics.drawString(font, lignes.get(i), x + (texteW - font.width(lignes.get(i))) / 2, ty + i * 10, encre, false);
        }
        x += texteW + 10;
        if (etoiles != null)
        {
            Ui.influence(graphics, x, ty - 1, ICONE);
            graphics.drawString(font, etoiles, x + ICONE + 3, ty, manqueInfluence ? Palette.RED : encre, false);
            x += ICONE + 3 + font.width(etoiles) + 10;
        }
        if (pieces != null)
        {
            Ui.coinTight(graphics, x, ty - 1, ICONE);
            graphics.drawString(font, pieces, x + ICONE + 3, ty, manqueOr ? Palette.RED : encre, false);
        }
        if (actif)
        {
            zones.add(new Zone(bx, by, bw, bh, () -> {
                envoye = true;
                envoyeA = Util.getMillis();
                syncEnvoi = sync;
                refus = null;
                ClientDiplomacy.attaquer(ville.getID(), cible, choix[0], choix[1]);
            }));
        }
        if (survol && non == null)
        {
            if (manqueInfluence || manqueOr)
            {
                bulle((manqueInfluence ? "Il manque " + (cible.prixInfluence() - influence) + " Influence à la ville." : "")
                  + (manqueInfluence && manqueOr ? "\n" : "")
                  + (manqueOr ? "Il manque " + Wallet.couronnes(cible.prixRoute() - argent, null) + " pour la route (Trésor et couronnes sur toi)." : ""));
            }
            else if (pieces != null)
            {
                bulle(Wallet.couronnes(cible.prixRoute(), null) + " pour bâtir la route jusqu'à elle.");
            }
        }
        if (rivale)
        {
            Anchors.mark(Anchors.ATTAQUER_VALIDER, bx, by, bw, bh);
        }
        return bh;
    }

    private static String prix(final long avoir, final long cout)
    {
        return avoir >= cout ? Wallet.format(cout) : Wallet.format(avoir) + "/" + Wallet.format(cout);
    }
}
