package io.github.dr4zzzz.haki;

// Run with ./gradlew check. Guards the promises behind the alpha.69 balance pass.
public final class BalanceCheck {
    private static void check(boolean ok,String why) { if (!ok) throw new AssertionError(why); }
    private static boolean near(double a,double b) { return Math.abs(a-b)<.01; }
    public static void main(String[] args) {
        // Twenty zombies, one every two seconds, fill the knot or Conqueror's exactly.
        var in=new Balance.Intake();
        int points=0;
        for (int i=0;i<20;i++) points+=in.points(20,i*60);
        check(points==100,"20 zombies = 100 points, got "+points);
        // Small hits must not lose fractions.
        in=new Balance.Intake();
        points=0;
        for (int i=0;i<400;i++) points+=in.points(1,i*20);
        check(points==100,"1 HP hits, got "+points);
        in=new Balance.Intake();
        int ticks=0;
        for (int i=0;i<12;i++) ticks+=in.armTicks(20,i*200);
        check(ticks==1200,"12 zombies = 60 s, got "+ticks);
        // One enormous hit, then an endless farm.
        in=new Balance.Intake();
        check(in.points(1e6,0)==10,"burst of points");
        check(in.armTicks(1e6,0)==100,"burst of Armament");
        points=10; ticks=100;
        int t=0;
        while (ticks<1200) { t++; ticks+=in.armTicks(1e6,t); points+=in.points(1e6,t); }
        check(t==1100,"fastest Armament fill is 55 s, got "+t);
        check(points>=119 && points<=121,"2 points a second, got "+points);

        check(Balance.maceCost(0)==100 && Balance.maceCost(1)==300,"mace cost");
        check(Balance.ARM_SECONDS*20/Balance.maceCost(1)==4,"four full throws");
        check(Balance.affordable(99)<0 && Balance.affordable(100)==0 && Balance.affordable(300)==1
                && Balance.affordable(1200)==1,"affordable power");
        for (int arm=100;arm<=1200;arm++)
            check(Balance.maceCost(Balance.affordable(arm))<=arm,"never overdrawn");

        float previous=0;
        for (int i=0;i<=200;i++) {
            double p=i/200.0;
            float mob=Balance.maceTouch(p,false)+Balance.maceSlam(p,0,0,false);
            check(near(mob,Balance.maceDamage(p)),"both hits add up");
            check(mob>=previous,"more charge, more damage");
            previous=mob;
            // Density V, no armour, full health: hurts, never kills outright.
            check(Balance.maceTouch(p,true)+Balance.maceSlam(p,5,0,true)<20,"no one-throw player kill");
        }
        check(near(previous,48),"full throw");
        check(near(Balance.maceSlam(1,5,0,false)-Balance.maceSlam(1,0,0,false),10),"Density V");
        check(near(Balance.maceSlam(1,0,12.5f,false)-Balance.maceSlam(1,0,0,false),12.5),"Smite V");
        check(near(Balance.maceSlam(0,5,0,false)-Balance.maceSlam(0,0,0,false),2.5),"tap enchantments");

        check(near(Balance.strike(8,3),22.5) && near(Balance.strike(6,0),13.5),"Conqueror's strike");
        check(Balance.ARM_START<Balance.ARM_SECONDS*20,"Armament can start");
    }
}
