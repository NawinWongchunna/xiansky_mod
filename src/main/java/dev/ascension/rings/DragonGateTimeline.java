package dev.ascension.rings;

/** Timing and authored motion poses for the X skill, Ninefold Rift: Dragon Crosscut. */
public final class DragonGateTimeline {
    public static final int TRAVEL_START = 10;
    public static final int IMPACT = 62;
    public static final int FADE_START = 78;
    public static final int TOTAL = 100;
    public static final int COOLDOWN_TICKS = 1400;
    public static final double RADIUS = 14.0;
    public static final float DAMAGE = 34.0f;

    /** Twelve motion poses, smoothly interpolated at render tickDelta for a continuous dragon spiral. */
    public static final double[] DRAGON_PATH_KEYS = {
            0.00, 0.00, 0.08, 0.01, 0.16, 0.04, 0.25, 0.11,
            0.34, 0.23, 0.43, 0.41, 0.52, 0.62, 0.61, 0.81,
            0.70, 0.94, 0.80, 0.99, 0.90, 1.00, 1.00, 1.00
    };

    private DragonGateTimeline() {}

    public static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    public static double smooth(double value) {
        double t = clamp01(value);
        return t * t * (3.0 - 2.0 * t);
    }

    public static double pathProgress(double time) {
        double u = clamp01((time - TRAVEL_START) / (IMPACT - TRAVEL_START));
        for (int i = 2; i < DRAGON_PATH_KEYS.length; i += 2) {
            if (u <= DRAGON_PATH_KEYS[i]) {
                double t0 = DRAGON_PATH_KEYS[i - 2], v0 = DRAGON_PATH_KEYS[i - 1];
                double t1 = DRAGON_PATH_KEYS[i], v1 = DRAGON_PATH_KEYS[i + 1];
                double span = t1 - t0;
                double k = (u - t0) / span;
                double slope0 = i == 2 ? 0.0
                        : (v1 - DRAGON_PATH_KEYS[i - 3]) / (t1 - DRAGON_PATH_KEYS[i - 4]);
                double slope1 = i + 2 >= DRAGON_PATH_KEYS.length ? 0.0
                        : (DRAGON_PATH_KEYS[i + 3] - v0) / (DRAGON_PATH_KEYS[i + 2] - t0);
                double k2 = k * k, k3 = k2 * k;
                double value = (2.0 * k3 - 3.0 * k2 + 1.0) * v0
                        + (k3 - 2.0 * k2 + k) * span * slope0
                        + (-2.0 * k3 + 3.0 * k2) * v1
                        + (k3 - k2) * span * slope1;
                return Math.max(v0, Math.min(v1, value));
            }
        }
        return 1.0;
    }
}
