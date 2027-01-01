package io.github.dr4zzzz.haki;

/** Shared clock, in ticks since lightning contact. Only the server picks release. */
final class MaceSpin {
    static final int FULL=200;
    private static final int LOOP=40; // Seven complete rotations at terminal speed.
    // A forward cut and its much softer return occur half a turn apart.
    private static final double[] PEAK_TICKS={5.86,3.7,2.4,1.56};
    static final int BURST=6;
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

    static int bank(double age) {
        double rps=20*rate(age);
        return rps<1.1 ? 0 : rps<1.9 ? 1 : rps<2.85 ? 2 : 3;
    }
    static float pitch(double age) {
        return (float)(.91+.14*(rate(age)-.025)/.15);
    }
    static int pass(boolean aiming,double age,int release) {
        // Start the actual recording early enough for its peak to hit the pass.
        double charge=aiming?age:release;
        double predicted=age+PEAK_TICKS[bank(charge)]/pitch(charge);
        double angle=aiming ? turns(predicted) : finish(release,predicted);
        return (int)Math.floor(2*(angle-.25));
    }

    // Look along the swing plane, leaving a small angle to see the thickness.
    // The wrist is to one side of the eye, so compensate for its lateral offset.
    static float wristYaw(float hand) { return -90-23*hand-17; }
    static boolean burst(boolean aiming,int release,float contact) {
        return (aiming || release>=FULL) && contact>=FULL && contact<FULL+BURST;
    }

    // The projectile emerges 34 degrees forward of vertical. Pick the next
    // usable crossing, allowing space for the elbow to load behind the head.
    static final double EXIT=34.0/360;
    static double drive(double t) { return (rate(t)-.025)/.15; }
    private static double arc(int release) {
        double position=turns(release);
        return Math.ceil(position+.31+.32*drive(release)-EXIT)+EXIT-position;
    }
    static int duration(int release) {
        double average=(rate(release)+(1-EXIT)/flight(release))*.5;
        double d=drive(release);
        // The spin phase changes the arc left to travel. Keep the limits narrow
        // enough that a charged throw is always quicker than a short one.
        return Math.clamp((int)Math.round(arc(release)/average),
                (int)Math.round(9-5*d),(int)Math.round(12-5*d));
    }
    private static double exitRate(int release) {
        return Math.max((1-EXIT)/flight(release),2*arc(release)/duration(release)-rate(release));
    }
    // Join the actual approach velocity to the airborne tumble. The wrist
    // never brakes into an intermediate pose or interpolates backwards.
    static double finish(int release,double age) {
        int n=duration(release);
        double u=Math.clamp(age/n,0,1),v=1-u;
        return turns(release)+arc(release)*u*u*(3-2*u)
                +n*u*v*(rate(release)*v-exitRate(release)*u);
    }
    static double airborne(int release,double age) {
        int n=flight(release);
        double u=Math.clamp(age/n,0,1);
        return EXIT+(1-EXIT)*u+(exitRate(release)*n-(1-EXIT))*u*(1-u)*(1-u);
    }

    // Internal pose time runs 0..6 through the final stroke. At high speed
    // the shoulder commits in three ticks instead of six.
    static float stroke(int release,float age) {
        double width=Math.min(duration(release),6-3*drive(release));
        return (float)(6*Math.clamp(1+(age-duration(release))/width,0,1));
    }
    // Signed travel on both sides of the instant the hand opens. Matching
    // slopes keep the empty hand moving forward after handoff.
    static float carry(int release,double fromLaunch) {
        double span=fromLaunch<0?2:flight(release);
        double v=Math.max(0,1-Math.abs(fromLaunch)/span);
        return (float)(fromLaunch*v*v*(.22+.78*drive(release)));
    }
}
