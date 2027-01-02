package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaSafeZones;
import fr.kodistan.interregne.arena.match.MatchKeys;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.EventBannerHud;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.InfluenceGauge;
import fr.kodistan.interregne.client.arena.accueil.Accueil;
import fr.kodistan.interregne.client.arena.match.SuiviMatch;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * UiShot captures of the match screen (docs/oneshot/arenes-combat-conception.md, 8.3): {@code arene-match} for all of
 * {@link #NOMS}, or one by name. The states are fake, as the server would send them; the texts and places are the real
 * ones. They prove what is drawn, not that it is sent, nor when.
 * <p>
 * Made for the real arena of the Feu (world « Arene Hub », {@code commands=…;execute as @a run essai arene feu}): the player is
 * put in front of the Forge, or in its circle. In any other world they are taken where the player stands, without the
 * targets of {@link #AU_FEU}.
 */
public final class MatchShots
{
    private static final List<String> NOMS = List.of("arene-match-libre", "arene-match-moi", "arene-match-conteste", "arene-match-ennemi",
      "arene-match-pris", "arene-match-dos", "arene-match-alerte", "arene-match-eruption", "arene-match-largage", "arene-match-coffre",
      "arene-match-kill", "arene-match-prime", "arene-match-pris-ennemi", "arene-match-serie", "arene-match-porteur", "arene-match-porte",
      "arene-match-attente", "arene-match-deux-collines", "arene-match-sans-sorts", "arene-match-reprends", "arene-match-aide",
      "arene-match-bloque", "arene-match-abandon", "arene-match-panne", "arene-match-long", "arene-match-barre");
    /** In the arena of the Feu only: the circle from its edge and from outside it, the clerk's room. */
    private static final List<String> AU_FEU = List.of("arene-match-bord-dedans", "arene-match-bord-dehors", "arene-match-cercle-dehors",
      "arene-match-guichet", "arene-match-guichet-face", "arene-match-guichet-dos");
    /** What each event says at its notice ({@code arene-match-avis-…}) and at its start ({@code arene-match-debut-…}), beside its arena's objective. */
    private static final List<String> EVENEMENTS = List.of("eruption", "blizzard", "orage", "brouillage", "panne", "maelstrom", "surtension", "frenesie");
    private static final String AVIS = "arene-match-avis-";
    private static final String DEBUT = "arene-match-debut-";
    /** The Forge's circle, as its file places it (data/interregne/arene/feu.json), and the south room. */
    private static final Vec3 FORGE = new Vec3(0.5, 93, 0.5);
    private static final Vec3 SALLE = new Vec3(0.5, 101, 46.5);
    private static final Vec3 GUICHET = new Vec3(3.5, 101, 44.5);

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
    /** A spell is being cast, its key held down. */
    private static boolean incante;
    private static int essai;

    private MatchShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (spec.equals("arene-match-evenements"))
        {
            EVENEMENTS.forEach(id -> {
                add(targets, AVIS + id);
                add(targets, DEBUT + id);
            });
            return true;
        }
        if (spec.equals("arene-match"))
        {
            NOMS.forEach(nom -> add(targets, nom));
            if (auFeu())
            {
                AU_FEU.forEach(nom -> add(targets, nom));
            }
            return true;
        }
        if (!NOMS.contains(spec) && !AU_FEU.contains(spec) && EVENEMENTS.stream().noneMatch(id -> spec.equals(AVIS + id) || spec.equals(DEBUT + id)))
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
        if (incante)
        {
            incante = false;
            Minecraft.getInstance().options.keyUse.setDown(false);
        }
    }

    private static boolean auFeu()
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension().location().getPath().equals("arene_feu");
    }

    private static void surLeServeur(final Consumer<ServerPlayer> quoi)
    {
        final Minecraft mc = Minecraft.getInstance();
        final UUID id = mc.player.getUUID();
        if (mc.getSingleplayerServer() != null)
        {
            mc.getSingleplayerServer().execute(() -> {
                final ServerPlayer joueur = mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                if (joueur != null)
                {
                    quoi.accept(joueur);
                }
            });
        }
    }

    /** Held there, feet in the air or not, on both sides at once. */
    private static void placer(final LocalPlayer player, final Vec3 pieds, final float lacet, final float tangage)
    {
        player.setNoGravity(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.moveTo(pieds.x, pieds.y, pieds.z, lacet, tangage);
        player.setYHeadRot(lacet);
        player.setOldPosAndRot();
        surLeServeur(joueur -> {
            joueur.setNoGravity(true);
            joueur.teleportTo(joueur.serverLevel(), pieds.x, pieds.y, pieds.z, lacet, tangage);
            // In a room, as if they had appeared there: anyone else is thrown out of it
            final ArenaLayout.SafeZone salle = ArenaSafeZones.zoneOf(joueur);
            if (salle != null)
            {
                ArenaSafeZones.allow(joueur, salle);
            }
        });
    }

    /** Where each target is seen from: the Forge ahead, from its circle when the player is meant to stand in it. */
    private static void placerAuFeu(final LocalPlayer player, final String nom)
    {
        final double table = sol(player, FORGE).y;
        switch (nom)
        {
            case "moi", "conteste", "reprends" -> placer(player, new Vec3(1.5, table, 3.5), 165, 16);
            // The camera is the player's eyes: a hand's breadth on either side of the circle's edge, 4 from its centre
            case "bord-dedans" -> placer(player, new Vec3(0.5, table, 4.4), 180, 16);
            case "bord-dehors" -> placer(player, new Vec3(0.5, table, 4.8), 180, 16);
            case "guichet" -> placer(player, SALLE, 180, 4);
            case "guichet-face", "guichet-dos" ->
            {
                final float vers = (float) Math.toDegrees(Math.atan2(-(GUICHET.x - SALLE.x), GUICHET.z - SALLE.z));
                placer(player, SALLE, nom.endsWith("dos") ? vers + 180 : vers, 4);
            }
            default -> placer(player, new Vec3(1.5, 96.5, 13.5), 176, 16);
        }
    }

    /** The ground under a point, or the point itself with none near. */
    private static Vec3 sol(final LocalPlayer player, final Vec3 at)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = (int) Math.floor(at.y) + 1; y > at.y - 24; y--)
        {
            final VoxelShape forme = player.level().getBlockState(pos.set(at.x, y, at.z)).getCollisionShape(player.level(), pos);
            if (!forme.isEmpty())
            {
                return new Vec3(at.x, y + forme.max(Direction.Axis.Y), at.z);
            }
        }
        return at;
    }

    private static void ouvrir(final String spec)
    {
        final Minecraft mc = Minecraft.getInstance();
        final LocalPlayer player = mc.player;
        mc.gui.clear();
        mc.gui.getChat().clearMessages(false);
        final String etat = spec.substring("arene-match-".length());
        if (auFeu())
        {
            placerAuFeu(player, etat);
        }
        else
        {
            player.setXRot(0F);
            player.xRotO = 0F;
        }
        place = player.getInventory().selected;
        enMain = player.getInventory().getItem(place);
        player.getInventory().setItem(place, spec.equals("arene-match-sans-sorts") ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(BATON)));

        final String nom = player.getGameProfile().getName();
        final Scene s = new Scene(player);
        if (spec.startsWith(AVIS) || spec.startsWith(DEBUT))
        {
            parle(s, spec.substring(spec.lastIndexOf('-') + 1), spec.startsWith(AVIS));
            s.montrer();
            return;
        }
        switch (etat)
        {
            case "libre" -> s.cercle("forge", s.forge(), 0F, "", false, 0, false);
            case "moi" -> s.cercle("forge", s.ici(), 0.4F, nom, false, 1, true);
            case "conteste" -> s.cercle("forge", s.ici(), 0.58F, nom, true, 2, true);
            case "ennemi" -> s.cercle("forge", s.forge(), 0.5F, "Ragnhild", false, 1, false);
            // The bar is still the other side's: the circle on the ground has the panel's colour all the same
            case "reprends" -> s.cercle("forge", s.ici(), 0.6F, "Ragnhild", false, 1, true);
            case "aide" -> s.cercle("forge", s.forge(), 0.6F, "Ragnhild", false, 1, true);
            case "bloque" -> s.cercle("forge", s.forge(), 0.6F, nom, false, 1, false);
            case "abandon" -> s.cercle("forge", s.forge(), 0.6F, "Ragnhild", false, 0, false);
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
                s.cercle("forge", s.forge(), 0F, "", false, 0, false);
                s.evenement("eruption", ArenaGimmickPayload.WARNING, 7 * 20, 200);
            }
            case "eruption" ->
            {
                s.cercle("forge", s.forge(), 0F, "", false, 0, false);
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
                s.cercle("forge", s.forge(), 0F, "", false, 0, false);
                s.annonce = () -> annonce(kill(1, 0), true, true, 5, null);
            }
            case "prime" ->
            {
                s.cercle("forge", s.forge(), 0F, "", false, 0, false);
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
                s.cercle("forge", s.forge(), 0F, "", false, 0, false);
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
                s.cercle("forge", s.forge(), 0F, "", false, 0, false);
                s.bonus = CINQ;
            }
            case "panne" ->
            {
                s.arene = "tenebres";
                s.prochain("panne", 50);
            }
            case "barre" ->
            {
                // All that stands or is written around the spell bar at once: armour, air, the item's name, the action bar, the chat, a spell cast
                s.cercle("forge", s.forge(), 0F, "", false, 0, false);
                final ItemStack baton = new ItemStack(BuiltInRegistries.ITEM.get(BATON));
                baton.set(DataComponents.CUSTOM_NAME, Component.literal("Bâton de feu du grand mage " + ++essai));
                player.getInventory().setItem(place, baton);
                final int tenu = place;
                surLeServeur(joueur -> joueur.getInventory().setItem(tenu, baton.copy()));
                mc.gui.getChat().addMessage(Component.literal("<Ragnhild> Une ligne de chat assez longue pour atteindre la barre de sorts"));
                player.setAirSupply(60);
                mc.gui.setOverlayMessage(Component.literal("Un message de la barre d'action"), false);
                mc.options.keyUse.setDown(true);
                incante = true;
            }
            case "bord-dedans", "bord-dehors" -> s.cercle("forge", FORGE, 0.4F, nom, false, 1, true);
            case "cercle-dehors" -> s.cercle("forge", FORGE, 0.5F, "Ragnhild", false, 1, false);
            case "guichet", "guichet-face", "guichet-dos" ->
            {
                s.cercle("forge", FORGE, 0F, "", false, 0, false);
                s.abri = true;
                s.bonus = List.of();
                s.annonce = () -> Accueil.demoGuichet("feu", "sud");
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

    private static void parle(final Scene s, final String id, final boolean avis)
    {
        switch (id)
        {
            case "blizzard" ->
            {
                s.cercle("feu_tour", s.devant(12, 3), 0F, "", false, 0, false);
                Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("interregne.arena.glace." + (avis ? "cold" : "frozen"))
                  .withStyle(net.minecraft.ChatFormatting.AQUA, net.minecraft.ChatFormatting.BOLD), false);
            }
            case "orage" -> s.objectif("relique", ArenaObjectives.CARRIER, s.devant(12, 3), 0F, "", false);
            case "brouillage" -> s.objectif("porte_doree", ArenaObjectives.DOOR, s.devant(16, -3), 0F, "", false).putInt("reste", 9 * 20);
            case "panne" -> s.objectif("flamme", ArenaObjectives.CARRIER, s.devant(12, 3), 0F, "", false);
            case "maelstrom" -> s.cercle("coeur", s.devant(12, 3), 0F, "", false, 0, false);
            case "surtension" -> s.cercle("noyau", s.devant(12, 3), 0F, "", false, 0, false).putBoolean(ArenaObjectives.MENACE, true);
            case "eruption" -> s.cercle("forge", s.forge(), 0F, "", false, 0, false).putBoolean(ArenaObjectives.MENACE, true);
            default -> s.cercle("forge", s.forge(), 0F, "", false, 0, false);
        }
        s.evenement(id, avis ? ArenaGimmickPayload.WARNING : ArenaGimmickPayload.ACTIVE, avis ? 7 * 20 : 297, avis ? 200 : 300);
        if (!avis)
        {
            s.annonce = () -> SuiviMatch.demoDebut(id, 900);
        }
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
        private boolean abri;
        private Runnable annonce = () -> SuiviMatch.demo((fr.kodistan.interregne.client.arena.match.Annonce) null, 0);

        private Scene(final LocalPlayer player)
        {
            this.player = player;
            prochain("eruption", 72);
        }

        private Vec3 devant(final double ahead, final double side)
        {
            final Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
            final Vec3 la = player.position().add(look.scale(ahead)).add(new Vec3(-look.z, 0, look.x).scale(side));
            return auFeu() ? sol(player, la) : la;
        }

        /** The circle to take: the Forge's own in its arena. */
        private Vec3 forge()
        {
            return auFeu() ? FORGE : devant(10, -2);
        }

        /** The circle the player stands in. */
        private Vec3 ici()
        {
            return auFeu() ? FORGE : player.position();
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
            GimmickHudLayer.demo(new ArenaGimmickPayload(arene, evenement, phase, reste, duree, objectifs, prime, abri, extra));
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
