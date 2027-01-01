package fr.kodistan.interregne.client.hut;

import com.ldtteam.common.network.AbstractServerPlayMessage;
import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.tileentities.AbstractTileEntityPlantationField;
import com.minecolonies.core.network.messages.server.DecorationBuildRequestMessage;
import com.minecolonies.core.network.messages.server.PlantationFieldBuildRequestMessage;
import com.minecolonies.core.tileentities.TileEntityDecorationController;
import fr.kodistan.interregne.client.CrateRows;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.PageScreen;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.region.CrateRequirements;
import fr.kodistan.interregne.colony.DecoNames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A right click on a decoration's own block, or on a plantation field's: repair it, or build its next size when its style has
 * one, in place of MineColonies' windows (retour S2 de Duncan). The price is the server's: by the plan's number of blocks.
 */
public final class DecorationScreen extends PageScreen
{
    private static final Pattern NIVEAU = Pattern.compile("(\\d+)\\.blueprint$");

    /** One plan being read, then its size in blocks: -1 once it is known not to exist. */
    private static final class Plan
    {
        private final String path;
        private final boolean ancre;
        @Nullable
        private Future<Blueprint> lecture;
        private long blocs;

        /** @param ancre the plan must hold a decoration's block at its anchor, as MineColonies asks */
        Plan(final String pack, final String path, final boolean ancre)
        {
            this.path = path;
            this.ancre = ancre;
            this.lecture = StructurePacks.getBlueprintFuture(pack, path, Minecraft.getInstance().level.registryAccess());
        }

        void avancer()
        {
            if (lecture == null || !lecture.isDone())
            {
                return;
            }
            try
            {
                final Blueprint blueprint = lecture.get();
                blocs = blueprint == null || ancre && blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock() != ModBlocks.blockDecorationPlaceholder ? -1
                          : blueprint.getBlockInfoAsList().stream().filter(info -> !info.getState().isAir()).count();
            }
            catch (final Exception e)
            {
                blocs = -1;
            }
            lecture = null;
        }

        boolean lu()
        {
            return lecture == null;
        }

        boolean existe()
        {
            return lecture == null && blocs >= 0;
        }
    }

    private final BlockPos pos;
    private final String pack;
    private final RotationMirror rotation;
    private final boolean champ;
    private final Plan actuel;
    @Nullable
    private final Plan suivant;

    private DecorationScreen(final String title, final BlockPos pos, final String pack, final String path, final RotationMirror rotation, final boolean champ)
    {
        super(Component.literal(title), null, 340);
        preferredHeight = 130;
        this.pos = pos;
        this.pack = pack;
        this.rotation = rotation;
        this.champ = champ;
        // As MineColonies does: a player's own scan is kept under his id
        final String lisible = pack.replace(Minecraft.getInstance().player.getUUID().toString(), "");
        this.actuel = new Plan(lisible, path, !champ);
        final Matcher niveau = NIVEAU.matcher(path);
        this.suivant = champ || !niveau.find() ? null
                         : new Plan(lisible, path.substring(0, niveau.start(1)) + (Integer.parseInt(niveau.group(1)) + 1) + ".blueprint", true);
    }

    public static void decoration(final BlockPos pos)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !(minecraft.level.getBlockEntity(pos) instanceof TileEntityDecorationController controller)
              || controller.getBlueprintPath() == null || controller.getBlueprintPath().isEmpty())
        {
            // A block set by hand, without a plan: nothing to repair
            AnciensEcrans.dire("Cette décoration n'a pas de plan : rien à réparer.");
            return;
        }
        final String nom = DecoNames.of(controller.getPackName(), controller.getBlueprintPath());
        minecraft.setScreen(new DecorationScreen(nom == null ? "Décoration" : nom, pos, controller.getPackName(), controller.getBlueprintPath(),
          controller.getRotationMirror(), false));
    }

    public static void champ(final AbstractTileEntityPlantationField field)
    {
        if (field.getBlueprintPath() == null || field.getBlueprintPath().isEmpty())
        {
            AnciensEcrans.dire("Ce champ n'a pas de plan : rien à réparer.");
            return;
        }
        Minecraft.getInstance().setScreen(new DecorationScreen("Champ de plantation", field.getBlockPos(), field.getPackName(), field.getBlueprintPath(),
          field.getRotationMirror(), true));
    }

    @Override
    public void tick()
    {
        super.tick();
        actuel.avancer();
        if (suivant != null)
        {
            suivant.avancer();
        }
    }

    /** Why nothing can be done here, or null. */
    @Nullable
    private String refus(@Nullable final IColonyView colony)
    {
        if (colony == null)
        {
            return "Hors de toute ville : rien ne se répare ici.";
        }
        if (!colony.getPermissions().hasPermission(minecraft.player, Action.MANAGE_HUTS))
        {
            return colony.getPlayers().containsKey(minecraft.player.getUUID()) ? "Réservé au chef de la ville et à ses officiers."
                     : "Ce terrain appartient à " + colony.getName() + ".";
        }
        if (colony.getWorkOrders().stream().anyMatch(order -> order.getLocation().equals(pos)))
        {
            return "Chantier en cours.";
        }
        return actuel.lu() && !actuel.existe() && (suivant == null || suivant.lu() && !suivant.existe()) ? "Son plan n'existe plus : rien à réparer." : null;
    }

    @Override
    protected boolean ajustee()
    {
        return true;
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        return y;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final IColonyView colony = (IColonyView) IColonyManager.getInstance().getIColony(minecraft.level, pos);
        final String refus = refus(colony);
        if (refus != null)
        {
            return y + Ui.notice(graphics, font, x, y, width, refus, Ui.State.WAIT) + 4;
        }
        if (!actuel.lu() || suivant != null && !suivant.lu())
        {
            return y + Ui.notice(graphics, font, x, y, width, "Lecture du plan…", Ui.State.WAIT) + 4;
        }
        if (actuel.existe())
        {
            y = carte(graphics, mouseX, mouseY, x, y, width, colony, actuel, WorkOrderType.REPAIR, "Réparer", "Remet les blocs manquants ou changés");
        }
        if (suivant != null && suivant.existe())
        {
            y = carte(graphics, mouseX, mouseY, x, y, width, colony, suivant, WorkOrderType.BUILD, "Agrandir", "Passe à la taille suivante");
        }
        return y;
    }

    private int carte(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final IColonyView colony,
      final Plan plan, final WorkOrderType type, final String verbe, final String effet)
    {
        final boolean free = minecraft.player.isCreative();
        final Icon icone = Icon.of(type == WorkOrderType.REPAIR ? Items.IRON_PICKAXE : Items.SCAFFOLDING);
        return priceCard(graphics, mouseX, mouseY, x, y, width, icone, verbe,
          Component.literal(effet + ", en " + BuildCosts.formatSeconds(BuildCosts.secondsForFlat()) + "."),
          free ? List.of() : CrateRows.forCrates(CrateRequirements.forDecoration(plan.blocs)), verbe, free ? 0 : BuildCosts.forDecoration(plan.blocs),
          UpgradeOffer.owned(colony), () -> {
              final ResourceKey<Level> dimension = minecraft.level.dimension();
              final AbstractServerPlayMessage ordre = champ
                  ? new PlantationFieldBuildRequestMessage(type, pos, pack, plan.path, dimension, rotation, BlockPos.ZERO)
                  : new DecorationBuildRequestMessage(type, pos, pack, plan.path, dimension, rotation, BlockPos.ZERO);
              ordre.sendToServer();
              onClose();
          });
    }
}
