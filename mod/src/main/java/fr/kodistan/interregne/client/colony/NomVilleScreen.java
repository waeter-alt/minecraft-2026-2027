package fr.kodistan.interregne.client.colony;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.network.messages.server.PickupBlockMessage;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.catalogue.ChoixStyle;
import fr.kodistan.interregne.client.catalogue.StyleScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentField;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Our window to found a town, instead of MineColonies' « Convention de règlement » (conception 4, moment 6): one question,
 * an empty field ready for typing, « Fonder la ville » greyed (« Écris un nom ») while it is empty, Enter founds. It sends
 * MineColonies' own {@link CreateColonyMessage}, with the style the player chose ({@link ChoixStyle}) said explicitly.
 * <p>
 * The same window says why a spot is refused, in one plain sentence, with « Choisir un autre endroit »: the town hall's
 * block is picked up (MineColonies' {@link PickupBlockMessage}) and the build mode takes it again, following the mouse.
 * <p>
 * It opens over the build mode's view and gives it back once the town is founded: the player watches his town hall go up.
 * Closed over the view, it gives the ghost back where it was set down; closed in the game, it leaves the block in place: a right
 * click on it asks the server again and this window comes back.
 */
public final class NomVilleScreen extends ParchmentScreen
{
    private static final int MAX_NAME = 32;
    private static final int WIDTH = 260;
    private static final int FIELD_H = 16;
    /** MineColonies names a neighbour only when it is closer than this, in blocks. */
    private static final int NEIGHBOUR_RANGE = 1000;

    private final BlockPos pos;
    private final String voisin;
    private final int distanceVoisin;
    /** The refusal's sentence; null for a founding. */
    @Nullable
    private final String refus;
    @Nullable
    private ParchmentField champ;
    private String saisie = "";
    private boolean envoye;
    /** The town hall stands in ruins and is taken over, instead of a new one. */
    private boolean reprise;

    private NomVilleScreen(final Component title, final BlockPos pos, final String voisin, final int distanceVoisin, @Nullable final String refus)
    {
        super(title, null);
        this.pos = pos;
        this.voisin = voisin == null ? "" : voisin;
        this.distanceVoisin = distanceVoisin;
        this.refus = refus;
    }

    /**
     * A new town on the town hall at {@code pos}; MineColonies' closest town and its distance in blocks.
     */
    public static void fondation(final BlockPos pos, final String voisin, final int distanceVoisin)
    {
        if (ChoixStyle.doitChoisir())
        {
            // A town hall he did not set down through the build mode (a friend's, or a block in creative): the town founded here
            // would take the style Structurize drew at random
            Minecraft.getInstance().setScreen(StyleScreen.premierChoix(() -> fondation(pos, voisin, distanceVoisin)));
            return;
        }
        Minecraft.getInstance().setScreen(new NomVilleScreen(Component.literal("Fonde ta ville"), pos, voisin, distanceVoisin, null));
    }

    /**
     * The ruined town hall at {@code pos} becomes the player's: the same window, the ruins keep their style.
     */
    public static void reprise(final BlockPos pos, final String voisin, final int distanceVoisin)
    {
        final NomVilleScreen screen = new NomVilleScreen(Component.literal("Reprends cette ville"), pos, voisin, distanceVoisin, null);
        screen.reprise = true;
        Minecraft.getInstance().setScreen(screen);
    }

    /**
     * A second town hall set down by a player who already has a town: he takes the block back.
     */
    public static void dejaUneVille(final BlockPos pos, final String ville)
    {
        Minecraft.getInstance().setScreen(new QuestionScreen("Pas ici", "Tu as déjà une ville : " + ville + ".", "Reprendre le bloc",
          () -> new PickupBlockMessage(pos).sendToServer()));
    }

    /**
     * The spot at {@code pos} is refused, for the reason MineColonies gave (a translation key and its distance).
     */
    public static void refus(final BlockPos pos, @Nullable final Component raison)
    {
        String cle = "";
        Object[] args = new Object[0];
        if (raison != null && raison.getContents() instanceof TranslatableContents translatable)
        {
            cle = translatable.getKey();
            args = translatable.getArgs();
        }
        Minecraft.getInstance().setScreen(new NomVilleScreen(Component.literal("Pas ici"), pos, "", Integer.MAX_VALUE, RefusFondation.phrase(cle, args)));
    }

    /** For UiShot: the founding window, empty or with a name typed. */
    public static NomVilleScreen pourUiShot(final String nom)
    {
        final NomVilleScreen screen = new NomVilleScreen(Component.literal("Fonde ta ville"), BlockPos.ZERO, "Brumeval", 240, null);
        screen.saisie = nom;
        return screen;
    }

    /** For UiShot: the refusal window. */
    public static NomVilleScreen refusPourUiShot(final String cle, final int distance)
    {
        return new NomVilleScreen(Component.literal("Pas ici"), BlockPos.ZERO, "", Integer.MAX_VALUE, RefusFondation.phrase(cle, distance));
    }

    private boolean fondation()
    {
        return refus == null;
    }

    @Override
    protected boolean showWallet()
    {
        return false;
    }

    @Override
    protected void init()
    {
        super.init();
        w = Math.min(width - 16, WIDTH);
        h = Math.min(height - 16, contentHeight());
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
        if (fondation())
        {
            if (champ != null)
            {
                saisie = champ.getValue();
            }
            champ = new ParchmentField(font, x0 + 12, fieldY(), w - 24, FIELD_H, Component.literal("Le nom de ta ville"));
            champ.setMaxLength(MAX_NAME);
            champ.setValue(saisie);
            champ.moveCursorToEnd(false);
            champ.setHighlightPos(0);
            addWidget(champ);
            setInitialFocus(champ);
        }
    }

    private int contentHeight()
    {
        if (!fondation())
        {
            return HEADER + 8 + font.split(Component.literal(refus), WIDTH - 24).size() * 10 + 10 + Ui.BUTTON_H + 10;
        }
        return HEADER + 8 + FIELD_H + 6 + (voisinConnu() ? font.split(Component.literal(voisinTexte()), WIDTH - 24).size() * 10 : 0) + 8 + Ui.BUTTON_H + 10;
    }

    private int fieldY()
    {
        return y0 + HEADER + 8;
    }

    private boolean voisinConnu()
    {
        return !voisin.isEmpty() && distanceVoisin < NEIGHBOUR_RANGE;
    }

    private String voisinTexte()
    {
        return "Ville la plus proche : " + voisin + ", à " + distanceVoisin + " blocs.";
    }

    private String nom()
    {
        return champ == null ? saisie.strip() : champ.getValue().strip();
    }

    private String boutonTexte()
    {
        if (!fondation())
        {
            return "Choisir un autre endroit";
        }
        return nom().isEmpty() ? "Écris un nom" : reprise ? "Reprendre la ville" : "Fonder la ville";
    }

    /** {x, y, width}: the one button, centred at the bottom. */
    private int[] bouton()
    {
        final int bw = Math.min(w - 24, Math.max(font.width("Reprendre la ville"), font.width(boutonTexte())) + 32);
        return new int[] {x0 + (w - bw) / 2, y0 + h - 10 - Ui.BUTTON_H, bw};
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int x = x0 + 12;
        final int width = w - 24;
        int y = y0 + HEADER + 8;
        final int[] b = bouton();
        if (!fondation())
        {
            Ui.wrapped(graphics, font, Component.literal(refus), x, y, width, Palette.INK, 10);
            Ui.button(graphics, font, b[0], b[1], b[2], Ui.BUTTON_H, boutonTexte(), Ui.ButtonStyle.PRIMARY, true, Ui.inside(mouseX, mouseY, b[0], b[1], b[2], Ui.BUTTON_H));
            return;
        }
        if (champ != null)
        {
            champ.render(graphics, mouseX, mouseY, 0);
            Anchors.mark(Anchors.TOWN_NAME_FIELD, champ.getX(), champ.getY(), champ.getWidth(), champ.getHeight());
        }
        y = fieldY() + FIELD_H + 6;
        if (voisinConnu())
        {
            Ui.wrapped(graphics, font, Component.literal(voisinTexte()), x, y, width, Palette.MUTED, 10);
        }
        final boolean pret = !nom().isEmpty();
        Ui.button(graphics, font, b[0], b[1], b[2], Ui.BUTTON_H, boutonTexte(), Ui.ButtonStyle.PRIMARY, pret, pret && Ui.inside(mouseX, mouseY, b[0], b[1], b[2], Ui.BUTTON_H));
        Anchors.mark(Anchors.TOWN_NAME_CONFIRM, b[0], b[1], b[2], Ui.BUTTON_H);
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        final int[] b = bouton();
        if (!Ui.inside(mouseX, mouseY, b[0], b[1], b[2], Ui.BUTTON_H))
        {
            return false;
        }
        if (fondation())
        {
            fonder();
        }
        else
        {
            autreEndroit();
        }
        return true;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        if (fondation() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER))
        {
            fonder();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Closed without an answer: out of the build mode's view too, nothing goes up there. */
    @Override
    public void onClose()
    {
        if (BuildMode.active())
        {
            // Opened over the view: only Escape in the view itself leaves it (retour R7 de Duncan)
            if (fondation() && BuildMode.renoncer())
            {
                new PickupBlockMessage(pos).sendToServer();
                return;
            }
            autreEndroit();
            return;
        }
        super.onClose();
    }

    private void fonder()
    {
        final String nom = nom();
        if (nom.isEmpty() || envoye || minecraft == null || minecraft.level == null || minecraft.player == null)
        {
            return;
        }
        final String pack = ChoixStyle.packDeFondation();
        final String chemin = minecraft.level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut && hut.getBlueprintPath() != null ? hut.getBlueprintPath() : "";
        envoye = true;
        new CreateColonyMessage(pos, reprise, nom, pack == null ? "" : pack, chemin).sendToServer();
        minecraft.level.playSound(minecraft.player, minecraft.player.blockPosition(), SoundEvents.CAMPFIRE_CRACKLE, SoundSource.AMBIENT, 2.5F, 0.8F);
        BuildMode.fermerFenetre();
    }

    private void autreEndroit()
    {
        if (minecraft == null || minecraft.level == null)
        {
            return;
        }
        final Block block = minecraft.level.getBlockState(pos).getBlock();
        new PickupBlockMessage(pos).sendToServer();
        if (!BuildMode.active())
        {
            onClose();
        }
        if (block instanceof AbstractBlockHut<?>)
        {
            BuildMode.openFor(block, pos, false);
        }
        else
        {
            BuildMode.open();
        }
    }
}
