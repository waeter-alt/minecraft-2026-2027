package fr.kodistan.interregne.client.hut.recolte;

import fr.kodistan.interregne.region.DepotTuning;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A game of La récolte, as the playable mock-up plays it (mod/docs/maquette-caisses.html), free of Minecraft so the unit
 * tests can play it: the colony's resources fall from the sky, the crate follows the mouse and catches them, one heap
 * swells on a spring with each catch. Positions in the mock-up's 320 × 200 frame (world units, before the camera zoom),
 * times in seconds.
 * <p>
 * Countdown ({@link State#READY}, {@link DepotTuning#READY_SECONDS}), the game ({@link State#PLAY},
 * {@link DepotTuning#GAME_SECONDS}), then the result ({@link State#DONE}, clicks ignored for {@link #LOCK_SECONDS}).
 * Sounds are queued as dated events ({@link #drainSounds()}), the screen plays them: the game stays pure.
 */
public final class RecolteGame
{
    public enum State
    {
        IDLE, READY, PLAY, DONE
    }

    public static final int W = 320;
    public static final int H = 200;
    public static final double BOX_W = 38;
    public static final double BOX_H = 24;
    public static final double BOX_Y = 168;
    public static final double RIM_Y = BOX_Y - BOX_H;
    public static final double GROUND = 176;
    public static final double LOCK_SECONDS = 0.8;
    public static final double BANNER_SECONDS = 1.6;
    public static final double FLOATER_SECONDS = 0.9;
    public static final double MIN_ZOOM = 0.62;
    private static final double MAX_STEP = 0.05;
    private static final double BEAT = 0.3;
    private static final double GRAVITY = 60;

    /**
     * The mock-up's major scale climbing with the streak, in semitones.
     */
    public static final int[] SCALE = {0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23, 24};

    public static final int WHITE = 0xFFFFFFFF;
    public static final int GOLD = 0xFFF2C230;
    public static final int PALE_GOLD = 0xFFFFE680;
    public static final int CREAM = 0xFFFFF2C8;
    public static final int GREEN = 0xFF9CF07A;
    public static final int DUST = 0xFFC9B8A0;
    private static final int[] CONFETTI = {0xFFFFE680, 0xFFFF8A3A, 0xFF9CF07A, 0xFF7FE0FF, 0xFFFF5AD0, 0xFFFFFFFF};
    private static final int[] DIRT = {0xFF6E5A40, 0xFF8A7050};

    /**
     * A celebrated heap size: at {@link #n} catches, a banner, a flash, confetti and a fanfare.
     */
    public record Milestone(int n, String text, int color, boolean max)
    {
    }

    /**
     * The mock-up's milestones, as they are (65 and 80 are out of reach at the mock-up's rate: question 4 of the design).
     */
    public static final List<Milestone> MILESTONES = List.of(
        new Milestone(10, "Petit tas !", 0xFFFFF2C8, false),
        new Milestone(20, "Beau tas !", 0xFFFFE27A, false),
        new Milestone(30, "Gros tas !", 0xFFFFD040, false),
        new Milestone(40, "BONUS MAX  +40 %", 0xFF9CF07A, true),
        new Milestone(50, "Une montagne !", 0xFFFFB040, false),
        new Milestone(65, "DÉMESURÉ !!", 0xFFFF8A3A, false),
        new Milestone(80, "LÉGENDAIRE", 0xFFFF5AD0, false));

    /**
     * What a sound event is: a catch (its {@link Sound#semitone} on {@link #SCALE}), a miss, a bounce on the rim, a
     * countdown beat, a note of a milestone's arpeggio (the high octave for BONUS MAX) or of the end's.
     */
    public enum Sound
    {
        CATCH, MISS, BONK, TICK, MILESTONE, MILESTONE_HIGH, END
    }

    /**
     * A sound to play {@code delayMs} after it was queued, that is at {@code atMs} of the game's clock.
     */
    public record SoundEvent(Sound sound, int semitone, int delayMs, long atMs)
    {
    }

    /**
     * A resource falling.
     */
    public static final class Item
    {
        public double x;
        public double y;
        public double vx;
        public double vy;
        public double rot;
        public double vr;
        public boolean bounced;

        Item(final double x, final double y, final double vx, final double vy, final double rot, final double vr)
        {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.rot = rot;
            this.vr = vr;
        }
    }

    /**
     * A spark or a confetti; drawn as a star when {@link #star}, fading over its life.
     */
    public static final class Particle
    {
        public double x;
        public double y;
        public double vx;
        public double vy;
        public double t;
        public final double life;
        public final int color;
        public final double size;
        public final boolean star;

        Particle(final double x, final double y, final double vx, final double vy, final double life, final int color, final double size, final boolean star)
        {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.color = color;
            this.size = size;
            this.star = star;
        }

        public double alpha()
        {
            return Math.max(0, 1 - t / life);
        }
    }

    /**
     * A « +1 % », « Série ×N ! » or « série perdue » rising from where it happened; drawn at y − 20 t, popping in for
     * 0.12 s and fading out after 0.5 s.
     */
    public static final class Floater
    {
        public final double x;
        public final double y;
        public double t;
        public final String text;
        public final int color;
        public final double size;

        Floater(final double x, final double y, final String text, final int color, final double size)
        {
            this.x = x;
            this.y = y;
            this.text = text;
            this.color = color;
            this.size = size;
        }

        public double shownY()
        {
            return y - t * 20;
        }

        public double pop()
        {
            return t < 0.12 ? 1 + (1 - t / 0.12) * 0.8 : 1;
        }

        public double alpha()
        {
            return 1 - Math.max(0, t - 0.5) / 0.4;
        }
    }

    /**
     * A milestone's banner, shown {@link #BANNER_SECONDS}.
     */
    public static final class Banner
    {
        public final String text;
        public final int color;
        public double t;

        Banner(final String text, final int color, final double t)
        {
            this.text = text;
            this.color = color;
            this.t = t;
        }

        /**
         * The mock-up's bounce: grows past full size, settles, then stays.
         */
        public double scale()
        {
            return t < 0.18 ? 0.3 + t / 0.18 * 1.1 : t < 0.3 ? 1.4 - (t - 0.18) / 0.12 * 0.4 : 1;
        }

        public double alpha()
        {
            return t > 1.2 ? Math.max(0, 1 - (t - 1.2) / 0.4) : 1;
        }
    }

    private final Random random;
    private int spark = PALE_GOLD;
    private State state = State.IDLE;
    private double clock;
    private double t;
    private int ticked;
    private double lock;
    private double overT;
    private double mouseX = W / 2.0;
    private double bx = W / 2.0;
    private double spawnTimer;
    private int spawned;
    private int caught;
    private int missed;
    private int streak;
    private int best;
    private int next;
    private double squash;
    private double hx;
    private double hv;
    private double hsq;
    private double shake;
    private double flash;
    private double punch;
    private double glow;
    private double zoom = 1;
    private Banner banner;
    private final List<Item> items = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<Floater> floaters = new ArrayList<>();
    private final List<SoundEvent> sounds = new ArrayList<>();

    public RecolteGame(final Random random)
    {
        this.random = random;
    }

    /**
     * The colour of the sparks of a catch, the crate skin's.
     */
    public void setSpark(final int argb)
    {
        spark = argb;
    }

    /**
     * The heap's height aimed at for this many catches (the shown height follows it on a spring).
     */
    public static double heapHeight(final int n)
    {
        return n <= 0 ? 0 : 5 + 3.3 * Math.pow(n, 0.76);
    }

    /**
     * The camera's zoom for a heap this high: steps back once the heap is huge, never under {@link #MIN_ZOOM}.
     */
    public static double targetZoom(final double heap)
    {
        return Math.max(MIN_ZOOM, Math.min(1, 150 / (BOX_H + heap + 40)));
    }

    /**
     * A new game: an empty crate, then the countdown.
     */
    public void start()
    {
        state = State.READY;
        t = -DepotTuning.READY_SECONDS;
        ticked = 4;
        bx = mouseX;
        items.clear();
        particles.clear();
        floaters.clear();
        sounds.clear();
        spawnTimer = 0;
        spawned = 0;
        caught = 0;
        missed = 0;
        streak = 0;
        best = 0;
        next = 0;
        squash = 0;
        hx = 0;
        hv = 0;
        hsq = 0;
        shake = 0;
        flash = 0;
        punch = 0;
        glow = 0;
        zoom = 1;
        banner = null;
        lock = 0;
        overT = 0;
    }

    /**
     * Back to no game (Escape, the window closed): nothing counts.
     */
    public void abort()
    {
        state = State.IDLE;
        items.clear();
        particles.clear();
        floaters.clear();
        sounds.clear();
        banner = null;
    }

    /**
     * Where the mouse is, in the scene's x (screen units of the 320 frame, before the zoom): the crate goes there with
     * inertia, the camera's step back compensated so the crate stays under the cursor.
     */
    public void moveTo(final double x)
    {
        mouseX = x;
    }

    /**
     * Moves the game on by {@code seconds} (at most 0.05 at once, like the mock-up, so a stalled frame does not eat the
     * game). Returns true when the game ended in this step.
     */
    public boolean update(final double seconds)
    {
        final double dt = Math.max(0, Math.min(MAX_STEP, seconds));
        clock += dt;
        boolean ended = false;
        if (state != State.IDLE)
        {
            final double target = heapHeight(caught);
            hv += ((target - hx) * 220 - hv * 14) * dt;
            hx += hv * dt;
            hsq = Math.max(0, hsq - dt * 6);
            squash = Math.max(0, squash - dt * 5);
            shake = Math.max(0, shake - dt);
            flash = Math.max(0, flash - dt * 2.5);
            punch = Math.max(0, punch - dt * 5);
            glow += ((caught >= DepotTuning.BONUS_MAX ? 1 : 0) - glow) * Math.min(1, dt * 3);
            final double wantZoom = Math.min(1, 150 / (BOX_H + hx + 40));
            zoom += (Math.max(MIN_ZOOM, wantZoom) - zoom) * Math.min(1, dt * 3);
            if (banner != null)
            {
                banner.t += dt;
                if (banner.t > BANNER_SECONDS)
                {
                    banner = null;
                }
            }
        }
        if (state == State.READY || state == State.PLAY)
        {
            ended = play(dt);
        }
        else if (state == State.DONE)
        {
            overT += dt;
            if (lock > 0)
            {
                lock -= dt;
            }
        }
        for (int i = particles.size() - 1; i >= 0; i--)
        {
            final Particle p = particles.get(i);
            p.t += dt;
            p.vy += 160 * dt;
            p.vx *= 1 - dt * 1.5;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            if (p.t > p.life)
            {
                particles.remove(i);
            }
        }
        for (int i = floaters.size() - 1; i >= 0; i--)
        {
            final Floater f = floaters.get(i);
            f.t += dt;
            if (f.t > FLOATER_SECONDS)
            {
                floaters.remove(i);
            }
        }
        return ended;
    }

    private boolean play(final double dt)
    {
        t += dt;
        final double worldX = (mouseX - W / 2.0 * (1 - zoom)) / zoom;
        final double tx = Math.max(BOX_W / 2, Math.min(W - BOX_W / 2, worldX));
        bx += (tx - bx) * Math.min(1, dt * 16);
        if (t < 0)
        {
            final int n = (int) Math.ceil(-t / BEAT);
            if (n < ticked)
            {
                ticked = n;
                queue(Sound.TICK, 0, 0);
            }
            return false;
        }
        state = State.PLAY;
        final double p = Math.min(1, t / DepotTuning.GAME_SECONDS);
        spawnTimer -= dt;
        if (spawnTimer <= 0)
        {
            spawnItem(p);
            spawnTimer = 1 / (DepotTuning.RATE0 + (DepotTuning.RATE1 - DepotTuning.RATE0) * p);
        }
        for (int i = items.size() - 1; i >= 0; i--)
        {
            final Item it = items.get(i);
            final double py = it.y;
            it.vy += GRAVITY * dt;
            it.y += it.vy * dt;
            it.x += it.vx * dt;
            it.rot += it.vr * dt;
            if (!it.bounced && py < RIM_Y && it.y >= RIM_Y)
            {
                final double dx = it.x - bx;
                if (Math.abs(dx) < BOX_W / 2 - 3)
                {
                    items.remove(i);
                    onCatch(it.x);
                    continue;
                }
                if (Math.abs(dx) < BOX_W / 2 + 4)
                {
                    it.bounced = true;
                    it.vy = -60;
                    it.vx = (dx < 0 ? -1 : 1) * 70;
                    it.vr *= 3;
                    queue(Sound.BONK, 0, 0);
                }
            }
            if (it.y > GROUND)
            {
                items.remove(i);
                missed++;
                if (streak >= 5)
                {
                    floaters.add(new Floater(it.x, GROUND - 10, "série perdue", DUST, 5.5));
                }
                streak = 0;
                queue(Sound.MISS, 0, 0);
                burst(it.x, GROUND, 5, DIRT, 30, 0.4, 1.5);
            }
        }
        if (t >= DepotTuning.GAME_SECONDS)
        {
            finish();
            return true;
        }
        return false;
    }

    private void spawnItem(final double p)
    {
        final double fall = DepotTuning.FALL0 + (DepotTuning.FALL1 - DepotTuning.FALL0) * p;
        final double last = items.isEmpty() ? W / 2.0 : items.get(items.size() - 1).x;
        final double spread = 60 + 140 * p;
        double x = last + (random.nextDouble() * 2 - 1) * spread;
        x = Math.max(12, Math.min(W - 12, x));
        final double vy = fall * (0.85 + random.nextDouble() * 0.3);
        final double vx = (random.nextDouble() - 0.5) * 12 * p;
        final double rot = random.nextDouble() * 6;
        final double vr = (random.nextDouble() - 0.5) * 4;
        items.add(new Item(x, -8, vx, vy, rot, vr));
        spawned++;
    }

    /**
     * A catch at this x: the heap swells, sparks, « +1 % », the streak's note, then a streak floater every 5 and the
     * next milestone if reached. Package-private so the tests can catch without aiming.
     */
    void onCatch(final double x)
    {
        caught++;
        streak++;
        best = Math.max(best, streak);
        squash = 1;
        hsq = 1;
        hv += 18;
        punch = 1;
        shake = Math.max(shake, 0.06);
        queue(Sound.CATCH, SCALE[Math.min(streak, SCALE.length - 1)], 0);
        burst(x, RIM_Y - 2, 6 + Math.min(10, streak), new int[] {spark, WHITE, PALE_GOLD}, 55, 0.5, 1.5);
        final boolean big = streak >= 5;
        floaters.add(new Floater(x, RIM_Y - 8, "+1 %", big ? GREEN : CREAM, 6 + Math.min(4, streak * 0.3)));
        if (streak % 5 == 0)
        {
            floaters.add(new Floater(bx, RIM_Y - 24 - heapHeight(caught), "Série ×" + streak + " !", GREEN, 8));
            burst(bx, RIM_Y - heapHeight(caught), 16, new int[] {GREEN, WHITE, spark}, 80, 0.7, 2);
        }
        if (next < MILESTONES.size() && caught >= MILESTONES.get(next).n())
        {
            final Milestone m = MILESTONES.get(next);
            next++;
            banner = new Banner(m.text(), m.color(), 0);
            shake = m.max() ? 0.5 : 0.3;
            flash = m.max() ? 1 : 0.6;
            hv += 30;
            final int[] arpeggio = {0, 4, 7, 12, 16};
            for (int i = 0; i < arpeggio.length; i++)
            {
                queue(Sound.MILESTONE, arpeggio[i], i * 60);
            }
            if (m.max())
            {
                final int[] high = {0, 4, 7, 12};
                for (int i = 0; i < high.length; i++)
                {
                    queue(Sound.MILESTONE_HIGH, high[i], 320 + i * 50);
                }
            }
            burst(bx, RIM_Y - heapHeight(caught), m.max() ? 70 : 40, CONFETTI, m.max() ? 150 : 110, 1.2, 2.2);
        }
    }

    private void finish()
    {
        state = State.DONE;
        overT = 0;
        lock = LOCK_SECONDS;
        t = DepotTuning.GAME_SECONDS;
        items.clear();
        final int[] end = {0, 4, 7, 12};
        for (int i = 0; i < end.length; i++)
        {
            queue(Sound.END, end[i], i * 100);
        }
        burst(bx, RIM_Y - heapHeight(caught), 60, CONFETTI, 140, 1.6, 2.2);
    }

    private void burst(final double x, final double y, final int n, final int[] colors, final double speed, final double life, final double size)
    {
        for (int k = 0; k < n; k++)
        {
            final double a = random.nextDouble() * Math.PI * 2;
            final double v = speed * (0.4 + random.nextDouble() * 0.8);
            final double l = life * (0.6 + random.nextDouble() * 0.6);
            final boolean star = random.nextDouble() < 0.35;
            particles.add(new Particle(x, y, Math.cos(a) * v, Math.sin(a) * v - speed * 0.5, l, colors[k % colors.length], size, star));
        }
    }

    private void queue(final Sound sound, final int semitone, final int delayMs)
    {
        sounds.add(new SoundEvent(sound, semitone, delayMs, Math.round(clock * 1000) + delayMs));
    }

    /**
     * The sounds queued since the last call, oldest first; the screen plays each when its delay has passed.
     */
    public List<SoundEvent> drainSounds()
    {
        final List<SoundEvent> out = new ArrayList<>(sounds);
        sounds.clear();
        return out;
    }

    /**
     * A posed state, for UiShot and for the tests of what a real game cannot reach (high milestones, a forced heap): so
     * many catches, the heap shown at {@code heap} and at rest, the camera at its zoom for that heap. In play, the last
     * milestone reached shows its banner and a few resources fall; the result shows its confetti.
     */
    public void freeze(final State shown, final int caught, final int missed, final int best, final int streak, final double time, final double heap)
    {
        start();
        state = shown;
        this.caught = Math.max(0, caught);
        this.missed = Math.max(0, missed);
        this.best = Math.max(best, streak);
        this.streak = Math.max(0, streak);
        t = time;
        hx = heap;
        hv = 0;
        zoom = targetZoom(heap);
        glow = this.caught >= DepotTuning.BONUS_MAX ? 1 : 0;
        next = 0;
        while (next < MILESTONES.size() && MILESTONES.get(next).n() <= this.caught)
        {
            next++;
        }
        if (shown == State.READY)
        {
            ticked = (int) Math.ceil(-Math.min(0, time) / BEAT);
        }
        else if (shown == State.PLAY)
        {
            if (next > 0)
            {
                final Milestone m = MILESTONES.get(next - 1);
                banner = new Banner(m.text(), m.color(), 0.5);
            }
            final double p = Math.min(1, Math.max(0, time) / DepotTuning.GAME_SECONDS);
            for (int k = 0; k < 3; k++)
            {
                spawnItem(p);
                items.get(items.size() - 1).y = 20 + k * 40;
            }
            spawned = 0;
            spawnTimer = 0.1;
            floaters.add(new Floater(bx, RIM_Y - 8, "+1 %", this.streak >= 5 ? GREEN : CREAM, 6 + Math.min(4, this.streak * 0.3)));
        }
        else if (shown == State.DONE)
        {
            t = DepotTuning.GAME_SECONDS;
            overT = 1;
            lock = 0;
            burst(bx, RIM_Y - heapHeight(this.caught), 60, CONFETTI, 140, 1.6, 2.2);
            for (final Particle p : particles)
            {
                p.t = 0.3;
                p.x += p.vx * 0.3;
                p.y += (p.vy + 24) * 0.3;
            }
        }
        sounds.clear();
    }

    /**
     * A resource put by the tests: at (x, y), falling at vy.
     */
    void drop(final double x, final double y, final double vy)
    {
        items.add(new Item(x, y, 0, vy, 0, 0));
    }

    /**
     * The crate put by the tests straight at x, without inertia.
     */
    void placeBox(final double x)
    {
        bx = x;
        mouseX = x;
    }

    public State state()
    {
        return state;
    }

    /**
     * Whether a game is on (countdown or play): the window keeps it on screen.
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

    /**
     * Seconds of the game: negative during the countdown, then 0 to {@link DepotTuning#GAME_SECONDS}.
     */
    public double time()
    {
        return t;
    }

    /**
     * Seconds since the game object exists, in every state: the clock of the scene's animations (flags, rays, sway).
     */
    public double clock()
    {
        return clock;
    }

    /**
     * The countdown's figure (3, 2, 1) and how far into its beat (0 to 1), for its pulse.
     */
    public int countdown()
    {
        return t < 0 ? (int) Math.ceil(-t / BEAT) : 0;
    }

    public double countdownPulse()
    {
        if (t >= 0)
        {
            return 0;
        }
        final double v = -t / BEAT;
        return v - Math.floor(v);
    }

    /**
     * The share of the game left, 1 to 0, for the time bar.
     */
    public double left()
    {
        return Math.max(0, Math.min(1, 1 - Math.max(0, t) / DepotTuning.GAME_SECONDS));
    }

    /**
     * Seconds since the result showed, for its fade-in.
     */
    public double overTime()
    {
        return overT;
    }

    public int caught()
    {
        return caught;
    }

    public int missed()
    {
        return missed;
    }

    public int streak()
    {
        return streak;
    }

    public int best()
    {
        return best;
    }

    /**
     * Resources spawned since the start.
     */
    public int spawned()
    {
        return spawned;
    }

    /**
     * The bonus this game would give, as the server works it out ({@link DepotTuning#bonusPercent}).
     */
    public int bonusPercent()
    {
        return DepotTuning.bonusPercent(caught);
    }

    public double boxX()
    {
        return bx;
    }

    public double boxSquash()
    {
        return squash;
    }

    /**
     * The heap's shown height (never negative) and its squash.
     */
    public double heap()
    {
        return Math.max(0, hx);
    }

    public double heapSquash()
    {
        return hsq;
    }

    public double shake()
    {
        return shake;
    }

    public double flash()
    {
        return flash;
    }

    public double punch()
    {
        return punch;
    }

    /**
     * 0 to 1 once BONUS MAX is reached: the golden rays behind the heap.
     */
    public double glow()
    {
        return glow;
    }

    public double zoom()
    {
        return zoom;
    }

    public Banner banner()
    {
        return banner;
    }

    public List<Item> items()
    {
        return items;
    }

    public List<Particle> particles()
    {
        return particles;
    }

    public List<Floater> floaters()
    {
        return floaters;
    }
}
