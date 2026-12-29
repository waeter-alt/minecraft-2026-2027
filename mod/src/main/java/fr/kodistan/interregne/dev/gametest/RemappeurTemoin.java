package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.colony.FarmChoice;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.MineCollect;
import fr.kodistan.interregne.garrison.TourelleTirs;
import fr.kodistan.interregne.mines.MinesData;
import fr.kodistan.interregne.production.ArtisanRecipes;
import fr.kodistan.interregne.production.FarmFieldsData;
import fr.kodistan.interregne.production.Farms;
import fr.kodistan.interregne.production.ServiceHuts;
import fr.kodistan.interregne.production.Workshops;
import fr.kodistan.interregne.region.DepotCollect;
import fr.kodistan.interregne.region.RegionData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * L'arbitre du déplacement d'un bâtiment : il refait le calcul par un autre chemin (sur la colonie enregistrée, pas sur les
 * objets de MineColonies) et sans rien emprunter au code qu'il contrôle, pas même sa rotation. Un champ oublié par l'un se voit
 * chez l'autre.
 */
final class RemappeurTemoin
{
    /** Le numéro du dernier déplacement doit changer, l'histoire garde ses positions, et les terres se comparent à part : elles dépendent des chunks, pas d'une rotation. */
    private static final Set<String> RACINES_IGNOREES = Set.of("event_desc_manager", "colonyclaimdata", "interregne_deplacement");
    /** Les galeries repartent à neuf : contrôlées à part. */
    private static final Set<String> GALERIES = Set.of("levels", "activeNodeNode", "oldNodeNode");
    /** Des coordonnées de plan ou un décalage, pas des positions du monde. */
    private static final Set<String> PAS_DES_POSITIONS = Set.of("newProgressPos", "workingoffset");

    /** Zone de coupe du bûcheron : elle suit entière, ou pas du tout. */
    private static final String COUPE_DEBUT = "startRestrictionPosition";
    private static final String COUPE_FIN   = "endRestrictionPosition";

    private static final Pattern CLE_HUTTE = Pattern.compile("(\\d+:)(-?\\d+)");
    private static final Pattern CLE_TAMIS = Pattern.compile("(.*\\|)(-?\\d+)(#\\d+)");

    private final BlockPos avant;
    private final BlockPos apres;
    private final int      quarts;
    private final BlockPos min;
    private final BlockPos max;

    /**
     * @param quarts quarts de tour dans le sens des aiguilles d'une montre, vu de dessus
     */
    RemappeurTemoin(final BlockPos avant, final BlockPos apres, final int quarts, final BlockPos min, final BlockPos max)
    {
        this.avant = avant;
        this.apres = apres;
        this.quarts = quarts;
        this.min = min;
        this.max = max;
    }

    boolean dedans(final BlockPos p)
    {
        return p.getX() >= min.getX() && p.getX() <= max.getX() && p.getY() >= min.getY() && p.getY() <= max.getY()
          && p.getZ() >= min.getZ() && p.getZ() <= max.getZ();
    }

    BlockPos deplacer(final BlockPos p)
    {
        int x = p.getX() - avant.getX();
        int z = p.getZ() - avant.getZ();
        for (int i = 0; i < quarts; i++)
        {
            final int ancienX = x;
            x = -z;
            z = ancienX;
        }
        return new BlockPos(apres.getX() + x, apres.getY() + p.getY() - avant.getY(), apres.getZ() + z);
    }

    BlockPos suivre(final BlockPos p)
    {
        return dedans(p) && !p.equals(BlockPos.ZERO) ? deplacer(p) : p;
    }

    // ---- La colonie enregistrée

    /** La colonie telle qu'elle doit être enregistrée après le déplacement. */
    CompoundTag remapper(final CompoundTag colonie)
    {
        final Set<BlockPos> carrieres = new HashSet<>();
        final Set<BlockPos> mines = new HashSet<>();
        for (final Tag tag : colonie.getCompound("buildingManager").getList("buildings", Tag.TAG_COMPOUND))
        {
            final CompoundTag batiment = (CompoundTag) tag;
            final BlockPos position = lire(batiment.getCompound("location"));
            if (batiment.getString("type").endsWith("quarry"))
            {
                carrieres.add(position);
            }
            if (batiment.getString("type").endsWith("miner") && dedans(position))
            {
                mines.add(position);
            }
        }
        final CompoundTag resultat = (CompoundTag) copier(colonie, "");
        final ListTag ordres = new ListTag();
        for (final Tag tag : colonie.getCompound("work").getList("workOrders", Tag.TAG_COMPOUND))
        {
            final CompoundTag ordre = (CompoundTag) tag;
            final BlockPos lieu = lire(ordre.getCompound("location"));
            final boolean fosse = ordre.contains("pos") && carrieres.contains(lieu.above(2));
            if (ordre.contains("pos") && !fosse && mines.contains(lire(ordre.getCompound("pos"))))
            {
                continue;
            }
            final CompoundTag copie = (CompoundTag) copier(ordre, "/work/workOrders");
            if (fosse ? dedans(lieu.above(2)) : dedans(lieu))
            {
                copie.put("location", ecrire(deplacer(lieu)));
                copie.putByte("rotMir", tourner(ordre.getByte("rotMir")));
            }
            else
            {
                copie.put("location", ecrire(lieu));
                copie.putByte("rotMir", ordre.getByte("rotMir"));
            }
            ordres.add(copie);
        }
        resultat.getCompound("work").put("workOrders", ordres);
        return resultat;
    }

    private Tag copier(final Tag tag, final String chemin)
    {
        if (tag instanceof CompoundTag compose)
        {
            final BlockPos position = lire(compose);
            if (position != null)
            {
                return ecrire(suivre(position));
            }
            final CompoundTag copie = new CompoundTag();
            for (final String cle : compose.getAllKeys())
            {
                final Tag valeur = compose.get(cle);
                if (PAS_DES_POSITIONS.contains(cle))
                {
                    copie.put(cle, valeur.copy());
                }
                else if (cle.equals("Pos") && valeur instanceof LongTag nombre)
                {
                    copie.putLong(cle, suivre(BlockPos.of(nombre.getAsLong())).asLong());
                }
                else
                {
                    copie.put(cle, copier(valeur, chemin + "/" + cle));
                }
            }
            if (compose.getCompound("data").getIntArray("radius").length == 4 && dedans(lire(compose.getCompound("position"))))
            {
                // Largeurs d'un champ, rangées sud, ouest, nord, est : le sens des aiguilles d'une montre
                final int[] largeurs = compose.getCompound("data").getIntArray("radius");
                final int[] tournees = new int[4];
                for (int i = 0; i < 4; i++)
                {
                    tournees[(i + quarts) % 4] = largeurs[i];
                }
                copie.getCompound("data").putIntArray("radius", tournees);
            }
            if (chemin.equals("/buildingManager/buildings"))
            {
                batiment(compose, copie);
            }
            return copie;
        }
        if (tag instanceof ListTag liste)
        {
            final ListTag copie = new ListTag();
            liste.forEach(element -> copie.add(copier(element, chemin)));
            return copie;
        }
        if (tag instanceof IntArrayTag tableau && tableau.size() == 3)
        {
            final int[] p = tableau.getAsIntArray();
            final BlockPos position = suivre(new BlockPos(p[0], p[1], p[2]));
            return new IntArrayTag(new int[] {position.getX(), position.getY(), position.getZ()});
        }
        return tag.copy();
    }

    private void batiment(final CompoundTag avant, final CompoundTag copie)
    {
        final int[] debut = avant.getIntArray(COUPE_DEBUT);
        final int[] fin = avant.getIntArray(COUPE_FIN);
        if (debut.length == 3 && fin.length == 3
          && !(dedans(new BlockPos(debut[0], debut[1], debut[2])) && dedans(new BlockPos(fin[0], fin[1], fin[2]))))
        {
            copie.putIntArray(COUPE_DEBUT, debut);
            copie.putIntArray(COUPE_FIN, fin);
        }
        if (!dedans(lire(avant.getCompound("location"))))
        {
            copie.put("corner1", avant.get("corner1").copy());
            copie.put("corner2", avant.get("corner2").copy());
            return;
        }
        copie.putByte("rotMir", tourner(avant.getByte("rotMir")));
        final BlockPos a = deplacer(lire(avant.getCompound("corner1")));
        final BlockPos b = deplacer(lire(avant.getCompound("corner2")));
        copie.put("corner1", ecrire(BlockPos.min(a, b)));
        copie.put("corner2", ecrire(BlockPos.max(a, b)));
    }

    /** Les quatre premiers sens sont sans miroir, les quatre suivants avec : le quart de tour reste dans son groupe. */
    private byte tourner(final byte sens)
    {
        return (byte) (sens / 4 * 4 + (sens % 4 + quarts) % 4);
    }

    private static BlockPos lire(final CompoundTag tag)
    {
        return tag.size() == 3 && tag.contains("x", Tag.TAG_INT) && tag.contains("y", Tag.TAG_INT) && tag.contains("z", Tag.TAG_INT)
          ? new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z")) : null;
    }

    private static CompoundTag ecrire(final BlockPos p)
    {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("x", p.getX());
        tag.putInt("y", p.getY());
        tag.putInt("z", p.getZ());
        return tag;
    }

    /**
     * Les différences entre deux colonies enregistrées. L'ordre des listes ne compte pas : beaucoup sortent d'une table dont
     * l'ordre dépend des positions.
     */
    static List<String> comparer(final CompoundTag attendu, final CompoundTag obtenu)
    {
        final List<String> ecarts = new ArrayList<>();
        comparer(attendu, obtenu, "", ecarts);
        return ecarts;
    }

    private static void comparer(final CompoundTag attendu, final CompoundTag obtenu, final String chemin, final List<String> ecarts)
    {
        final Set<String> cles = new HashSet<>(attendu.getAllKeys());
        cles.addAll(obtenu.getAllKeys());
        for (final String cle : cles)
        {
            if (chemin.isEmpty() && RACINES_IGNOREES.contains(cle) || GALERIES.contains(cle))
            {
                continue;
            }
            final Tag a = attendu.get(cle);
            final Tag b = obtenu.get(cle);
            final String ici = chemin + "/" + cle;
            if (a instanceof CompoundTag ca && b instanceof CompoundTag cb)
            {
                comparer(ca, cb, ici, ecarts);
            }
            else if (a instanceof ListTag la && b instanceof ListTag lb)
            {
                comparer(la, lb, ici, ecarts);
            }
            else if (!canonique(a).equals(canonique(b)))
            {
                ecarts.add(ici + " : attendu " + canonique(a) + ", obtenu " + canonique(b));
            }
        }
    }

    private static void comparer(final ListTag attendu, final ListTag obtenu, final String chemin, final List<String> ecarts)
    {
        final List<Tag> manquants = new ArrayList<>(attendu);
        final List<Tag> enTrop = new ArrayList<>();
        final List<String> textes = new ArrayList<>(manquants.stream().map(RemappeurTemoin::canonique).toList());
        for (final Tag element : obtenu)
        {
            final int rang = textes.indexOf(canonique(element));
            if (rang < 0)
            {
                enTrop.add(element);
            }
            else
            {
                textes.remove(rang);
                manquants.remove(rang);
            }
        }
        // Un élément différent se décrit champ par champ : un bâtiment entier serait illisible
        if (manquants.size() == enTrop.size() && manquants.stream().allMatch(CompoundTag.class::isInstance))
        {
            for (int i = 0; i < manquants.size(); i++)
            {
                comparer((CompoundTag) manquants.get(i), (CompoundTag) enTrop.get(i), chemin + "[" + i + "]", ecarts);
            }
            return;
        }
        manquants.forEach(tag -> ecarts.add(chemin + " : il manque " + canonique(tag)));
        enTrop.forEach(tag -> ecarts.add(chemin + " : en trop " + canonique(tag)));
    }

    private static String canonique(final Tag tag)
    {
        if (tag instanceof CompoundTag compose)
        {
            final Map<String, String> champs = new TreeMap<>();
            compose.getAllKeys().stream().filter(cle -> !GALERIES.contains(cle)).forEach(cle -> champs.put(cle, canonique(compose.get(cle))));
            return champs.toString();
        }
        if (tag instanceof ListTag liste)
        {
            return liste.stream().map(RemappeurTemoin::canonique).sorted().toList().toString();
        }
        return String.valueOf(tag);
    }

    // ---- Les données du mod

    /** Ce que le mod range par position, dit en texte : la plupart de ces tables ne sont dans aucune sauvegarde. */
    static Map<String, String> cartes(final ServerLevel level)
    {
        return cartes(level, pos -> pos);
    }

    /** Les mêmes, telles qu'elles doivent être après le déplacement. */
    Map<String, String> cartesAttendues(final ServerLevel level)
    {
        return cartes(level, this::suivre);
    }

    private static Map<String, String> cartes(final ServerLevel level, final UnaryOperator<BlockPos> place)
    {
        final Map<String, String> cartes = new TreeMap<>();
        for (final String nom : List.of("COMPOST", "LEFTOVER", "CARRIED", "LAST_COMPOST", "CARE", "CURED", "FED"))
        {
            cartes.put("ServiceHuts." + nom, decrire(table(ServiceHuts.class, nom, null), place));
        }
        for (final String nom : List.of("HEAT", "MESH_LIFE", "MESH_GONE_SINCE"))
        {
            cartes.put("Workshops." + nom, decrire(table(Workshops.class, nom, null), place));
        }
        cartes.put("FarmChoice.PENDING_CROP", decrire(table(FarmChoice.class, "PENDING_CROP", null), place));
        cartes.put("ArtisanRecipes.SYNCED", decrire(table(ArtisanRecipes.class, "SYNCED", null), place));
        cartes.put("TourelleTirs.ETATS", decrire(table(TourelleTirs.class, "ETATS", null), place));
        cartes.put("MineCollect.STARTS", decrire(table(MineCollect.class, "STARTS", null), place));
        cartes.put("DepotCollect.STARTS", decrire(table(DepotCollect.class, "STARTS", null), place));
        cartes.put("Farms.crops", decrire(cultures(level), place));
        cartes.put("FarmFieldsData.cellsOfHut", decrire(table(FarmFieldsData.class, "cellsOfHut", FarmFieldsData.get(level)), place));
        cartes.put("FarmFieldsData.hutOfCell", decrire(table(FarmFieldsData.class, "hutOfCell", FarmFieldsData.get(level)), place));
        cartes.put("MinesData.huts", decrire(table(MinesData.class, "huts", MinesData.of(level.getServer())), place));
        cartes.put("RegionalTreasury", decrire(lire(RegionalTreasury.class, "treasuries", RegionalTreasury.get(level.getServer())), place));
        cartes.put("RegionData.comptoirs", decrire(table(RegionData.class, "comptoirs", RegionData.get(level.getServer())), place));
        return cartes;
    }

    /** Une table du mod, pour la lire ou la remplir dans un test. */
    @SuppressWarnings("unchecked")
    static Map<Object, Object> table(final Class<?> classe, final String nom, final Object objet)
    {
        return (Map<Object, Object>) lire(classe, nom, objet);
    }

    static Map<Object, Object> cultures(final ServerLevel level)
    {
        try
        {
            final Class<?> data = Class.forName(Farms.class.getName() + "$Data");
            final Method get = data.getDeclaredMethod("get", net.minecraft.server.MinecraftServer.class);
            get.setAccessible(true);
            return table(data, "crops", get.invoke(null, level.getServer()));
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    static Object lire(final Class<?> classe, final String nom, final Object objet)
    {
        for (Class<?> parent = classe; parent != null; parent = parent.getSuperclass())
        {
            try
            {
                final Field champ = parent.getDeclaredField(nom);
                champ.setAccessible(true);
                return champ.get(objet);
            }
            catch (final NoSuchFieldException e)
            {
                // Peut-être chez le parent
            }
            catch (final IllegalAccessException e)
            {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException(classe.getSimpleName() + "." + nom + " n'existe plus");
    }

    private static String decrire(final Object objet, final UnaryOperator<BlockPos> place)
    {
        if (objet == null)
        {
            return "null";
        }
        if (objet instanceof BlockPos pos)
        {
            return place.apply(pos).toShortString();
        }
        if (objet instanceof String texte)
        {
            return cle(texte, place);
        }
        if (objet instanceof Map<?, ?> table)
        {
            final Map<String, String> champs = new TreeMap<>();
            table.forEach((cle, valeur) -> champs.put(decrire(cle, place), decrire(valeur, place)));
            return champs.toString();
        }
        if (objet instanceof Collection<?> collection)
        {
            return collection.stream().map(element -> decrire(element, place)).sorted().toList().toString();
        }
        if (objet.getClass().isArray())
        {
            final List<String> elements = new ArrayList<>();
            for (int i = 0; i < Array.getLength(objet); i++)
            {
                elements.add(decrire(Array.get(objet, i), place));
            }
            return elements.toString();
        }
        if (objet instanceof Enum<?> || objet instanceof Vec3 || !objet.getClass().getName().startsWith("fr.kodistan."))
        {
            return objet.toString();
        }
        final Map<String, String> champs = new TreeMap<>();
        for (final Field champ : objet.getClass().getDeclaredFields())
        {
            // Le départ des flèches d'une tourelle est recalculé à la nouvelle place, il n'est pas transféré
            if (!Modifier.isStatic(champ.getModifiers()) && !champ.getName().startsWith("origines"))
            {
                champs.put(champ.getName(), decrire(lire(objet.getClass(), champ.getName(), objet), place));
            }
        }
        return champs.toString();
    }

    private static String cle(final String texte, final UnaryOperator<BlockPos> place)
    {
        final Matcher hutte = CLE_HUTTE.matcher(texte);
        if (hutte.matches())
        {
            return hutte.group(1) + place.apply(BlockPos.of(Long.parseLong(hutte.group(2)))).asLong();
        }
        final Matcher tamis = CLE_TAMIS.matcher(texte);
        return tamis.matches() ? tamis.group(1) + place.apply(BlockPos.of(Long.parseLong(tamis.group(2)))).asLong() + tamis.group(3) : texte;
    }
}
