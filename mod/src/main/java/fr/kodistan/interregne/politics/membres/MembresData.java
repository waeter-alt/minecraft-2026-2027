package fr.kodistan.interregne.politics.membres;

import fr.kodistan.interregne.network.MembresAvisPayload;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the town members need to remember across restarts: pending invitations, notices of sending away, waiting times
 * after leaving, notices for offline players and the towns that already invited someone. Every deadline is a real
 * time in milliseconds; {@link #glisser} moves them all while the admin pause runs.
 * <p>
 * Every method here is plain bookkeeping that takes {@code now}: the rules stay in {@link Regles}, the world in
 * {@link Membres}.
 */
public final class MembresData extends SavedData
{
    private static final String NAME = "interregne_membres";

    /** A pending invitation. {@code reportee}: answered « later » (Escape), shown again only at the next login. */
    public static final class Invitation
    {
        public final int id;
        public final int ville;
        public final String villeNom;
        public final UUID par;
        public final String parNom;
        public final UUID cible;
        public final String cibleNom;
        public long expireA;
        public boolean reportee;

        public Invitation(final int id, final int ville, final String villeNom, final UUID par, final String parNom, final UUID cible, final String cibleNom,
          final long expireA, final boolean reportee)
        {
            this.id = id;
            this.ville = ville;
            this.villeNom = villeNom;
            this.par = par;
            this.parNom = parNom;
            this.cible = cible;
            this.cibleNom = cibleNom;
            this.expireA = expireA;
            this.reportee = reportee;
        }
    }

    /** A member being sent away: leaves the town at {@code fin}, or at the first moment of peace after it. */
    public record Preavis(UUID cible, String cibleNom, UUID par, String parNom, long fin)
    {
    }

    private final Map<Integer, Invitation> invitations = new LinkedHashMap<>();
    private final Map<Integer, Preavis> preavis = new HashMap<>();
    private final Map<UUID, Long> attentes = new HashMap<>();
    /** Player places added (or taken away, negative) by the admins, per town id. */
    private final Map<Integer, Integer> bonusPlaces = new HashMap<>();
    private final Map<UUID, List<MembresAvisPayload>> avis = new HashMap<>();
    private final Set<Integer> villesAyantInvite = new HashSet<>();
    private int prochainId = 1;
    /** Real time of the last pause slide (see {@link Membres}). */
    long derniereGlisse;

    public MembresData()
    {
    }

    public static MembresData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(MembresData::new, MembresData::load, null), NAME);
    }

    // ---- invitations ----

    public Invitation inviter(final int ville, final String villeNom, final UUID par, final String parNom, final UUID cible, final String cibleNom, final long now)
    {
        final Invitation invitation = new Invitation(prochainId++, ville, villeNom, par, parNom, cible, cibleNom, now + Regles.INVITATION, false);
        invitations.put(invitation.id, invitation);
        villesAyantInvite.add(ville);
        setDirty();
        return invitation;
    }

    @Nullable
    public Invitation invitation(final int id)
    {
        return invitations.get(id);
    }

    /** Invitations this player received and that have not expired, oldest first. */
    public List<Invitation> recues(final UUID cible, final long now)
    {
        return invitations.values().stream().filter(i -> i.cible.equals(cible) && !Regles.expiree(i.expireA, now)).toList();
    }

    /** Same, without those answered « later » (what the letter shows). */
    public List<Invitation> aMontrer(final UUID cible, final long now)
    {
        return recues(cible, now).stream().filter(i -> !i.reportee).toList();
    }

    /** Invitations this town sent that are still pending. */
    public List<Invitation> sorties(final int ville, final long now)
    {
        return invitations.values().stream().filter(i -> i.ville == ville && !Regles.expiree(i.expireA, now))
                 .sorted(Comparator.comparingInt(i -> i.id)).toList();
    }

    public boolean dejaInvitee(final int ville, final UUID cible, final long now)
    {
        return invitations.values().stream().anyMatch(i -> i.ville == ville && i.cible.equals(cible) && !Regles.expiree(i.expireA, now));
    }

    /** True once this town sent its first invitation (the tutorial reads it). */
    public boolean aInvite(final int ville)
    {
        return villesAyantInvite.contains(ville);
    }

    @Nullable
    public Invitation retirer(final int id)
    {
        final Invitation removed = invitations.remove(id);
        if (removed != null)
        {
            setDirty();
        }
        return removed;
    }

    /** Removes every invitation of this player (one was accepted, or they joined a town): returns those removed. */
    public List<Invitation> retirerToutes(final UUID cible)
    {
        final List<Invitation> removed = new ArrayList<>();
        for (final Iterator<Invitation> it = invitations.values().iterator(); it.hasNext(); )
        {
            final Invitation i = it.next();
            if (i.cible.equals(cible))
            {
                removed.add(i);
                it.remove();
            }
        }
        if (!removed.isEmpty())
        {
            setDirty();
        }
        return removed;
    }

    /** Removes the expired invitations, silently: returns them so both sides can be refreshed. */
    public List<Invitation> expirer(final long now)
    {
        final List<Invitation> removed = new ArrayList<>();
        for (final Iterator<Invitation> it = invitations.values().iterator(); it.hasNext(); )
        {
            final Invitation i = it.next();
            if (Regles.expiree(i.expireA, now))
            {
                removed.add(i);
                it.remove();
            }
        }
        if (!removed.isEmpty())
        {
            setDirty();
        }
        return removed;
    }

    /** « Answer later »: the letter's invitations wait for the next login. */
    public void reporter(final UUID cible)
    {
        invitations.values().stream().filter(i -> i.cible.equals(cible)).forEach(i -> i.reportee = true);
        setDirty();
    }

    /** At login: the invitations put off come back. */
    public void rendre(final UUID cible)
    {
        invitations.values().stream().filter(i -> i.cible.equals(cible)).forEach(i -> i.reportee = false);
        setDirty();
    }

    /**
     * A town deleted, or a new one founded under an id already used: nothing of the old town may stick to it (its
     * invitations, its notice, « has invited »). Returns the players whose invitations went.
     */
    public List<UUID> oublierVille(final int ville)
    {
        final List<UUID> cibles = new ArrayList<>();
        invitations.values().removeIf(i -> {
            if (i.ville == ville)
            {
                cibles.add(i.cible);
                return true;
            }
            return false;
        });
        preavis.remove(ville);
        villesAyantInvite.remove(ville);
        setDirty();
        return cibles;
    }

    // ---- notices of sending away ----

    @Nullable
    public Preavis preavis(final int ville)
    {
        return preavis.get(ville);
    }

    public Map<Integer, Preavis> preavis()
    {
        return Map.copyOf(preavis);
    }

    public void preavis(final int ville, @Nullable final Preavis p)
    {
        if (p == null)
        {
            preavis.remove(ville);
        }
        else
        {
            preavis.put(ville, p);
        }
        setDirty();
    }

    // ---- player places set from the admin tablet ----

    public int bonusPlaces(final int ville)
    {
        return bonusPlaces.getOrDefault(ville, 0);
    }

    public int places(final int ville)
    {
        return Regles.places(bonusPlaces(ville));
    }

    /** One press of − or +; returns the town's places after it. */
    public int changerPlaces(final int ville, final int delta)
    {
        final int bonus = Regles.bonusApres(bonusPlaces(ville), delta);
        if (bonus == 0)
        {
            bonusPlaces.remove(ville);
        }
        else
        {
            bonusPlaces.put(ville, bonus);
        }
        setDirty();
        return Regles.places(bonus);
    }

    // ---- waiting after leaving ----

    /** End of this player's waiting time, 0 if none. */
    public long attenteFin(final UUID joueur)
    {
        return attentes.getOrDefault(joueur, 0L);
    }

    public void attendre(final UUID joueur, final long fin)
    {
        attentes.put(joueur, fin);
        setDirty();
    }

    /** Ends this player's waiting at once (admin). True if there was one. */
    public boolean leverAttente(final UUID joueur)
    {
        if (attentes.remove(joueur) == null)
        {
            return false;
        }
        setDirty();
        return true;
    }

    public void purgerAttentes(final long now)
    {
        if (attentes.values().removeIf(fin -> fin <= now))
        {
            setDirty();
        }
    }

    // ---- notices for offline players ----

    public void garderAvis(final UUID joueur, final MembresAvisPayload payload)
    {
        avis.computeIfAbsent(joueur, k -> new ArrayList<>()).add(payload);
        setDirty();
    }

    public List<MembresAvisPayload> prendreAvis(final UUID joueur)
    {
        final List<MembresAvisPayload> list = avis.remove(joueur);
        if (list == null)
        {
            return List.of();
        }
        setDirty();
        return list;
    }

    // ---- pause ----

    /** The admin pause froze {@code dt} milliseconds: every deadline moves by as much. */
    public void glisser(final long dt)
    {
        if (dt <= 0)
        {
            return;
        }
        invitations.values().forEach(i -> i.expireA += dt);
        preavis.replaceAll((v, p) -> new Preavis(p.cible(), p.cibleNom(), p.par(), p.parNom(), p.fin() + dt));
        attentes.replaceAll((j, fin) -> fin + dt);
        setDirty();
    }

    // ---- storage ----

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        tag.putInt("prochainId", prochainId);
        tag.putLong("derniereGlisse", derniereGlisse);
        final ListTag inv = new ListTag();
        for (final Invitation i : invitations.values())
        {
            final CompoundTag t = new CompoundTag();
            t.putInt("id", i.id);
            t.putInt("ville", i.ville);
            t.putString("villeNom", i.villeNom);
            t.putUUID("par", i.par);
            t.putString("parNom", i.parNom);
            t.putUUID("cible", i.cible);
            t.putString("cibleNom", i.cibleNom);
            t.putLong("expireA", i.expireA);
            t.putBoolean("reportee", i.reportee);
            inv.add(t);
        }
        tag.put("invitations", inv);
        final ListTag pre = new ListTag();
        preavis.forEach((ville, p) -> {
            final CompoundTag t = new CompoundTag();
            t.putInt("ville", ville);
            t.putUUID("cible", p.cible());
            t.putString("cibleNom", p.cibleNom());
            t.putUUID("par", p.par());
            t.putString("parNom", p.parNom());
            t.putLong("fin", p.fin());
            pre.add(t);
        });
        tag.put("preavis", pre);
        final ListTag att = new ListTag();
        attentes.forEach((joueur, fin) -> {
            final CompoundTag t = new CompoundTag();
            t.putUUID("joueur", joueur);
            t.putLong("fin", fin);
            att.add(t);
        });
        tag.put("attentes", att);
        final ListTag av = new ListTag();
        avis.forEach((joueur, list) -> list.forEach(a -> {
            final CompoundTag t = new CompoundTag();
            t.putUUID("joueur", joueur);
            t.putString("genre", a.genre());
            if (a.sujet() != null)
            {
                t.putUUID("sujet", a.sujet());
            }
            t.putString("sujetNom", a.sujetNom());
            t.putString("titre", a.titre());
            t.putString("detail", a.detail());
            t.putBoolean("bon", a.bon());
            t.putString("texValeur", a.texValeur());
            t.putString("texSignature", a.texSignature());
            av.add(t);
        }));
        tag.put("avis", av);
        final CompoundTag pl = new CompoundTag();
        bonusPlaces.forEach((ville, bonus) -> pl.putInt(String.valueOf(ville), bonus));
        tag.put("bonusPlaces", pl);
        tag.putIntArray("villesAyantInvite", villesAyantInvite.stream().mapToInt(Integer::intValue).toArray());
        return tag;
    }

    static MembresData loadForTest(final CompoundTag tag)
    {
        return load(tag, null);
    }

    private static MembresData load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final MembresData d = new MembresData();
        d.prochainId = Math.max(1, tag.getInt("prochainId"));
        d.derniereGlisse = tag.getLong("derniereGlisse");
        for (final Tag e : tag.getList("invitations", Tag.TAG_COMPOUND))
        {
            final CompoundTag t = (CompoundTag) e;
            final Invitation i = new Invitation(t.getInt("id"), t.getInt("ville"), t.getString("villeNom"), t.getUUID("par"), t.getString("parNom"),
              t.getUUID("cible"), t.getString("cibleNom"), t.getLong("expireA"), t.getBoolean("reportee"));
            d.invitations.put(i.id, i);
            d.prochainId = Math.max(d.prochainId, i.id + 1);
        }
        for (final Tag e : tag.getList("preavis", Tag.TAG_COMPOUND))
        {
            final CompoundTag t = (CompoundTag) e;
            d.preavis.put(t.getInt("ville"), new Preavis(t.getUUID("cible"), t.getString("cibleNom"), t.getUUID("par"), t.getString("parNom"), t.getLong("fin")));
        }
        for (final Tag e : tag.getList("attentes", Tag.TAG_COMPOUND))
        {
            final CompoundTag t = (CompoundTag) e;
            d.attentes.put(t.getUUID("joueur"), t.getLong("fin"));
        }
        for (final Tag e : tag.getList("avis", Tag.TAG_COMPOUND))
        {
            final CompoundTag t = (CompoundTag) e;
            d.avis.computeIfAbsent(t.getUUID("joueur"), k -> new ArrayList<>()).add(new MembresAvisPayload(t.getString("genre"),
              t.hasUUID("sujet") ? t.getUUID("sujet") : null, t.getString("sujetNom"), t.getString("titre"), t.getString("detail"), t.getBoolean("bon"),
              t.getString("texValeur"), t.getString("texSignature")));
        }
        final CompoundTag pl = tag.getCompound("bonusPlaces");
        for (final String ville : pl.getAllKeys())
        {
            d.bonusPlaces.put(Integer.parseInt(ville), pl.getInt(ville));
        }
        for (final int v : tag.getIntArray("villesAyantInvite"))
        {
            d.villesAyantInvite.add(v);
        }
        return d;
    }
}
