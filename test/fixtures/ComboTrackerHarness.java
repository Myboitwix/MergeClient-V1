package com.mergeclient.pvp;

public final class ComboTrackerHarness {
    public static void main(String[] args) {
        ComboTracker tracker = new ComboTracker();
        Object firstTarget = new Object();
        Object secondTarget = new Object();

        require(tracker.register(firstTarget, 10), "first valid attack must count");
        require(tracker.count() == 1, "first attack must create a one-hit combo");
        require(!tracker.register(firstTarget, 10), "same-target duplicate callback in one tick must be ignored");
        require(tracker.count() == 1, "duplicate callback must not increment the combo");
        require(tracker.register(firstTarget, 11), "a later attack must count");
        require(tracker.count() == 2, "a later hit on the same target must increment once");

        require(tracker.register(secondTarget, 11), "a different target starts its own combo");
        require(tracker.count() == 1, "changing targets must reset the combo to one");
        tracker.expire(51);
        require(tracker.count() == 1, "the 40-tick timeout boundary remains valid");
        tracker.expire(52);
        require(tracker.count() == 0, "the combo must reset after the timeout");

        require(tracker.register(firstTarget, 60), "a new attack after timeout must count");
        tracker.reset();
        require(tracker.count() == 0, "a miss/reset must clear the combo");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
