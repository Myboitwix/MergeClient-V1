package com.mergeclient.pvp;

/** Tracks consecutive hits on one target while rejecting duplicate callbacks in the same game tick. */
public final class ComboTracker {
    private Object target;
    private int count;
    private int lastHitTick = Integer.MIN_VALUE;

    public boolean register(Object hitTarget, int tick) {
        if (hitTarget == null || (hitTarget == target && tick == lastHitTick)) return false;
        if (hitTarget != target || lastHitTick == Integer.MIN_VALUE || tick < lastHitTick
                || tick - lastHitTick > 40) {
            count = 1;
        } else {
            count++;
        }
        target = hitTarget;
        lastHitTick = tick;
        return true;
    }

    public void expire(int tick) {
        if (count > 0 && (tick < lastHitTick || tick - lastHitTick > 40)) reset();
    }

    public void reset() {
        target = null;
        count = 0;
        lastHitTick = Integer.MIN_VALUE;
    }

    public int count() {
        return count;
    }

    public int lastHitTick() {
        return lastHitTick;
    }
}
