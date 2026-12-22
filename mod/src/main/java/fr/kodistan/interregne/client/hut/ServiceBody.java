package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.items.ModItems;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.production.ServiceActionPayload;
import fr.kodistan.interregne.production.ServiceHuts;
import fr.kodistan.interregne.production.ServiceRules;
import fr.kodistan.interregne.production.ServiceStatePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The window of a service hut (composter, hospital, school, library): what it does on its own now, what the warehouse's
 * surplus adds, and the hospital's paid « Tout soigner ». Its worker and state stay under it, as in any hut.
 */
public final class ServiceBody implements HutBody
{
    @Nullable
    private static CompoundTag state;
    /** False for the UiShot preview: its fake data must not be replaced by the real server's answer. */
    private static boolean live = true;
    private static int ticks;

    static void receive(final ServiceStatePayload payload)
    {
        if (live)
        {
            state = payload.state();
        }
    }

    static void preview(final CompoundTag fake)
    {
        state = fake;
        live = false;
    }

    private static void send(final IBuildingView building, final int action)
    {
        if (live)
        {
            PacketDistributor.sendToServer(new ServiceActionPayload(building.getColony().getID(), building.getPosition(), action));
        }
    }

    @Override
    public void opened(final IBuildingView building)
    {
        if (live)
        {
            state = null;
            send(building, ServiceActionPayload.OPEN);
        }
    }

    @Override
    public void removed()
    {
        live = true;
    }

    @Override
    public void tick(final IBuildingView building)
    {
        if (live && ++ticks % 20 == 0)
        {
            send(building, ServiceActionPayload.OPEN);
        }
    }

    @Override
    public boolean keepsWorkers()
    {
        return true;
    }

    @Nullable
    @Override
    public List<String> upgradeGains(final IBuildingView building, final int target)
    {
        final int cycle = state == null ? 30 : Math.max(1, state.getInt("cycle"));
        final String hut = building.getBuildingType().getRegistryName().getPath();
        final List<String> gains = new ArrayList<>();
        switch (hut)
        {
            case ServiceHuts.COMPOSTER -> {
                gains.add("Sans surplus : " + perMinute(target - 1, cycle) + " → " + perMinute(target, cycle) + " compost/min");
                gains.add("Surplus : " + ServiceRules.compostIntake(target, state == null ? 16 : state.getInt("intake")) + " végétaux par passage");
            }
            case ServiceHuts.HOSPITAL -> gains.add("Un soin toutes les " + minutes(ServiceRules.secondsPerCure(Math.max(1, target - 1), cycle)) + " → "
                                                      + minutes(ServiceRules.secondsPerCure(target, cycle)));
            default -> {
                gains.add("Bonus d'XP : +" + ServiceRules.xpPercent(target - 1) + " → +" + ServiceRules.xpPercent(target) + " %");
                gains.add("Avec " + (ServiceHuts.SCHOOL.equals(hut) ? "papier" : "livres") + " : +" + ServiceRules.xpSurplusPercent(target) + " %");
            }
        }
        return gains;
    }

    @Override
    public int render(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final String tab, final IBuildingView building, final int x,
      int y, final int width)
    {
        final CompoundTag hut = state;
        if (hut == null || hut.getLong("pos") != building.getPosition().asLong() || building.getBuildingLevel() < 1)
        {
            return HutBodies.loading(kit, graphics, x, y, width, building);
        }
        if (!hut.getString("notice").isEmpty())
        {
            y += Ui.banner(graphics, kit.font(), x, y, width, Ui.State.BAD, "Refusé", hut.getString("notice")) + 19;
        }
        return switch (hut.getString("hut"))
        {
            case ServiceHuts.COMPOSTER -> composter(kit, graphics, mouseX, mouseY, hut, x, y, width);
            case ServiceHuts.HOSPITAL -> hospital(kit, graphics, mouseX, mouseY, building, hut, x, y, width);
            default -> study(kit, graphics, mouseX, mouseY, hut, x, y, width);
        };
    }

    // --- Composter ---

    private static int composter(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final CompoundTag hut, final int x, int y,
      final int width)
    {
        final int level = hut.getInt("level");
        final int cycle = Math.max(1, hut.getInt("cycle"));
        final int taken = hut.getInt("taken");
        final int made = hut.getInt("made");
        final String line = taken > 0 ? "Fait de " + taken + " surplus végétaux pris à l'entrepôt."
          : "Rien à prendre à l'entrepôt : " + perMinute(level, cycle) + " compost/min, selon son niveau.";
        y = kit.hero(graphics, x, y, width, new ItemStack(ModItems.compost), "COMPOST AU DERNIER PASSAGE", "+" + made, line);

        Ui.label(graphics, kit.font(), "LIVRÉ SANS DEMANDE", x, y);
        y += 11;
        final List<CompoundTag> users = new ArrayList<>();
        hut.getList("users", Tag.TAG_COMPOUND).forEach(tag -> users.add((CompoundTag) tag));
        if (users.isEmpty())
        {
            y = kit.note(graphics, x, y, width, "Pas encore de ferme ni de fleuriste : le compost va à l'entrepôt (" + hut.getInt("warehouse") + " en stock).", Palette.MUTED) + 4;
        }
        else
        {
            y = users(kit, graphics, mouseX, mouseY, users, x, y, width);
        }
        return kit.note(graphics, x, y, width, "Chaque compost rend une récolte moitié plus grosse. Il prend seul graines, pousses, feuilles et nourriture pourrie en trop.",
          Palette.MUTED) + 4;
    }

    /** One tile per farm and florist, its store of compost as a gauge, as many to a row as fit whole. */
    private static int users(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final List<CompoundTag> users, final int x, int y,
      final int width)
    {
        final String widest = "Fleuriste";
        final int need = 22 + kit.font().width(widest) + 6 + kit.font().width(ServiceRules.COMPOST_STORE + "/" + ServiceRules.COMPOST_STORE) + 4;
        final int perRow = Math.max(1, Math.min(3, (width + 3) / (need + 3)));
        final float tile = (width - (perRow - 1) * 3) / (float) perRow;
        for (int i = 0; i < users.size(); i++)
        {
            final CompoundTag user = users.get(i);
            final int column = i % perRow;
            final int px = Math.round(x + column * (tile + 3));
            final int pw = Math.round(x + column * (tile + 3) + tile) - px;
            final int py = y + i / perRow * 23;
            final boolean farm = user.getBoolean("farm");
            final int stock = user.getInt("stock");
            final boolean full = stock >= ServiceRules.COMPOST_STORE;
            final int fill = stock > 0 ? Palette.GREEN_SOFT : Palette.PAPER_LIGHT;
            Ui.plate(graphics, px, py, px + pw, py + 20, fill, stock > 0 ? Palette.GREEN : Palette.RULE, fill);
            Icon.of(farm ? Items.WHEAT : Items.POPPY).draw(graphics, px + 3, py + 2, 16);
            final String figure = stock + "/" + ServiceRules.COMPOST_STORE;
            final int fw = kit.font().width(figure);
            graphics.drawString(kit.font(), kit.fit(farm ? "Ferme" : widest, pw - 22 - fw - 6), px + 22, py + 3, Palette.INK, false);
            graphics.drawString(kit.font(), figure, px + pw - fw - 4, py + 3, full ? Palette.GREEN : Palette.MUTED, false);
            Ui.progressBar(graphics, px + 22, py + 14, pw - 26, 2, stock / (float) ServiceRules.COMPOST_STORE, Ui.State.OK);
            if (Ui.inside(mouseX, mouseY, px, py, pw, 20))
            {
                kit.hint((farm ? "Cette ferme" : "Ce fleuriste") + " a " + stock + " compost en réserve : sa prochaine récolte en utilise un, moitié plus grosse.");
            }
        }
        return y + (users.size() + perRow - 1) / perRow * 23 + 2;
    }

    // --- Hospital ---

    private int hospital(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final IBuildingView building, final CompoundTag hut,
      final int x, int y, final int width)
    {
        final int level = hut.getInt("level");
        final int cycle = Math.max(1, hut.getInt("cycle"));
        final int sick = hut.getInt("sick");
        final int remedies = hut.getInt("remedies");
        final String line = sick == 0 ? "Personne n'est malade en ville."
          : hut.getBoolean("staffed") ? "Un malade soigné toutes les " + minutes(ServiceRules.secondsPerCure(level, cycle)) + ", sans rien demander."
            : "Sans soignant, l'hôpital ne soigne personne.";
        y = kit.hero(graphics, x, y, width, new ItemStack(Items.GLISTERING_MELON_SLICE), "MALADES EN VILLE", sick == 0 ? "Aucun" : sick + (sick > 1 ? " malades" : " malade"), line);

        if (sick > 0)
        {
            y = kit.priceButton(graphics, mouseX, mouseY, x, y, width, "Tout soigner", hut.getLong("cost"), hut.getLong("money"), null,
              () -> send(building, ServiceActionPayload.CURE_ALL));
        }
        final String remedy = remedies > 0 ? (remedies > 1 ? remedies + " malades ont" : "Un malade a") + " son remède en surplus à l'entrepôt : soigné au prochain passage."
          : "Des remèdes en surplus à l'entrepôt soignent tout de suite, jusqu'à " + ServiceRules.remediesPerCycle(level) + " malades par passage.";
        y = kit.note(graphics, x, y, width, remedy, remedies > 0 ? Palette.GREEN : Palette.MUTED) + 4;
        final int byCare = hut.getInt("byCare");
        final int byRemedy = hut.getInt("byRemedy");
        if (byCare + byRemedy > 0)
        {
            y = kit.note(graphics, x, y, width, "Déjà soignés : " + (byCare + byRemedy) + (byRemedy > 0 ? " (dont " + byRemedy + " par remède)" : "") + ".", Palette.MUTED) + 4;
        }
        return y;
    }

    // --- School and library ---

    private static int study(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final CompoundTag hut, final int x, int y,
      final int width)
    {
        final boolean school = ServiceHuts.SCHOOL.equals(hut.getString("hut"));
        final int level = hut.getInt("level");
        final boolean staffed = hut.getBoolean("staffed");
        final boolean fed = hut.getBoolean("fed");
        final String what = school ? "papier" : "livres";
        final int base = ServiceRules.xpPercent(level);
        final int extra = ServiceRules.xpSurplusPercent(level);
        final String line = !staffed ? "Sans " + (school ? "professeur" : "étudiant") + ", pas de bonus."
          : fed ? "+" + extra + " % avec " + what + " : l'entrepôt en a de trop."
            : "+" + extra + " % avec " + what + ", quand l'entrepôt en a de trop.";
        y = kit.hero(graphics, x, y, width, new ItemStack(school ? Items.PAPER : Items.BOOK), "BONUS D'XP DES HABITANTS",
          "+" + (staffed ? base + (fed ? extra : 0) : 0) + " % d'XP", line);

        final String[] words = {"+" + base + " %", "+" + extra + " %", "+" + hut.getInt("town") + " %"};
        final String[] labels = {"Seul", school ? "Papier" : "Livres", "Ville"};
        final ItemStack[] icons = {new ItemStack(Items.EXPERIENCE_BOTTLE), new ItemStack(school ? Items.PAPER : Items.BOOK), new ItemStack(Items.BELL)};
        final boolean[] on = {staffed, staffed && fed, hut.getInt("town") > 0};
        final String[] hints = {
          "Ce que " + (school ? "l'école" : "la bibliothèque") + " de niveau " + level + " donne seule, sans rien demander.",
          fed ? "L'entrepôt a " + hut.getInt("spare") + " " + what + " de trop : " + "elle" + " s'en sert, un par passage."
            : "Du " + what + " de trop à l'entrepôt (au-delà de la réserve) ajoute ce bonus.",
          "Toutes les écoles et bibliothèques de la ville ensemble : chaque habitant gagne autant d'XP en plus."};
        final float tile = (width - 6) / 3F;
        for (int i = 0; i < 3; i++)
        {
            final int px = Math.round(x + i * (tile + 3));
            final int pw = Math.round(x + i * (tile + 3) + tile) - px;
            final int f = on[i] ? Palette.GREEN_SOFT : Palette.PAPER_DARK;
            Ui.plate(graphics, px, y, px + pw, y + 30, f, on[i] ? Palette.GREEN : Palette.RULE, f);
            Icon.of(icons[i]).draw(graphics, px + 3, y + 3, 12);
            graphics.drawString(kit.font(), kit.fit(words[i], pw - 20), px + 17, y + 5, on[i] ? Palette.INK : Palette.MUTED, false);
            graphics.drawString(kit.font(), kit.fit(labels[i], pw - 6), px + 3, y + 18, Palette.MUTED, false);
            if (Ui.inside(mouseX, mouseY, px, y, pw, 30))
            {
                kit.hint(hints[i]);
            }
        }
        return y + 35;
    }

    private static String perMinute(final int level, final int cycle)
    {
        final double perMinute = Math.max(0, level) * ServiceRules.BASE_COMPOST_PER_LEVEL * 60.0 / cycle;
        return perMinute == Math.rint(perMinute) ? String.valueOf((int) perMinute) : String.format(java.util.Locale.FRANCE, "%.1f", perMinute);
    }

    private static String minutes(final int seconds)
    {
        if (seconds < 60)
        {
            return seconds + " s";
        }
        return seconds % 60 == 0 ? seconds / 60 + " min" : seconds / 60 + " min " + seconds % 60;
    }
}
