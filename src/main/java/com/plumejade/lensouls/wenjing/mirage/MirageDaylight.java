package com.plumejade.lensouls.wenjing.mirage;

import java.util.Arrays;

/** Local visual clock. Never advances world data or the integrated server's clock. */
public final class MirageDaylight {
    public static final MirageDaylight CLIENT = new MirageDaylight();
    private static final int TICKS = 25;
    private final double[] history = new double[TICKS];
    private int cursor;
    private double previous, current;

    private static double ease(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double target(double z, boolean hall) {
        return hall ? 1 : ease(Math.clamp((z - 175) / 60, 0, 1));
    }

    public void reset(double z, boolean hall) {
        previous = current = target(z, hall);
        Arrays.fill(history, current);
        cursor = 0;
    }

    public void tick(double z, boolean hall) {
        history[cursor] = target(z, hall);
        previous = current;
        // Each change contributes a 25-tick smoothstep. Moving continuously
        // never restarts the transition, and a stationary target settles exactly.
        double sum = 0;
        for (int age = 0; age < TICKS; age++) {
            double weight = ease((age + 1.0) / TICKS) - ease((double) age / TICKS);
            sum += history[(cursor + TICKS - age) % TICKS] * weight;
        }
        current = Math.clamp(sum, 0, 1);
        cursor = (cursor + 1) % TICKS;
    }

    public double darkness(float partialTick) {
        return previous + (current - previous) * Math.clamp(partialTick, 0, 1);
    }

    public double time(float partialTick) {
        return 6000 + 12000 * darkness(partialTick);
    }
}
