package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.colony.buildings.moduleviews.MinerLevelManagementModuleView;
import com.minecolonies.core.network.messages.server.colony.building.miner.MinerSetLevelMessage;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.mines.MineActionPayload;
import fr.kodistan.interregne.mines.MineStatePayload;
import fr.kodistan.interregne.mines.MineWaste;
import fr.kodistan.interregne.mines.NetherDestination;
import fr.kodistan.interregne.mines.NetherExpeditions;
import fr.kodistan.interregne.mines.OreTarget;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The mines' own settings above their workers in the hut window: the ore the miner looks for and whether he keeps his
 * stone; the blocks a quarry keeps; the Nether mine's destination, kit, departure and last return.
 */
final class MinesBody implements HutBody
{
    private static final String[] PIECES = {"casque", "plastron", "jambières", "bottes"};
    private static final Item[] PIECE_ICONS = {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};

    @Nullable
    private static CompoundTag state;
    /** False for the UiShot preview: its fake data must not be replaced by the real server's answer. */
    private static boolean live = true;
    private static int ticks;

    static void receive(final MineStatePayload payload)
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

    private static void send(final IBuildingView building, final int action, final int value, final String item)
    {
        if (live)
        {
            PacketDistributor.sendToServer(new MineActionPayload(building.getColony().getID(), building.getPosition(), action, value, item));
        }
    }

    @Override
    public void opened(final IBuildingView building)
    {
        if (live)
        {
            state = null;
            send(building, MineActionPayload.OPEN, 0, "");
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
            send(building, MineActionPayload.OPEN, 0, "");
        }
    }

    @Override
    public boolean keepsWorkers()
    {
        return true;
    }

    @Override
    public int render(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final String tab, final IBuildingView building, final int x,
      int y, final int width)
    {
        final CompoundTag mine = state;
        if (mine == null || mine.getLong("pos") != building.getPosition().asLong())
        {
            return HutBodies.loading(kit, graphics, x, y, width, building);
        }
        if (!mine.getString("notice").isEmpty())
        {
            y += Ui.banner(graphics, kit.font(), x, y, width, Ui.State.BAD, "Refusé", mine.getString("notice")) + 19;
        }
        final String hut = mine.getString("hut");
        if (MineWaste.isMine(hut))
        {
            return miner(kit, graphics, mouseX, mouseY, building, mine, x, y, width);
        }
        if (MineWaste.isQuarry(hut))
        {
            return quarry(kit, graphics, mouseX, mouseY, building, mine, x, y, width);
        }
        return nether(kit, graphics, mouseX, mouseY, building, mine, x, y, width);
    }

    // --- Mine ---

    private int miner(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final IBuildingView building, final CompoundTag mine,
      final int x, int y, final int width)
    {
        Ui.label(graphics, kit.font(), "MINERAI VISÉ", x, y);
        y += 11;
        final OreTarget ore = OreTarget.of(mine.getInt("ore"));
        final List<String> labels = new ArrayList<>();
        for (final OreTarget target : OreTarget.values())
        {
            labels.add(target.label);
        }
        y = kit.segmented(graphics, mouseX, mouseY, x, x + width, y, labels, ore.ordinal(), index -> {
            mine.putInt("ore", index);
            send(building, MineActionPayload.ORE, index, "");
        });
        if (ore == OreTarget.ALL)
        {
            y = kit.note(graphics, x, y + 1, width, "Le mineur creuse ses galeries au hasard et garde tout le minerai qu'il croise.", Palette.MUTED) + 4;
        }
        else
        {
            String text = "Le mineur creuse d'abord vers le " + ore.label.toLowerCase(java.util.Locale.FRENCH) + ", le plus fréquent vers Y " + ore.bestY + ".";
            if (mine.contains("depth"))
            {
                text += " Ta mine travaille à Y " + mine.getInt("depth") + ".";
            }
            y = kit.note(graphics, x, y + 1, width, text, Palette.MUTED) + 2;
            y = betterLevel(kit, graphics, mouseX, mouseY, building, ore, x, y, width);
        }
        y += 2;
        final boolean keep = mine.getBoolean("keep");
        y = checkbox(kit, graphics, mouseX, mouseY, x, y, width, "Conserver la cobble", keep,
          "Décochée, la pierre (pavé, andésite, diorite, granite, tuf, gravier, terre, sable) est détruite sur place au lieu d'encombrer l'entrepôt.", () -> {
              mine.putBoolean("keep", !keep);
              send(building, MineActionPayload.KEEP, keep ? 0 : 1, "");
          });
        return kit.note(graphics, x, y + 2, width, "Même sans personne à proximité, la mine continue de produire : son butin attend ton retour dans la hutte.",
          Palette.MUTED) + 6;
    }

    /**
     * A button to send the miner to the level of his mine closest to where the chosen ore is most common, when he works
     * elsewhere.
     */
    private int betterLevel(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final IBuildingView building, final OreTarget ore,
      final int x, final int y, final int width)
    {
        final MinerLevelManagementModuleView module = building.getModuleViewMatching(MinerLevelManagementModuleView.class, m -> true);
        if (module == null || module.levelsInfo == null || module.levelsInfo.isEmpty())
        {
            return y;
        }
        int best = -1;
        for (int i = 0; i < module.levelsInfo.size(); i++)
        {
            final var info = module.levelsInfo.get(i);
            if (info.getA() > 0 && (best < 0 || Math.abs(info.getB() - ore.bestY) < Math.abs(module.levelsInfo.get(best).getB() - ore.bestY)))
            {
                best = i;
            }
        }
        if (best < 0 || best == module.current)
        {
            return y;
        }
        final int index = best;
        final String label = "Travailler au niveau " + (best + 1) + " (Y " + module.levelsInfo.get(best).getB() + ")";
        kit.button(graphics, mouseX, mouseY, x, y, kit.fit(label, width - 10), Ui.ButtonStyle.PRIMARY, true, "Le niveau de ta mine le plus proche du "
                                                                                                          + ore.label.toLowerCase(java.util.Locale.FRENCH) + ".", () -> {
            module.current = index;
            if (live)
            {
                new MinerSetLevelMessage(building, index).sendToServer();
            }
        });
        return y + 17;
    }

    // --- Quarry ---

    private int quarry(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final IBuildingView building, final CompoundTag mine,
      final int x, int y, final int width)
    {
        Ui.label(graphics, kit.font(), "BLOCS CONSERVÉS", x, y);
        y += 11;
        final Set<String> discarded = new HashSet<>();
        for (final Tag item : mine.getList("discarded", Tag.TAG_STRING))
        {
            discarded.add(item.getAsString());
        }
        final int columns = Math.max(1, Math.min(3, width / 96));
        final int cell = (width - (columns - 1) * 3) / columns;
        // A long name (« Pierres des abîmes ») goes on two lines rather than being cut: every card then grows alike
        boolean twoLines = false;
        for (final Item item : MineWaste.STONE)
        {
            twoLines |= kit.font().width("☑ " + new ItemStack(item).getHoverName().getString()) > cell - 25;
        }
        final int cardH = twoLines ? 26 : 20;
        int column = 0;
        for (final Item item : MineWaste.STONE)
        {
            final String key = MineWaste.key(item);
            final boolean kept = !discarded.contains(key);
            final int cx = x + column * (cell + 3);
            final boolean over = Ui.inside(mouseX, mouseY, cx, y, cell, cardH);
            Ui.card(graphics, cx, y, cell, cardH, false, over, !kept);
            final ItemStack stack = new ItemStack(item);
            Icon.of(stack).draw(graphics, cx + 3, y + (cardH - 16) / 2, 16);
            final Component name = Component.literal((kept ? "☑ " : "☐ ") + stack.getHoverName().getString());
            final int lines = kit.font().split(name, cell - 25).size();
            Ui.wrapped(graphics, kit.font(), name, cx + 22, y + (cardH - lines * 9) / 2 + 1, cell - 25, kept ? Palette.INK : Palette.MUTED, 9);
            kit.hit(cx, y, cell, cardH, () -> {
                if (kept)
                {
                    discarded.add(key);
                }
                else
                {
                    discarded.remove(key);
                }
                final ListTag list = new ListTag();
                discarded.forEach(k -> list.add(net.minecraft.nbt.StringTag.valueOf(k)));
                mine.put("discarded", list);
                send(building, MineActionPayload.QUARRY_ITEM, kept ? 0 : 1, key);
            });
            if (over)
            {
                kit.hint(kept ? "Gardé : cliquer pour le détruire sur place." : "Détruit sur place : cliquer pour le garder.");
            }
            if (++column == columns)
            {
                column = 0;
                y += cardH + 2;
            }
        }
        if (column != 0)
        {
            y += cardH + 2;
        }
        return kit.note(graphics, x, y + 2, width, "Les blocs décochés sont détruits sur place. Le minerai et tout le reste sont toujours gardés.", Palette.MUTED) + 6;
    }

    // --- Nether ---

    private int nether(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final IBuildingView building, final CompoundTag mine,
      final int x, int y, final int width)
    {
        final int level = mine.getInt("level");
        if (mine.contains("remaining"))
        {
            final NetherDestination away = NetherDestination.of(mine.getInt("away"));
            final int remaining = mine.getInt("remaining");
            y += Ui.banner(graphics, kit.font(), x, y, width, Ui.State.WAIT, "En expédition", away.label + " · retour dans " + duration(remaining)) + 17;
            final int total = Math.max(1, mine.getInt("total"));
            graphics.fill(x + 2, y, x + width - 2, y + 3, Palette.LEATHER_LIGHT);
            graphics.fill(x + 2, y, x + 2 + (int) ((width - 4) * (long) (total - remaining) / total), y + 3, Palette.GREEN_LIGHT);
            y += 9;
        }
        else
        {
            y = destinations(kit, graphics, mouseX, mouseY, building, mine, level, x, y, width);
            y = kitLine(kit, graphics, mine, x, y, width);
            y = departButton(kit, graphics, mouseX, mouseY, building, mine, x, y, width);
        }
        final boolean keep = mine.getBoolean("keep");
        y = checkbox(kit, graphics, mouseX, mouseY, x, y, width, "Conserver la roche du Nether", keep,
          "Décochée, la netherrack, le basalte et la roche noire sont laissés sur place.", () -> {
              mine.putBoolean("keep", !keep);
              send(building, MineActionPayload.KEEP, keep ? 0 : 1, "");
          });
        return lastReturn(kit, graphics, mine, x, y + 4, width);
    }

    private int destinations(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final IBuildingView building, final CompoundTag mine,
      final int level, final int x, int y, final int width)
    {
        Ui.label(graphics, kit.font(), "DESTINATION", x, y);
        y += 11;
        final int chosen = mine.getInt("destination");
        for (final NetherDestination destination : NetherDestination.values())
        {
            final boolean open = level >= destination.level;
            final boolean selected = destination.ordinal() == chosen;
            final String risk = selected && open ? mine.getInt("risk") + " %" : Math.round(destination.risk * 100) + " %";
            final String info = open ? destination.minutes + " min · risque " + risk : "mine niveau " + destination.level;
            final int infoW = kit.font().width(info);
            final Component name = Component.literal(destination.label).withStyle(ChatFormatting.BOLD);
            // Narrow: the figures go under the name instead of over it
            final boolean twoLines = 22 + kit.font().width(name) + 8 + infoW > width - 5;
            final int cardH = twoLines ? 30 : 22;
            final boolean over = Ui.inside(mouseX, mouseY, x, y, width, cardH);
            Ui.card(graphics, x, y, width, cardH, selected, over && open, !open);
            Icon.of(new ItemStack(destination.icon)).draw(graphics, x + 3, y + (cardH - 16) / 2, 16);
            final Component shownName = Component.literal(kit.fit(destination.label, width - 30 - (twoLines ? 0 : infoW))).withStyle(ChatFormatting.BOLD);
            graphics.drawString(kit.font(), shownName, x + 22, twoLines ? y + 5 : y + 7, open ? Palette.INK : Palette.MUTED, false);
            final int infoX = twoLines ? x + 22 : x + width - 5 - infoW;
            final int infoY = twoLines ? y + 17 : y + 7;
            graphics.drawString(kit.font(), info, infoX, infoY, open ? Palette.MUTED : Palette.RED, false);
            // What the place brings back, as small icons in the room left on the line of its figures (or of its name)
            int ix = twoLines ? infoX + infoW + 6 : x + 26 + kit.font().width(shownName);
            final int iconY = twoLines ? y + 15 : y + 5;
            final int stop = twoLines ? x + width - 4 : x + width - 8 - infoW;
            for (final Item item : destination.highlights())
            {
                if (ix + 12 > stop)
                {
                    break;
                }
                graphics.pose().pushPose();
                graphics.pose().translate(ix, iconY, 0);
                graphics.pose().scale(0.75f, 0.75f, 1f);
                Icon.of(new ItemStack(item)).draw(graphics, 0, 0, 16);
                graphics.pose().popPose();
                ix += 13;
            }
            if (open)
            {
                kit.hit(x, y, width, cardH, () -> {
                    mine.putInt("destination", destination.ordinal());
                    send(building, MineActionPayload.DESTINATION, destination.ordinal(), "");
                });
            }
            if (over)
            {
                kit.hint(lootHint(destination, open));
            }
            y += cardH + 2;
        }
        return y + 2;
    }

    private static String lootHint(final NetherDestination destination, final boolean open)
    {
        final StringBuilder text = new StringBuilder(destination.label).append(" : ");
        final List<Item> items = destination.highlights();
        for (int i = 0; i < items.size(); i++)
        {
            text.append(i == 0 ? "" : ", ").append(new ItemStack(items.get(i)).getHoverName().getString().toLowerCase(java.util.Locale.FRENCH));
        }
        text.append(". ").append(destination.food).append(" rations.");
        if (!open)
        {
            text.append(" Ouvre au niveau ").append(destination.level).append(" de la mine.");
        }
        return text.toString();
    }

    private int kitLine(final BodyKit kit, final GuiGraphics graphics, final CompoundTag mine, final int x, int y, final int width)
    {
        Ui.label(graphics, kit.font(), "KIT, PRIS À L'ENTREPÔT", x, y);
        y += 11;
        final int food = mine.getInt("food");
        final int needed = mine.getInt("foodNeeded");
        Icon.of(new ItemStack(Items.COOKED_BEEF)).draw(graphics, x, y, 16);
        final String foodText = Math.min(food, needed) + " / " + needed;
        graphics.drawString(kit.font(), foodText, x + 18, y + 4, food >= needed ? Palette.INK : Palette.RED, false);
        int cx = x + 18 + kit.font().width(foodText) + 10;
        final int[] armor = mine.getIntArray("armor");
        for (int i = 0; i < PIECE_ICONS.length && i < armor.length; i++)
        {
            final NetherExpeditions.Piece piece = NetherExpeditions.Piece.values()[armor[i]];
            Icon.of(new ItemStack(PIECE_ICONS[i])).draw(graphics, cx, y, 16);
            if (piece == NetherExpeditions.Piece.MISSING)
            {
                graphics.fill(cx, y, cx + 16, y + 16, 0x88A32D2D);
            }
            else if (piece == NetherExpeditions.Piece.WORN)
            {
                graphics.drawString(kit.font(), "✔", cx + 10, y + 9, Palette.GREEN, false);
            }
            cx += 19;
        }
        return y + 20;
    }

    private int departButton(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final IBuildingView building, final CompoundTag mine,
      final int x, final int y, final int width)
    {
        final List<String> missing = new ArrayList<>();
        final int food = mine.getInt("food");
        final int needed = mine.getInt("foodNeeded");
        if (food < needed)
        {
            missing.add((needed - food) + (needed - food > 1 ? " rations" : " ration"));
        }
        final int[] armor = mine.getIntArray("armor");
        for (int i = 0; i < armor.length && i < PIECES.length; i++)
        {
            if (armor[i] == NetherExpeditions.Piece.MISSING.ordinal())
            {
                missing.add(PIECES[i]);
            }
        }
        final String refusal = mine.getString("refusal");
        final boolean enabled = missing.isEmpty() && refusal.isEmpty();
        final int height = 20;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, height);
        final NetherDestination destination = NetherDestination.of(mine.getInt("destination"));
        final int textY = y + (height - 8) / 2;
        if (enabled)
        {
            Ui.plate(graphics, x, y, x + width, y + height, over ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            final Component label = Component.literal(kit.fit("Partir · " + destination.label + " (" + destination.minutes + " min)", width - 12))
              .withStyle(ChatFormatting.BOLD);
            graphics.drawString(kit.font(), label, x + (width - kit.font().width(label)) / 2, textY, Palette.GREEN_TEXT, false);
            kit.hit(x, y, width, height, () -> send(building, MineActionPayload.DEPART, 0, ""));
            if (over)
            {
                kit.hint("Le kit est pris à l'entrepôt : " + destination.food + " rations, l'armure qu'il ne porte pas encore.");
            }
            return y + height + 6;
        }
        Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        // The missing part of the kit, in red inside the button, like a price not reached
        final Component verb = Component.literal("Partir").withStyle(ChatFormatting.BOLD);
        final String lack = missing.isEmpty() ? refusal : "manque " + String.join(", ", missing);
        final int verbW = kit.font().width(verb) + 8;
        final boolean withVerb = verbW + kit.font().width(lack) <= width - 12 || lack.isEmpty();
        final String shown = kit.fit(lack, width - 12 - (withVerb ? verbW : 0));
        final int total = (withVerb ? verbW : 0) + kit.font().width(shown);
        int cx = x + (width - total) / 2;
        if (withVerb)
        {
            graphics.drawString(kit.font(), verb, cx, textY, Palette.MUTED, false);
            cx += verbW;
        }
        graphics.drawString(kit.font(), shown, cx, textY, Palette.RED, false);
        if (over)
        {
            kit.hint(!refusal.isEmpty() ? refusal : "Il manque à l'entrepôt : " + String.join(", ", missing) + ".");
        }
        return y + height + 6;
    }

    private int lastReturn(final BodyKit kit, final GuiGraphics graphics, final CompoundTag mine, final int x, int y, final int width)
    {
        if (!mine.contains("lastDestination"))
        {
            return kit.note(graphics, x, y, width, "Le journal se remplit au premier retour d'expédition.", Palette.MUTED) + 6;
        }
        final NetherDestination where = NetherDestination.of(mine.getInt("lastDestination"));
        Ui.label(graphics, kit.font(), "DERNIER RETOUR · " + where.label.toUpperCase(java.util.Locale.FRENCH), x, y);
        y += 11;
        final List<ItemStack> loot = new ArrayList<>();
        final ListTag list = mine.getList("lastLoot", Tag.TAG_COMPOUND);
        final var access = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.registryAccess();
        if (access != null)
        {
            for (int i = 0; i < list.size(); i++)
            {
                final ItemStack stack = ItemStack.parseOptional(access, list.getCompound(i));
                if (!stack.isEmpty())
                {
                    loot.add(stack);
                }
            }
        }
        y = kit.note(graphics, x, y, width, journal(loot, mine.getBoolean("lastWounded")), mine.getBoolean("lastWounded") ? Palette.RED : Palette.INK) + 3;
        final int columns = Math.max(1, width / 18);
        for (int i = 0; i < loot.size(); i++)
        {
            final ItemStack stack = loot.get(i);
            final int cx = x + (i % columns) * 18;
            final int cy = y + (i / columns) * 18;
            Icon.of(stack).draw(graphics, cx, cy, 16);
            graphics.renderItemDecorations(kit.font(), stack, cx, cy);
            kit.slot(cx, cy, 16, stack);
        }
        return y + ((loot.size() + columns - 1) / columns) * 18 + 6;
    }

    /**
     * « Rapporté : 12 quartz, 4 or · blessé »: the loot by item, largest first.
     */
    static String journal(final List<ItemStack> loot, final boolean wounded)
    {
        final Map<String, Integer> byName = new LinkedHashMap<>();
        for (final ItemStack stack : loot)
        {
            byName.merge(stack.getHoverName().getString().toLowerCase(java.util.Locale.FRENCH), stack.getCount(), Integer::sum);
        }
        final List<Map.Entry<String, Integer>> entries = new ArrayList<>(byName.entrySet());
        entries.sort((a, b) -> b.getValue() - a.getValue());
        final StringBuilder text = new StringBuilder(entries.isEmpty() ? "Rentré les mains vides" : "Rapporté : ");
        for (int i = 0; i < entries.size(); i++)
        {
            text.append(i == 0 ? "" : ", ").append(entries.get(i).getValue()).append(' ').append(entries.get(i).getKey());
        }
        text.append(wounded ? " · blessé" : " · sain et sauf");
        return text.toString();
    }

    private static String duration(final int seconds)
    {
        return seconds >= 60 ? seconds / 60 + " min " + String.format("%02d", seconds % 60) + " s" : seconds + " s";
    }

    private int checkbox(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width,
      final String label, final boolean checked, final String why, final Runnable toggle)
    {
        final String text = kit.fit((checked ? "☑ " : "☐ ") + label, width - 4);
        final int w = kit.font().width(text);
        final boolean over = Ui.inside(mouseX, mouseY, x - 2, y - 1, w + 4, 12);
        graphics.drawString(kit.font(), text, x, y + 1, over ? Palette.SELECTED : Palette.INK, false);
        kit.hit(x - 2, y - 1, w + 4, 12, toggle);
        if (over)
        {
            kit.hint(why);
        }
        return y + 13;
    }
}
