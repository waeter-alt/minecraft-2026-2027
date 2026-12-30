package fr.kodistan.interregne.deplacement;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.colony.PlacementOverlap;
import net.minecraft.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Les plans d'un déplacement, lus une fois. Structurize relit et décompresse le fichier à chaque appel : le même plan d'un entrepôt
 * de niveau 5 l'était six fois dans le tick du déplacement, et gelait le serveur près d'une demi-seconde. {@link #prets} les fait
 * lire hors du tick. Fil du serveur seulement. Un plan rendu est partagé : ne jamais le retourner ni le modifier.
 */
final class PlansLus
{
    /** Les plans d'un pack ne changent qu'entre deux parties ; les garder plus longtemps ne servirait qu'à tenir de la mémoire. */
    private static final long GARDE_MS = 30_000;

    private record Cle(String pack, String chemin, RotationMirror sens)
    {
    }

    private static final Map<Cle, Optional<Blueprint>> LUS = new HashMap<>();
    private static final Map<Cle, CompletableFuture<Blueprint>> EN_LECTURE = new LinkedHashMap<>();
    private static long servi;

    private PlansLus()
    {
    }

    /** Le plan tourné ainsi, ou null s'il est introuvable. */
    @Nullable
    static Blueprint lire(final ServerLevel level, final String pack, final String chemin, final RotationMirror sens)
    {
        servi = Util.getMillis();
        final Cle cle = new Cle(pack, chemin, sens);
        Optional<Blueprint> plan = LUS.get(cle);
        if (plan == null)
        {
            EN_LECTURE.remove(cle);
            plan = tourner(level, sens, () -> StructurePacks.getBlueprint(pack, chemin, true, level.registryAccess()));
            LUS.put(cle, plan);
        }
        return plan.orElse(null);
    }

    private static Optional<Blueprint> tourner(final ServerLevel level, final RotationMirror sens, final java.util.function.Supplier<Blueprint> lecture)
    {
        try
        {
            final Blueprint plan = lecture.get();
            if (plan != null)
            {
                plan.setRotationMirror(sens, level);
            }
            return Optional.ofNullable(plan);
        }
        catch (final RuntimeException e)
        {
            return Optional.empty();
        }
    }

    /**
     * Fait lire par un autre fil ce que {@link Deplacement} demandera. Appelé à chaque tick d'attente ; un plan tourné par tick.
     *
     * @return vrai quand tout est là. Un plan oublié ici serait lu au moment voulu, en plus lent
     */
    static boolean prets(final ServerLevel level, final List<IBuilding> famille, final Rotation rotation)
    {
        servi = Util.getMillis();
        for (final Cle cle : attendus(famille, rotation))
        {
            if (!LUS.containsKey(cle))
            {
                EN_LECTURE.computeIfAbsent(cle, c -> StructurePacks.getBlueprintFuture(c.pack(), c.chemin(), true, level.registryAccess()));
            }
        }
        for (final var lecture : EN_LECTURE.entrySet())
        {
            if (lecture.getValue().isDone())
            {
                LUS.put(lecture.getKey(), tourner(level, lecture.getKey().sens(), lecture.getValue()::join));
                EN_LECTURE.remove(lecture.getKey());
                break;
            }
        }
        return EN_LECTURE.isEmpty();
    }

    private static Set<Cle> attendus(final List<IBuilding> famille, final Rotation rotation)
    {
        final Set<Cle> cles = new LinkedHashSet<>();
        for (final IBuilding b : famille)
        {
            final String pack = b.getStructurePack();
            final String chemin = b.getBlueprintPath();
            if (pack == null || chemin == null || CaptureBatiment.seulBloc(b))
            {
                continue;
            }
            final RotationMirror avant = CaptureBatiment.sens(b);
            final RotationMirror apres = avant.rotate(rotation);
            final int niveau = Math.max(1, b.getBuildingLevel());
            final String actuel = PlacementOverlap.cheminNiveau(chemin, niveau);
            cles.add(new Cle(pack, actuel == null ? chemin : actuel, avant));
            if (b == famille.getFirst())
            {
                cles.add(new Cle(pack, actuel == null ? chemin : actuel, apres));
                cles.add(new Cle(pack, chemin, apres));
            }
            for (int n = 1; n < niveau && actuel != null; n++)
            {
                cles.add(new Cle(pack, PlacementOverlap.cheminNiveau(chemin, n), avant));
            }
        }
        return cles;
    }

    /** À chaque tick : personne n'en a plus l'usage. */
    static void oublierVieux()
    {
        if ((!LUS.isEmpty() || !EN_LECTURE.isEmpty()) && Util.getMillis() - servi > GARDE_MS)
        {
            oublier();
        }
    }

    static void oublier()
    {
        LUS.clear();
        EN_LECTURE.clear();
    }
}
