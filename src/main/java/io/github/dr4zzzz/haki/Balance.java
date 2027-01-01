package io.github.dr4zzzz.haki;

/** Every gameplay number in one place. Plain Java, so BalanceCheck can test it without the game. */
final class Balance {
    private Balance() {}

    // ---- Charging. Health actually removed from the victim, times the weight of that victim.
    static final double HP_PER_POINT=4;      // Conqueror's meter and the Willpower Knot (100 points)
    static final double HP_PER_ARMAMENT=240; // A whole Armament meter: 12 zombies
    static final double HOSTILE=1, NEUTRAL=.5, HARMLESS=0;
    static final double POINTS_PER_SECOND=2; // Fastest possible Conqueror's gain
    static final double ARMAMENT_FILL=60;    // Fastest possible full Armament refill, in seconds
    static final int BURST_SECONDS=5;        // The two limits above are averaged over this long

    // ---- Armament
    // Stored in twelfths of a percent, which keeps meters saved by older versions in proportion.
    // Time never drains it. Each melee hit landed and each hit taken does, once per tick at most.
    static final int ARM_PERCENT=12, ARM_CAP=100*ARM_PERCENT;
    static final int ARM_HIT=3*ARM_PERCENT, ARM_LOW=25*ARM_PERCENT, ARM_TOGGLE=20;
    /** A throw being charged is never cut short by hits, so the last sliver stays until release. */
    static int afterHit(int arm,boolean charging) { return Math.max(charging ? 1 : 0,arm-ARM_HIT); }
    static int percent(int arm) { return (arm+ARM_PERCENT-1)/ARM_PERCENT; }

    // ---- Conqueror's
    static final int KING_COOLDOWN=30*20, KING_RADIUS=10, KING_MAX_RADIUS=24, KING_STUN=20;
    static final int FAINT_TICKS=5*20;
    static final float FAINT_HEALTH=40;
    static final float KING_CRIT=1.5f, KING_POWER=1.5f;
    static float strike(float attack,float enchantments) {
        return Math.max(0,(attack*KING_CRIT+enchantments)*KING_POWER);
    }

    // ---- Mace throw. Power runs from 0 (tap) to 1 (full charge).
    static final int MACE_TAP=10*ARM_PERCENT, MACE_FULL=25*ARM_PERCENT;
    static final int MACE_MIN=MACE_FULL;     // Needed to start charging, so a full throw is always covered
    static final double MACE_PLAYERS=1/3.0;  // Before the victim's armour
    static final double SHIELD_LOOK=45;      // Degrees from the falling mace that still block it
    static final double DENSITY=2;           // Extra slam damage per level at full charge
    static final int FIRE_SECONDS=4;         // Per Fire Aspect level, as in vanilla
    static final double WIND_RADIUS=3;
    static double wind(int level) { return .3+.2*level; }
    static int maceCost(double power) { return (int)Math.round(MACE_TAP+(MACE_FULL-MACE_TAP)*power); }
    static float maceDamage(double power) { return (float)(8+40*power*power); }
    static float maceContact(double power) { return (float)(2+3*power); }
    /** Taps get a quarter of the enchantment bonus, full charges all of it. */
    static double enchantScale(double power) { return .25+.75*power; }
    static float maceSlam(double power,int density,float enchantments,boolean player) {
        double base=maceDamage(power)-maceContact(power);
        double total=base+(DENSITY*density+enchantments)*enchantScale(power);
        return (float)(player ? total*MACE_PLAYERS : total);
    }
    static float maceTouch(double power,boolean player) {
        return (float)(player ? maceContact(power)*MACE_PLAYERS : maceContact(power));
    }

    /** Refills steadily and holds a few seconds' worth, so one huge hit cannot fill a meter. */
    static final class Bucket {
        private final double rate, cap;
        private double level;
        private int last=-1;
        Bucket(double perTick) { rate=perTick; cap=level=perTick*20*BURST_SECONDS; }
        double take(double wanted,int tick) {
            if (last>=0) level=Math.min(cap,level+Math.max(0,tick-last)*rate);
            last=tick;
            double got=Math.min(wanted,level);
            level-=got;
            return got;
        }
    }
    /** Per-player charging state: two limiters and the parts of a unit still owed. */
    static final class Intake {
        private final Bucket arm=new Bucket(ARM_CAP/(ARMAMENT_FILL*20)), king=new Bucket(POINTS_PER_SECOND/20);
        private double armPart, kingPart;
        int armament(double hp,int tick) {
            armPart+=arm.take(hp/HP_PER_ARMAMENT*ARM_CAP,tick);
            int whole=(int)armPart;
            armPart-=whole;
            return whole;
        }
        int points(double hp,int tick) {
            kingPart+=king.take(hp/HP_PER_POINT,tick);
            int whole=(int)(kingPart+1e-9);
            kingPart=Math.max(0,kingPart-whole);
            return whole;
        }
    }
}
