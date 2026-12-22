package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.kodistan.interregne.client.ecurie.ExpositionClient;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.ecurie.EcurieAncres;
import fr.kodistan.interregne.ecurie.EcurieOuvrirPayload;
import fr.kodistan.interregne.ecurie.EcurieService;
import fr.kodistan.interregne.ecurie.Ecuries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The town's Écurie in its hut window: how many horses the player has against the places of this level, what the level
 * brings (the tiles of the boxes' window), and the boxes themselves, opened only standing at the Écurie, like the server
 * wants ({@link EcurieService#ecurieAPortee}).
 */
final class EcurieBody implements HutBody
{
    private static final String ICY = "icys-better-horses";
    private static final String LOIN = "Approche-toi de ton écurie";
    /** The building's height above its hut block, for the reach: the hay loft is upstairs. */
    private static final int HAUTEUR = 10;

    /** UiShot: the horses owned and whether the player stands too far, never asked of the world, for one window. */
    @Nullable
    private static Integer totalFige;
    @Nullable
    private static Boolean loinFige;
    /** The freeze for the next window: the one it replaces lets go of the last freeze when it closes, after this is given. */
    @Nullable
    private static int[] figeAVenir;

    static void preview(final int total, final boolean loin)
    {
        figeAVenir = new int[] {total, loin ? 1 : 0};
    }

    @Override
    public void opened(final IBuildingView building)
    {
        if (figeAVenir != null)
        {
            totalFige = figeAVenir[0];
            loinFige = figeAVenir[1] == 1;
            figeAVenir = null;
        }
    }

    @Override
    public List<String> upgradeGains(final IBuildingView building, final int target)
    {
        final List<String> gains = new ArrayList<>();
        // What the level adds, with the total after it: "+ 6 places" read as six more when it was one
        final int places = Ecuries.places(target);
        final int ajout = places - Ecuries.places(target - 1);
        if (ajout > 0)
        {
            gains.add("+ " + ajout + (ajout > 1 ? " places" : " place") + " (" + places + " en tout)");
        }
        if (Ecuries.repos(target) < Ecuries.repos(target - 1))
        {
            gains.add("Repos : " + Ecuries.repos(target - 1) / 60 + " → " + Ecuries.repos(target) / 60 + " min");
        }
        if (target == Ecuries.NIVEAU_FERRE)
        {
            gains.add("+ Ferré de frais");
        }
        return gains;
    }

    @Override
    public void removed()
    {
        // A UiShot freeze lasts one window
        totalFige = null;
        loinFige = null;
    }

    @Override
    public int render(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final String tab, final IBuildingView building, final int x,
      int y, final int width)
    {
        final int niveau = building.getBuildingLevel();
        if (niveau < 1)
        {
            return HutBodies.loading(kit, graphics, x, y, width, building);
        }
        final int places = Ecuries.places(niveau);
        final int total = totalFige != null ? totalFige : ExpositionClient.total();
        final String ligne = total == 0 ? "Le marchand de chevaux de la cité en vend."
          : total < places ? (places - total > 1 ? "Encore " + (places - total) + " places libres." : "Encore une place libre.")
            : "Toutes tes places sont prises.";
        final int top = y;
        y = kit.hero(graphics, x, y, width, new ItemStack(Items.SADDLE), "TES CHEVAUX", total + " / " + places, ligne);
        kit.heroGauge(graphics, x, top, width, total, places);

        y = tuiles(kit, graphics, mouseX, mouseY, x, y, width, niveau);

        final boolean loin = loin(building);
        y = kit.bigButton(graphics, mouseX, mouseY, x, y, width, "Ouvrir les box", !loin, loin ? LOIN : null,
          () -> PacketDistributor.sendToServer(new EcurieOuvrirPayload(building.getPosition())));
        return kit.note(graphics, x, y, width, "Tu retrouves les mêmes chevaux dans toutes les écuries.", Palette.MUTED) + 4;
    }

    /** Places, rest, freshly shod: the boxes' window's tiles, greyed with the level that opens them. */
    private static int tuiles(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width,
      final int niveau)
    {
        final int repos = Ecuries.repos(niveau) / 60;
        final String[] mots = {Ecuries.places(niveau) + " places", repos + " min", "+10 %"};
        final int[] niveaux = {1, 1, Ecuries.NIVEAU_FERRE};
        final String[] aides = {"Autant de chevaux à toi, dans toutes les écuries.",
          "Un cheval blessé revient en " + repos + " min, au lieu de " + Ecuries.repos(0) / 60 + " à la cité.",
          "Ferré de frais : il va plus vite pendant " + Ecuries.FERRE_MINUTES + " min en sortant de l'écurie."};
        final float l = (width - 6) / 3F;
        for (int i = 0; i < 3; i++)
        {
            final boolean ok = niveau >= niveaux[i];
            final int px = Math.round(x + i * (l + 3));
            final int pw = Math.round(x + i * (l + 3) + l) - px;
            final String s = kit.fit(ok ? mots[i] : "niv. " + niveaux[i], pw - 20);
            final int tx = px + Math.max(2, (pw - 15 - kit.font().width(s)) / 2);
            final int f = ok ? Palette.GREEN_SOFT : Palette.PAPER_DARK;
            Ui.plate(graphics, px, y, px + pw, y + 18, f, ok ? Palette.GREEN : Palette.RULE, f);
            RenderSystem.enableBlend();
            graphics.setColor(1, 1, 1, ok ? 1 : 0.45F);
            icone(graphics, i, tx, y + 3);
            graphics.setColor(1, 1, 1, 1);
            graphics.drawString(kit.font(), s, tx + 15, y + 5, ok ? Palette.INK : Palette.MUTED, false);
            if (Ui.inside(mouseX, mouseY, px, y, pw, 18))
            {
                kit.hint(ok ? aides[i] : aides[i] + " Écurie niveau " + niveaux[i] + ".");
            }
        }
        return y + 23;
    }

    /** The boxes' window's icons, 12 pixels: the horse's head (taller than wide), the clock, the horseshoe. */
    private static void icone(final GuiGraphics graphics, final int i, final int x, final int y)
    {
        switch (i)
        {
            case 0 -> graphics.blit(ResourceLocation.fromNamespaceAndPath(ICY, "textures/gui/switcher/horse.png"), x + 1, y, 9, 12, 0, 0, 16, 21, 16, 21);
            case 1 -> graphics.blit(ResourceLocation.withDefaultNamespace("textures/item/clock_32.png"), x, y, 12, 12, 0, 0, 16, 16, 16, 16);
            default -> graphics.blit(ResourceLocation.fromNamespaceAndPath(ICY, "textures/item/horseshoe.png"), x, y, 12, 12, 0, 0, 16, 16, 16, 16);
        }
    }

    /**
     * Whether the player stands out of the server's reach of this Écurie (its footprint grown by {@link EcurieService#PORTEE}).
     * The client does not know the footprint: it takes the places and the way out, turned like the hut, which lie inside it,
     * so the button is never green where the server would refuse.
     */
    private static boolean loin(final IBuildingView building)
    {
        if (loinFige != null)
        {
            return loinFige;
        }
        final var player = Minecraft.getInstance().player;
        if (player == null)
        {
            return true;
        }
        AABB zone = new AABB(building.getPosition());
        final List<EcurieAncres.Ancre> ancres = new ArrayList<>(EcurieAncres.rangs());
        if (EcurieAncres.sortie() != null)
        {
            ancres.add(EcurieAncres.sortie());
        }
        for (final EcurieAncres.Ancre ancre : ancres)
        {
            final Vec3 p = EcurieAncres.monde(building.getPosition(), building.getRotationMirror(), ancre).pos();
            zone = zone.minmax(new AABB(p, p));
        }
        zone = zone.setMinY(building.getPosition().getY() - 1).setMaxY(building.getPosition().getY() + HAUTEUR);
        return !zone.inflate(EcurieService.PORTEE).contains(player.position());
    }
}
