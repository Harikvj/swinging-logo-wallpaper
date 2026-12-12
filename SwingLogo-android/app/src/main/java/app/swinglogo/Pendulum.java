package app.swinglogo;

/** Elastic pendulum. Positions are pixels from the anchor (top centre of the screen). */
class Pendulum {
    static final float H = 1 / 480f;
    float L, g, limit;
    float x, y, vx, vy, angle, spin, yaw, yawV, ripple, rippleV, tx, ty;
    boolean held;
    private float acc;

    void resize(float len, float limit) {
        if (L > 0) { x *= len / L; y *= len / L; vx *= len / L; vy *= len / L; } else y = len * 1.04f;
        L = len; this.limit = limit;
        float w = (float) (2 * Math.PI / 1.9); // one full swing takes about 1.9 s
        g = L * w * w;
    }
    void advance(float dt) { acc += Math.min(dt, .05f); while (acc >= H) { step(); acc -= H; } }
    boolean resting() { return !held && Math.hypot(vx, vy) / L + Math.abs(spin) + Math.abs(x) / L + Math.abs(yaw) + Math.abs(yawV) < .004; }
    void release(float fx, float fy) {
        held = false;
        float s = (float) Math.hypot(fx, fy), k = s > L * 7 ? L * 7 / s : 1;
        vx = fx * k; vy = fy * k;
    }
    private void step() {
        if (held) {
            float d = Math.max(1, (float) Math.hypot(tx, ty)), m = L * .55f;
            float e = d <= L ? d : L + m * (1 - (float) Math.exp(-(d - L) / m)); // band resists pulling
            float f = 1 - (float) Math.exp(-H * 60);
            x += (tx * e / d - x) * f; y += (ty * e / d - y) * f;
        } else {
            float d = Math.max(1, (float) Math.hypot(x, y)), nx = x / d, ny = y / d;
            float ax = -.35f * vx, ay = g - .35f * vy;
            if (d > L) {
                float t = Math.max(0, g / (.04f * L) * (d - L) + 3 * (vx * nx + vy * ny));
                ax -= nx * t; ay -= ny * t;
            }
            vx += ax * H; vy += ay * H; x += vx * H; y += vy * H;
            if (x > limit) { x = limit; vx = -Math.abs(vx) * .5f; }
            if (x < -limit) { x = -limit; vx = Math.abs(vx) * .5f; }
        }
        double d = Math.hypot(x, y);
        float a = d > L * .97 && y > -L * .2 ? (float) Math.atan2(-x, y) : 0;
        spin += (-190 * (angle - a) - 4 * spin) * H; angle += spin * H;
        rippleV += (-900 * ripple - 8 * rippleV - spin * L * .6f) * H; ripple += rippleV * H;
        float tg = Math.max(-.7f, Math.min(.7f, -vx / L * .2f)); // the logo turns a little as it swings
        yawV += (-35 * (yaw - tg) - 3 * yawV) * H; yaw += yawV * H;
    }
}
