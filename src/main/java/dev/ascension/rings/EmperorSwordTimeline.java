package dev.ascension.rings;

/** Timeline for the L summon and the Z Nine Dragon Emperor Sword ability. */
public final class EmperorSwordTimeline {
    public static final int SUMMON_TICKS = 56;
    public static final int SKILL_RIFT_OPEN = 12;
    public static final int SKILL_FIRST_FALL = 16;
    public static final int SKILL_IMPACT = 58;
    public static final int SKILL_CORE_START = 12;
    public static final int SKILL_CORE_FLIGHT = SKILL_IMPACT - SKILL_CORE_START;
    public static final int SKILL_TRAIL_END = 104;
    public static final int SKILL_END = 116;
    public static final int SKILL_FADE_START = 94;
    public static final int COOLDOWN_TICKS = 1800;
    public static final double SKILL_RADIUS = 24.0;
    public static final float SKILL_DAMAGE = 100.0f;

    /** Twelve authored pose keys; the renderer interpolates between them each frame. */
    public static final double[] SUMMON_KEYS = {
            0.00, 0.00, 0.08, 0.01, 0.16, 0.05, 0.25, 0.13,
            0.34, 0.26, 0.43, 0.41, 0.52, 0.57, 0.61, 0.71,
            0.70, 0.83, 0.79, 0.92, 0.89, 0.98, 1.00, 1.00
    };

    /** Twelve authored poses for the emperor blade's fall, interpolated every rendered frame. */
    public static final double[] CORE_FALL_KEYS = {
            0.00, 0.00, 0.08, 0.01, 0.17, 0.05, 0.26, 0.13,
            0.36, 0.27, 0.46, 0.47, 0.56, 0.70, 0.65, 0.87,
            0.74, 0.97, 0.83, 1.00, 0.92, 1.00, 1.00, 1.00
    };

    private EmperorSwordTimeline() {}

    public static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    public static double smooth(double value) {
        double k = clamp01(value);
        return k * k * (3.0 - 2.0 * k);
    }
}

