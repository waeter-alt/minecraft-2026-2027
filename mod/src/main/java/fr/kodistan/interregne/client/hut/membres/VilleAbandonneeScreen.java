package fr.kodistan.interregne.client.hut.membres;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.politics.membres.AbandonPaquets;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * What a player sees when he clicks the town hall of an abandoned town (lot 4 of tuto-suite), instead of MineColonies'
 * refusal in the chat: the town's name, « Ville abandonnée », what anyone may do there, and « Revendiquer la ville »,
 * greyed with its reason when he already has a town or is in his 24 h of waiting. A parchment like the members' modals.
 */
public final class VilleAbandonneeScreen extends Screen
{
    private static final ResourceLocation REGION = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_region.png");
    private static final ResourceLocation COIN = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_coin.png");
    public static final String REVENDIQUER = "Revendiquer la ville";

    private final AbandonPaquets.Ouvrir ville;
    private final ItemStack banniere;
    /** The server's last no to a claim, shown instead of the reason sent at opening. */
    private String refusServeur = "";
    private boolean envoye;

    // Where the buttons were drawn this frame
    private int fx, rx, by, fw, rw;

    public VilleAbandonneeScreen(final AbandonPaquets.Ouvrir ville)
    {
        super(Component.literal(ville.nom()));
        this.ville = ville;
        this.banniere = banniere(ville.ville());
    }

    private static ItemStack banniere(final int id)
    {
        final ItemStack banner = Banniere.de("");
        final IColonyView view = IColonyManager.getInstance().getColonyView(id, Level.OVERWORLD);
        if (view != null && view.getColonyFlag() != null)
        {
            final ItemStack own = new ItemStack(Items.WHITE_BANNER);
            own.set(DataComponents.BANNER_PATTERNS, view.getColonyFlag());
            return own;
        }
        return banner;
    }

    /** The server answered the claim: done, the notice says the rest; refused, the reason shows. */
    public void reponse(final AbandonPaquets.Reponse r)
    {
        envoye = false;
        if (r.ok())
        {
            onClose();
        }
        else
        {
            refusServeur = r.refus();
        }
    }

    public int villeId()
    {
        return ville.ville();
    }

    private String refus()
    {
        return refusServeur.isEmpty() ? ville.refus() : refusServeur;
    }

    private List<Confirmation.Ligne> lignes()
    {
        return List.of(
          new Confirmation.Ligne(Icon.of(Items.CHEST), "Ses huttes et ses coffres sont ouverts à tous."),
          new Confirmation.Ligne(Icon.texture(COIN, 16), "Son trésor, " + Wallet.format(ville.tresor()) + " couronnes, est à qui le prend."),
          new Confirmation.Ligne(Icon.of(Items.IRON_SWORD), "Ses habitants restent, ses gardes ne défendent plus rien."),
          new Confirmation.Ligne(Icon.texture(REGION, 16), "Un joueur sans ville peut la revendiquer et la diriger."));
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick)
    {
        super.render(g, mouseX, mouseY, partialTick);
        final int w = Math.min(250, width - 16);
        // Short windows (big GUI scale): smaller rows, the icons shrink with them
        final boolean serre = height < 230;
        final int icone = serre ? 10 : 16;
        final int tx = serre ? 28 : 36;
        final List<Confirmation.Ligne> lignes = lignes();
        final List<List<FormattedCharSequence>> textes = new ArrayList<>();
        final int[] hl = new int[lignes.size()];
        int somme = 0;
        for (int i = 0; i < hl.length; i++)
        {
            textes.add(font.split(Component.literal(lignes.get(i).texte()), w - tx - 10));
            hl[i] = Math.max(serre ? 12 : 20, textes.get(i).size() * 10 + (serre ? 2 : 4));
            somme += hl[i];
        }
        final String refus = refus();
        final List<FormattedCharSequence> raison = refus.isEmpty() ? List.of() : font.split(Component.literal(refus), w - 24);
        final List<FormattedCharSequence> titre = font.split(Component.literal(ville.nom()).withStyle(ChatFormatting.BOLD), w - 24 - 24);
        final int haut = serre ? 7 : 10;
        final int h = haut + Math.max(serre ? 20 : 26, titre.size() * 10 + 12) + 12 + (serre ? 2 : 6) + somme + (serre ? 4 : 6) + raison.size() * 10
                        + (raison.isEmpty() ? 0 : 3) + 18 + (serre ? 6 : 9);
        final int x = (width - w) / 2;
        final int y = Math.max(2, (height - h) / 2);

        Dessin.parchemin(g, x, y, x + w, y + h, false);
        g.fill(x + 3, y + 2, x + w - 3, y + 4, Palette.RED);

        // The town's banner, its name, « Ville abandonnée »
        int cy = y + haut;
        final int blocTitre = Math.max(serre ? 20 : 26, titre.size() * 10 + 12);
        final int largeurTitre = titre.stream().mapToInt(font::width).max().orElse(0);
        final int bloc = 20 + 4 + largeurTitre;
        final int bx0 = x + (w - bloc) / 2;
        Icon.of(banniere).draw(g, bx0, cy + (blocTitre - 20) / 2, 20);
        int ty = cy + (blocTitre - (titre.size() * 10 + 12)) / 2 + 1;
        for (final FormattedCharSequence l : titre)
        {
            g.drawString(font, l, bx0 + 24, ty, Palette.INK, false);
            ty += 10;
        }
        Ui.chip(g, font, bx0 + 24, ty + 1, "Ville abandonnée", Ui.State.BAD);
        cy += blocTitre;
        final String chiffres = "Niveau " + Math.max(1, ville.niveau()) + " · " + ville.habitants() + (ville.habitants() > 1 ? " habitants" : " habitant");
        g.drawString(font, chiffres, x + (w - font.width(chiffres)) / 2, cy + 1, Palette.MUTED, false);
        cy += 12;
        g.fill(x + 12, cy + (serre ? 0 : 2), x + w - 12, cy + (serre ? 1 : 3), Palette.RULE);
        cy += serre ? 2 : 6;

        // What anyone may do there
        for (int i = 0; i < hl.length; i++)
        {
            lignes.get(i).icone().draw(g, x + 12, cy + (hl[i] - icone) / 2, icone);
            int ly = cy + (hl[i] - textes.get(i).size() * 10) / 2 + 1;
            for (final FormattedCharSequence l : textes.get(i))
            {
                g.drawString(font, l, x + tx, ly, Palette.INK, false);
                ly += 10;
            }
            cy += hl[i];
        }
        cy += serre ? 4 : 6;
        for (final FormattedCharSequence l : raison)
        {
            g.drawString(font, l, x + (w - font.width(l)) / 2, cy, refusServeur.isEmpty() ? Palette.AMBER_TEXT : Palette.RED, false);
            cy += 10;
        }
        if (!raison.isEmpty())
        {
            cy += 3;
        }

        // « Fermer » on the left, the claim on the right
        by = cy;
        rw = Math.max(font.width(REVENDIQUER) + 16, (w - 24) * 3 / 5);
        fw = w - 24 - 4 - rw;
        fx = x + 12;
        rx = fx + fw + 4;
        Ui.button(g, font, fx, by, fw, 18, "Fermer", Ui.ButtonStyle.SECONDARY, true, Ui.inside(mouseX, mouseY, fx, by, fw, 18));
        Ui.button(g, font, rx, by, rw, 18, REVENDIQUER, Ui.ButtonStyle.PRIMARY, refus.isEmpty() && !envoye, Ui.inside(mouseX, mouseY, rx, by, rw, 18));
    }

    @Override
    public void renderBackground(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick)
    {
        g.fill(0, 0, width, height, 0x99000000);
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0 && Ui.inside(mouseX, mouseY, fx, by, fw, 18))
        {
            clic();
            onClose();
            return true;
        }
        if (button == 0 && Ui.inside(mouseX, mouseY, rx, by, rw, 18) && refus().isEmpty() && !envoye)
        {
            clic();
            envoye = true;
            PacketDistributor.sendToServer(new AbandonPaquets.Revendiquer(ville.ville()));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static void clic()
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
