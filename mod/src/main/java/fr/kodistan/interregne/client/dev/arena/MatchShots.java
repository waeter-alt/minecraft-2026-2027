package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.match.MatchKeys;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.EventBannerHud;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.InfluenceGauge;
import fr.kodistan.interregne.client.arena.match.SuiviMatch;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the match screen (docs/oneshot/arenes-combat-conception.md, 8.3): {@code arene-match} for all of
 * {@link #NOMS}, or one by name. The states are fake, as the server would send them; the texts and places are the real
 * ones. They prove what is drawn, not that it is sent, nor when.
 */
public final class MatchShots
{
    private static final List<String> NOMS = List.of("arene-match-libre", "arene-match-moi", "arene-match-conteste", "arene-match-ennemi",
      "arene-match-pris", "arene-match-dos", "arene-match-alerte", "arene-match-eruption", "arene-match-largage", "arene-match-coffre",
      "arene-match-kill", "arene-match-prime", "arene-match-pris-ennemi", "arene-match-serie", "arene-match-porteur", "arene-match-porte",
      "arene-match-attente", "arene-match-deux-collines", "arene-match-sans-sorts", "arene-match-reprends", "arene-match-aide",
      "arene-match-bloque", "arene-match-abandon", "arene-match-panne", "arene-match-long");

    /** A weapon with spells: the spell bar shows, the bonuses go beside it. */
    private static final ResourceLocation BATON = ResourceLocation.fromNamespaceAndPath("wizards", "staff_fire");
    private static final UUID ENNEMI = UUID.nameUUIDFromBytes("Ragnhild".getBytes());
    private static final String LONG = "WWWWWWWWWWWWWWWW";
    private static final List<ArenaStatePayload.Bonus> DEUX = List.of(new ArenaStatePayload.Bonus("hate", 315, 400),
      new ArenaStatePayload.Bonus("bouclier", 55, 600));
    private static final List<ArenaStatePayload.Bonus> CINQ = List.of(new ArenaStatePayload.Bonus("hate", 315, 400),
      new ArenaStatePayload.Bonus("bond", 255, 400), new ArenaStatePayload.Bonus("rage", 3015, 3600), new ArenaStatePayload.Bonus("bouclier", 55, 600),
      new ArenaStatePayload.Bonus("peau_de_fer", 215, 240));

    /** What the hand held before, put back by {@link #reset}. */
    @Nullable
    private static ItemStack enMain;
    private static int place;

    private MatchShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (spec.equals("arene-match"))
        {
            NOMS.forEach(nom -> add(targets, nom));
            return true;
        }
        if (!NOMS.contains(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target(spec, 10, () -> ouvrir(spec)));
        return true;
    }

    /** What a target froze for its capture, back to rest before the next one. */
    static void reset()
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (enMain != null && player != null)
        {
            player.getInventory().setItem(place, enMain);
        }
        enMain = null;
        InfluenceGauge.demo(false);
    }

    private static void ouvrir(final String spec)
    {
        final Minecraft mc = Minecraft.getInstance();
        final LocalPlayer player = mc.player;
        mc.gui.clear();
        player.setXRot(0F);
        player.xRotO = 0F;
        place = player.getInventory().selected;
        enMain = player.getInventory().getItem(place);
        player.getInventory().setItem(place, spec.equals("arene-match-sans-sorts") ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(BATON)));

        final String nom = player.getGameProfile().getName();
        final Scene s = new Scene(player);
        switch (spec.substring("arene-match-".length()))
        {
            case "libre" -> s.cercle("forge", s.devant(10, -2), 0F, "", false, 0, false);
            case "moi" -> s.cercle("forge", player.position(), 0.4F, nom, false, 1, true);
            case "conteste" -> s.cercle("forge", player.position(), 0.58F, nom, true, 2, true);
            case "ennemi" -> s.cercle("forge", s.devant(10, -2), 0.5F, "Ragnhild", false, 1, false);
            // The bar is still the other side's: the circle on the ground has the panel's colour all the same
            case "reprends" -> s.cercle("forge", player.position(), 0.6F, "Ragnhild", false, 1, true);
            case "aide" -> s.cercle("forge", s.devant(10, -2), 0.6F, "Ragnhild", false, 1, true);
            case "bloque" -> s.cercle("forge", s.devant(10, -2), 0.6F, nom, false, 1, false);
            case "abandon" -> s.cercle("forge", s.devant(10, -2), 0.6F, "Ragnhild", false, 0, false);
            case "pris" ->
            {
                s.cercle("forge", s.devant(14, 5), 0F, "", false, 0, false).putInt("attente", 8 * 20);
                s.annonce = () -> annonce(ArenaEventPayload.objective(player.getUUID(), nom, -1, "forge"), true, true, 5, null);
            }
            case "dos" ->
            {
                s.cercle("forge", s.devant(-10, 3), 0F, "", false, 0, false);
                s.coffre(s.devant(-6, -16), 0);
            }
            case "alerte" ->
            {
                s.cercle("forge", s.devant(10, -2), 0F, "", false, 0, false);
                s.evenement("eruption", ArenaGimmickPayload.WARNING, 7 * 20, 200);
            }
            case "eruption" ->
            {
                s.cercle("forge", s.devant(10, -2), 0F, "", false, 0, false);
                s.evenement("eruption", ArenaGimmickPayload.ACTIVE, 12 * 20, 300);
            }
            case "largage" ->
            {
                s.cercle("forge", s.devant(10, -5), 0F, "", false, 0, false);
                s.coffre(s.devant(18, 6), 12 * 20);
                s.annonce = () -> annonce(ArenaEventPayload.airdrop(false), false, false, 0, null);
            }
            case "coffre" ->
            {
                s.cercle("forge", s.devant(10, -5), 0F, "", false, 0, false);
                s.coffre(s.devant(12, 4), 0);
            }
            case "kill" ->
            {
                s.cercle("forge", s.devant(10, -2), 0F, "", false, 0, false);
                s.annonce = () -> annonce(kill(1, 0), true, true, 5, null);
            }
            case "prime" ->
            {
                s.cercle("forge", s.devant(10, -2), 0F, "", false, 0, false);
                s.prime = new ArenaGimmickPayload.Bounty(player.getUUID(), nom, 6, 3, player.position());
                s.annonce = () -> SuiviMatch.demoPrime(300);
            }
            case "pris-ennemi" ->
            {
                s.cercle("forge", s.devant(14, 5), 0F, "", false, 0, false).putInt("attente", 8 * 20);
                s.annonce = () -> annonce(ArenaEventPayload.objective(ENNEMI, "Ragnhild", -1, "forge"), false, false, 0, null);
            }
            case "serie" ->
            {
                s.cercle("forge", s.devant(10, -2), 0F, "", false, 0, false);
                s.annonce = () -> annonce(kill(5, 2), true, true, 12, "plein");
            }
            case "porteur" ->
            {
                s.arene = "jungle";
                final CompoundTag porteur = s.objectif("relique", ArenaObjectives.CARRIER, s.devant(12, 3), 0.4F, "Ragnhild", false);
                porteur.putUUID("porteur", ENNEMI);
                porteur.putInt("reste", 18 * 20);
                s.prochain("orage", 41);
            }
            case "porte" ->
            {
                s.arene = "portes";
                s.objectif("porte_doree", ArenaObjectives.DOOR, s.devant(16, -3), 0F, "", false).putInt("reste", 9 * 20);
                s.prochain("brouillage", 33);
            }
            case "attente" ->
            {
                s.arene = "piege";
                s.cercle("noyau", s.devant(14, 4), 0F, "", false, 0, false).putInt("attente", 24 * 20);
                s.prochain("surtension", 58);
            }
            case "deux-collines" ->
            {
                s.arene = "croissant";
                s.cercle("feu_tour", s.devant(12, 6), 0F, "", false, 0, false);
                s.cercle("feu_tour", s.devant(30, -12), 0.5F, "Ragnhild", false, 1, false);
                s.prochain("blizzard", 64);
            }
            case "sans-sorts" ->
            {
                s.cercle("forge", s.devant(10, -2), 0F, "", false, 0, false);
                s.bonus = CINQ;
            }
            case "panne" ->
            {
                s.arene = "tenebres";
                s.prochain("panne", 50);
            }
            default ->
            {
                // The longest of everything: names, effect, bonuses, a full feed, the bounty
                s.arene = "jungle";
                s.objectif("relique", ArenaObjectives.CARRIER, s.devant(12, 3), 0F, "", false);
                s.evenement("maelstrom", ArenaGimmickPayload.ACTIVE, 12 * 20, 300);
                s.bonus = CINQ;
                s.prime = new ArenaGimmickPayload.Bounty(player.getUUID(), nom, 6, 3, player.position());
                s.annonce = () -> annonce(ArenaEventPayload.objective(ENNEMI, LONG, -1, "relique"), false, false, 0, null);
            }
        }
        s.montrer();
    }

    private static void annonce(final ArenaEventPayload event, final boolean moi, final boolean mien, final int gain, @Nullable final String recompense)
    {
        SuiviMatch.demo(event, moi, mien, gain, recompense, 900);
        InfluenceGauge.demo(gain > 0);
    }

    private static ArenaEventPayload kill(final int serie, final int multi)
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        return new ArenaEventPayload(ArenaEventPayload.Kind.KILL, player.getUUID(), player.getGameProfile().getName(), -1, ENNEMI, "Ragnhild", 7,
          serie, multi, false, true);
    }

    /** One state of a match, the Forge's with the next eruption in 72 s unless told otherwise. */
    private static final class Scene
    {
        private final LocalPlayer player;
        private final List<ArenaGimmickPayload.Objective> objectifs = new ArrayList<>();
        private final ListTag details = new ListTag();
        private final ListTag coffres = new ListTag();
        private final CompoundTag dedans = new CompoundTag();
        private final CompoundTag extra = new CompoundTag();
        private String arene = "feu";
        private String evenement = "";
        private int phase = ArenaGimmickPayload.REST;
        private int reste;
        private int duree;
        private ArenaGimmickPayload.Bounty prime = ArenaGimmickPayload.Bounty.NONE;
        private List<ArenaStatePayload.Bonus> bonus = DEUX;
        private Runnable annonce = () -> SuiviMatch.demo((fr.kodistan.interregne.client.arena.match.Annonce) null, 0);

        private Scene(final LocalPlayer player)
        {
            this.player = player;
            prochain("eruption", 72);
        }

        private Vec3 devant(final double ahead, final double side)
        {
            final Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
            return player.position().add(look.scale(ahead)).add(new Vec3(-look.z, 0, look.x).scale(side));
        }

        private CompoundTag objectif(final String id, final String type, final Vec3 at, final float barre, final String tient, final boolean conteste)
        {
            final CompoundTag detail = new CompoundTag();
            detail.putInt("i", objectifs.size());
            details.add(detail);
            objectifs.add(new ArenaGimmickPayload.Objective(id, type, at, barre, -1, tient, conteste, false));
            return detail;
        }

        private CompoundTag cercle(final String id, final Vec3 at, final float barre, final String tient, final boolean conteste, final int camps,
          final boolean moi)
        {
            final CompoundTag detail = objectif(id, ArenaObjectives.ZONE, at, barre, tient, conteste);
            detail.putFloat("rayon", 4F);
            detail.putFloat("hauteur", 4F);
            if (!dedans.contains(id))
            {
                final CompoundTag compte = new CompoundTag();
                compte.putInt(MatchKeys.CAMPS, camps);
                compte.putBoolean(MatchKeys.MOI, moi);
                dedans.put(id, compte);
            }
            return detail;
        }

        private void prochain(final String id, final int secondes)
        {
            final CompoundTag tag = new CompoundTag();
            tag.putString(MatchKeys.ID, id);
            tag.putLong(MatchKeys.A, player.level().getGameTime() + secondes * 20L + 15);
            extra.put(MatchKeys.PROCHAIN, tag);
        }

        private void evenement(final String id, final int phase, final int reste, final int duree)
        {
            evenement = id;
            this.phase = phase;
            this.reste = reste;
            this.duree = duree;
        }

        private void coffre(final Vec3 at, final int ticks)
        {
            final CompoundTag tag = new CompoundTag();
            tag.putInt(MatchKeys.X, (int) Math.floor(at.x));
            tag.putInt(MatchKeys.Y, (int) Math.floor(at.y));
            tag.putInt(MatchKeys.Z, (int) Math.floor(at.z));
            tag.putLong(MatchKeys.A, player.level().getGameTime() + ticks + 15);
            tag.putString(MatchKeys.ETAT, ticks > 0 ? MatchKeys.ANNONCE : MatchKeys.AU_SOL);
            coffres.add(tag);
        }

        private void montrer()
        {
            EventBannerHud.freeze(true);
            ClientArena.demo(new ArenaEnterPayload(arene, "Les Forges", "fermee"), new ArenaStatePayload(4, 37, bonus, 0, 0, "base"), 60_000);
            ligne("Brumelin", "Aldric", 1);
            ligne("Ragnhild", "Sigebert", 3);
            ligne(player.getGameProfile().getName(), "Chevalier_Brumel", 4);
            extra.put(ArenaObjectives.EXTRA_LIST, details);
            extra.put(MatchKeys.DEDANS, dedans);
            extra.put(MatchKeys.COFFRES, coffres);
            extra.putInt(MatchKeys.GAIN_OBJECTIF, 5);
            extra.putInt(MatchKeys.GAIN_KILL, 5);
            GimmickHudLayer.demo(new ArenaGimmickPayload(arene, evenement, phase, reste, duree, objectifs, prime, false, extra));
            annonce.run();
        }

        private void ligne(final String tueur, final String victime, final int serie)
        {
            final boolean moi = tueur.equals(player.getGameProfile().getName());
            ClientArena.onEvent(new ArenaEventPayload(ArenaEventPayload.Kind.KILL, moi ? player.getUUID() : UUID.nameUUIDFromBytes(tueur.getBytes()),
              tueur, 7, UUID.nameUUIDFromBytes(victime.getBytes()), victime, 8, serie, 0, false, true));
        }
    }
}
