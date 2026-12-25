package fr.kodistan.interregne.client.hut.filons;

import fr.kodistan.interregne.economy.mine.MineTuning;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A game of Les filons, as the web prototype plays it (filons2.js), free of Minecraft so the unit tests can play it:
 * Gridshot style, three nuggets always in the rock face, each one broken brings another elsewhere; as many as possible in
 * {@link MineTuning#GAME_SECONDS} seconds. Positions in the prototype's 320 × 180 frame, times in seconds.
 * <p>
 * Countdown ({@link State#READY}, 0.9 s), the game ({@link State#PLAY}), then the result ({@link State#DONE}, clicks
 * ignored for 0.8 s), like the prototype's page.
 */
public final class FilonsGame
{
    public enum State
    {
        IDLE, READY, PLAY, DONE
    }

    public static final int COUNT = 3;
    public static final double READY_SECONDS = 0.9;
    public static final double LOCK_SECONDS = 0.8;
    private static final int TRIES = 40;
    private static final double GAP = 12;
    private static final double X0 = 16;
    private static final double X1 = FilonsAim.WIDTH - 16;
    private static final double Y0 = 32;
    private static final double Y1 = FilonsAim.HEIGHT - 10;

    public static final int GOLD = 0xFFF2C230;
    public static final int GOLD2 = 0xFFFFE27A;
    public static final int GOLD3 = 0xFFC9921A;
    public static final int GREY = 0xFF6B645B;
    public static final int GREY2 = 0xFF57514A;

    /**
     * A nugget: where it shows, its direction, how big it shows, when it appeared and its specks of gold.
     */
    public static final class Target
    {
        public final double x;
        public final double y;
        public final double yaw;
        public final double pitch;
        public final double radius;
        public final double born;
        public final int[][] dots;

        Target(final double x, final double y, final double yaw, final double pitch, final double radius, final double born, final int[][] dots)
        {
            this.x = x;
            this.y = y;
            this.yaw = yaw;
            this.pitch = pitch;
            this.radius = radius;
            this.born = born;
            this.dots = dots;
        }
    }

    /**
     * A speck flying off a broken nugget or a missed shot.
     */
    public static final class Particle
    {
        public double x;
        public double y;
        public double vx;
        public double vy;
        public double life;
        public final int color;

        Particle(final double x, final double y, final double vx, final double vy, final double life, final int color)
        {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.color = color;
        }
    }

    /**
     * A « +1 » rising from a broken nugget.
     */
    public static final class Floater
    {
        public final double x;
        public double y;
        public double life = 1;
        public final String text;

        Floater(final double x, final double y, final String text)
        {
            this.x = x;
            this.y = y;
            this.text = text;
        }
    }

    private final Random random;
    private State state = State.IDLE;
    private double time;
    private double ready;
    private double lock;
    private int hits;
    private int shots;
    private int record;
    private boolean newRecord;
    private boolean premier;
    private final List<Target> targets = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<Floater> floaters = new ArrayList<>();

    public FilonsGame(final Random random, final int record)
    {
        this.random = random;
        this.record = Math.max(0, record);
    }

    /**
     * A new game: fresh nuggets, then the countdown.
     */
    public void start()
    {
        time = 0;
        hits = 0;
        shots = 0;
        newRecord = false;
        premier = false;
        targets.clear();
        particles.clear();
        floaters.clear();
        for (int k = 0; k < COUNT; k++)
        {
            spawn();
        }
        state = State.READY;
        ready = READY_SECONDS;
        lock = 0;
    }

    /**
     * Back to no game (Escape, the window closed or lost focus): nothing counts.
     */
    public void abort()
    {
        state = State.IDLE;
        targets.clear();
        particles.clear();
        floaters.clear();
    }

    /**
     * Moves the game on by {@code dt} seconds (at most 0.05 at once, like the prototype, so a stalled frame does not eat
     * the game). Returns true when the game ended in this step.
     */
    public boolean update(final double seconds)
    {
        final double dt = Math.max(0, Math.min(0.05, seconds));
        boolean ended = false;
        if (lock > 0)
        {
            lock -= dt;
        }
        if (state == State.READY)
        {
            ready -= dt;
            if (ready <= 0)
            {
                state = State.PLAY;
            }
        }
        else if (state == State.PLAY)
        {
            time += dt;
            if (time >= MineTuning.GAME_SECONDS)
            {
                finish();
                ended = true;
            }
        }
        for (final Floater f : floaters)
        {
            f.y -= 16 * dt;
            f.life -= dt * 0.9;
        }
        floaters.removeIf(f -> f.life <= 0);
        for (final Particle p : particles)
        {
            p.vy += 220 * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.life -= dt;
        }
        particles.removeIf(p -> p.life <= 0);
        return ended;
    }

    private void finish()
    {
        state = State.DONE;
        lock = LOCK_SECONDS;
        time = MineTuning.GAME_SECONDS;
        if (hits > record)
        {
            premier = record == 0;
            record = hits;
            newRecord = true;
        }
    }

    /**
     * A shot towards this direction, during the game only: breaks the first nugget within {@link FilonsAim#HIT_DEGREES},
     * which brings another one. Returns whether it hit.
     */
    public boolean shoot(final double yaw, final double pitch)
    {
        if (state != State.PLAY)
        {
            return false;
        }
        shots++;
        for (int k = 0; k < targets.size(); k++)
        {
            final Target p = targets.get(k);
            if (FilonsAim.angle(yaw, pitch, p.yaw, p.pitch) <= FilonsAim.HIT_DEGREES)
            {
                targets.remove(k);
                hits++;
                burst(p.x, p.y, 12, GOLD, GOLD2, GOLD3);
                floaters.add(new Floater(p.x, p.y - 12, "+1"));
                spawn();
                return true;
            }
        }
        final double[] at = FilonsAim.project(yaw, pitch);
        burst(at[0], at[1], 4, GREY, GREY2);
        return false;
    }

    /**
     * A shot at a point of the scene (aiming with the cursor).
     */
    public boolean shootAt(final double x, final double y)
    {
        final double[] dir = FilonsAim.unproject(x, y);
        return shoot(dir[0], dir[1]);
    }

    /**
     * A new nugget somewhere free in the rock face, whole inside it and apart from the others; none after 40 tries.
     */
    private void spawn()
    {
        for (int k = 0; k < TRIES; k++)
        {
            final double x = X0 + 9 + random.nextDouble() * (X1 - X0 - 18);
            final double y = Y0 + 9 + random.nextDouble() * (Y1 - Y0 - 18);
            final double[] dir = FilonsAim.unproject(x, y);
            final double r = FilonsAim.radius(dir[0], dir[1]);
            if (x - r < X0 || x + r > X1 || y - r < Y0 || y + r > Y1)
            {
                continue;
            }
            boolean free = true;
            for (final Target p : targets)
            {
                if (Math.hypot(p.x - x, p.y - y) <= r + p.radius + GAP)
                {
                    free = false;
                    break;
                }
            }
            if (free)
            {
                final int[][] dots = new int[6][];
                for (int d = 0; d < dots.length; d++)
                {
                    dots[d] = new int[] {(int) Math.floor(-7 + random.nextDouble() * 11), (int) Math.floor(-7 + random.nextDouble() * 11)};
                }
                targets.add(new Target(x, y, dir[0], dir[1], r, time, dots));
                return;
            }
        }
    }

    private void burst(final double x, final double y, final int n, final int... colors)
    {
        for (int i = 0; i < n; i++)
        {
            particles.add(new Particle(x, y, -50 + random.nextDouble() * 100, -80 + random.nextDouble() * 70, 0.4 + random.nextDouble() * 0.4, colors[i % colors.length]));
        }
    }

    public State state()
    {
        return state;
    }

    /**
     * Whether a game is on (countdown or play): the window keeps it on screen and the mouse on it.
     */
    public boolean running()
    {
        return state == State.READY || state == State.PLAY;
    }

    /**
     * Whether the result is still locked against a stray click.
     */
    public boolean locked()
    {
        return state == State.DONE && lock > 0;
    }

    public double time()
    {
        return time;
    }

    /**
     * The share of the game left, 1 to 0, for the time bar.
     */
    public double left()
    {
        return Math.max(0, Math.min(1, 1 - time / MineTuning.GAME_SECONDS));
    }

    public int hits()
    {
        return hits;
    }

    public int shots()
    {
        return shots;
    }

    public int record()
    {
        return record;
    }

    /** The record to show, null as long as there is none: neither « Record 0 », nor the figure of the game that sets the first. */
    @Nullable
    public String recordAffiche()
    {
        return record == 0 || premier ? null : "Record " + record;
    }

    /** The result's line about the record, null after the first game: it has beaten nothing. */
    @Nullable
    public String ligneRecord()
    {
        return record == 0 || premier ? null : newRecord ? "Nouveau record !" : "Record : " + record;
    }

    public boolean newRecord()
    {
        return newRecord;
    }

    /**
     * Precision in percent: 100 before the first shot, like the prototype.
     */
    public int accuracy()
    {
        return shots == 0 ? 100 : (int) Math.round(hits * 100.0 / shots);
    }

    /**
     * Precision as the player reads it: nothing to measure before a shot.
     */
    public String precision()
    {
        return shots == 0 ? "—" : accuracy() + " %";
    }

    /**
     * The bonus this game would give, as the server works it out ({@link MineTuning#bonusPercent}).
     */
    public int bonusPercent()
    {
        return MineTuning.bonusPercent(hits);
    }

    public List<Target> targets()
    {
        return targets;
    }

    public List<Particle> particles()
    {
        return particles;
    }

    public List<Floater> floaters()
    {
        return floaters;
    }

    /**
     * A frozen state for UiShot: mid-game with some nuggets broken, or the result (a new record or not).
     */
    public void freeze(final State shown, final int hits, final int shots, final double time, final boolean newRecord)
    {
        start();
        state = shown;
        this.hits = hits;
        this.shots = shots;
        this.time = time;
        this.newRecord = newRecord;
        if (newRecord)
        {
            record = hits;
        }
        if (shown == State.PLAY)
        {
            floaters.add(new Floater(160, 80, "+1"));
        }
    }
}
