package io.github.dr4zzzz.haki;

/** Shared clock, in ticks since lightning contact. Only the server picks release. */
final class MaceSpin {
    static final int FULL=200, THROW_TICKS=6;
    private static final int LOOP=40; // Seven complete rotations at terminal speed.
    static final double PASS=.26; // Head comes past the outside of the wrist.
    private MaceSpin() {}

    // A release clock fits in one byte, retaining the exact angle after the cap.
    static int clock(int ticks) {
        return ticks<FULL ? Math.max(0,ticks) : FULL+(ticks-FULL)%LOOP;
    }
    static double power(double t) { return Math.clamp(t/FULL,0,1); }
    static double rate(double t) {
        double u=power(t);
        return (.5+3*u*u*(3-2*u))/20;
    }
    // Integral of rate. Never integrate frame deltas, including on long holds.
    static double turns(double t) {
        double u=power(t);
        return 5*u+30*u*u*u*(1-.5*u)+Math.max(0,t-FULL)*7/LOOP;
    }

    static int flight(int ticks) { return (int)Math.round(10-6*power(ticks)); }
    static double altitude(int ticks) { return 10+90*power(ticks); }
    static float damage(int ticks) { double p=power(ticks);return (float)(8+40*p*p); }
    static float contact(int ticks) { return (float)(2+3*power(ticks)); }

    static int riseTicks(int ticks,double distance,double outbound) {
        // Keep the original 90% speed target. Bound the duration when point blank.
        double cruise=Math.max(.01,outbound*.9/flight(ticks));
        int min=(int)Math.round(6+14*power(ticks)), max=(int)Math.round(16+38*power(ticks));
        return Math.clamp((int)Math.ceil(distance/cruise)+1,min,max);
    }

    static int pass(boolean aiming,double age,int release,float pitch) {
        // Both sample peaks are about 53 ms in, adjusted for playback pitch.
        double predicted=age+1.06/pitch;
        double angle=aiming ? turns(predicted) : finish(release,predicted);
        return (int)Math.floor(angle-PASS);
    }

    private static double remaining(int release) {
        double from=turns(release);
        return Math.ceil(from-1e-9)-from;
    }
    // Finish only the outstanding arc. Overlap the last two ticks with the elbow pull.
    static int settle(int release) {
        return Math.max(0,(int)Math.ceil(remaining(release)/(.126+.034*power(release))));
    }
    static int extra(int release) { return Math.max(0,settle(release)-2); }
    static double finish(int release,double age) {
        double start=turns(release),arc=remaining(release);
        int duration=settle(release);
        if(duration==0 || age>=duration) return start+arc;
        double u=Math.max(0,age/duration);
        // Hermite to a stationary, indexed grip. Clamp slope for very short arcs.
        double slope=Math.min(rate(release)*duration,3*arc);
        return start+arc*u*u*(3-2*u)+slope*u*(1-u)*(1-u);
    }
}
