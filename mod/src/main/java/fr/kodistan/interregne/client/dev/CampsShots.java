package fr.kodistan.interregne.client.dev;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.war.ClientSiegeBanners;
import fr.kodistan.interregne.network.CampsPayload;
import fr.kodistan.interregne.network.SiegeBannerSyncPayload;
import fr.kodistan.interregne.war.Camps;
import fr.kodistan.interregne.war.CampsVus;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * UiShot, le repère de l'étendard aux couleurs des camps : {@code camps-ton-etendard}, {@code camps-etendard-allie} et {@code camps-etendard-ennemi} (au bord
 * de l'écran, comme sur les maquettes), {@code camps-etendard-jauge} (droit devant, en train d'être pris), {@code camps-neutre}
 * (couleur de l'attaquant, sans nom). Étendard inventé à 90 blocs, aucun assaut : les contours des troupes n'y sont pas.
 */
final class CampsShots
{
    /** No colony has this id. */
    private static final int VILLE = -77;

    private CampsShots()
    {
    }

    static void add(final List<UiScenarios.Target> targets, final IColonyView colony)
    {
        cible(targets, "camps-ton-etendard", Camps.Etendard.TIEN, -80, 0);
        cible(targets, "camps-etendard-allie", Camps.Etendard.ALLIE, -80, 0);
        cible(targets, "camps-etendard-ennemi", Camps.Etendard.ENNEMI, -80, 0);
        cible(targets, "camps-etendard-jauge", Camps.Etendard.ENNEMI, 0, 0.6F);
        cible(targets, "camps-neutre", null, 80, 0);
    }

    /** @param angle where the banner stands, in degrees from the look: negative on the left */
    private static void cible(final List<UiScenarios.Target> targets, final String nom, @Nullable final Camps.Etendard etendard, final float angle,
      final float prise)
    {
        targets.add(new UiScenarios.Target(nom, 20, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            final Vec3 vers = Vec3.directionFromRotation(0, mc.player.getYRot() + angle).scale(90);
            ClientSiegeBanners.fake(List.of(new SiegeBannerSyncPayload.Entry(VILLE, BlockPos.containing(mc.player.position().add(vers)), 0xE0A020, prise,
              prise > 0 ? SiegeBannerSyncPayload.CAPTURING : SiegeBannerSyncPayload.STANDING, 8, "Bourg-Épine", "Grisemont")));
            CampsVus.recevoir(new CampsPayload(new IntOpenHashSet(), new IntOpenHashSet(), etendard == null ? Map.of() : Map.of(VILLE, etendard)));
            UiScenarios.apresCapture(() -> {
                ClientSiegeBanners.clear();
                CampsVus.vider();
            });
        }, Objects::isNull));
    }
}
