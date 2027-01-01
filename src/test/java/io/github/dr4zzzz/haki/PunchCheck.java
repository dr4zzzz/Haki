package io.github.dr4zzzz.haki;

/** Guards the overhand on the Iron Squire and the look at the hand after it. */
public final class PunchCheck {
    private static void check(boolean ok,String why) { if (!ok) throw new AssertionError(why); }
    private static double far(double[] a,double[] b) { return Math.hypot(a[0]-b[0],Math.hypot(a[1]-b[1],a[2]-b[2])); }
    public static void main(String[] args) {
        for (double distance : new double[]{20,32,42,56}) {
            // It comes down on the collar, right under the helm.
            double[] hit=PunchPose.fist(PunchPose.at(PunchPose.HIT,distance)), jaw=PunchPose.jaw(-1.5,0,0);
            check(far(hit,jaw)<.4 && hit[1]>22,"fist misses the collar: "+hit[0]+" "+hit[1]+" "+hit[2]);
            double[] back=PunchPose.fist(PunchPose.at(PunchPose.SWING-.01,distance));
            check(back[2]-hit[2]>30,"wind-up too small at "+distance+": "+(back[2]-hit[2]));
            // Over the top, still speeding up when it lands, and never at rest on the chest.
            double top=0, speed=0;
            for (double t=PunchPose.SWING+.1;t<PunchPose.HIT-.05;t+=.1) {
                double[] a=PunchPose.fist(PunchPose.at(t,distance)), b=PunchPose.fist(PunchPose.at(t+.1,distance));
                top=Math.max(top,b[1]);
                if (t>PunchPose.HIT-1) check(far(a,b)>=speed-.02,"the fist slows down before it lands at "+t);
                speed=far(a,b);
            }
            check(top>hit[1]+3,"not an overhand: "+top);
            check(speed>3,"no speed left on contact: "+speed);
            check(PunchPose.at(PunchPose.HIT-.5,distance).drop()<0,"he has not left the floor");
            for (double t=PunchPose.HIT+PunchPose.INK;t<PunchPose.BOOM+5;t+=.2) {
                var a=PunchPose.at(t,distance); var b=PunchPose.at(t+.2,distance);
                check(far(PunchPose.fist(a),PunchPose.fist(b))+Math.abs(PunchPose.lean(t)-PunchPose.lean(t+.2))>.1,"everything stands still at "+t);
            }
            double[] last=null;
            for (double t=0;t<=PunchPose.END;t+=.05) {
                double[] f=PunchPose.fist(PunchPose.at(t,distance));
                if (last!=null) {
                    boolean fast=t>=PunchPose.SWING && t<PunchPose.BOOM+1;
                    check(far(f,last)<(fast ? 3.4 : .95),"fist jumps "+far(f,last)+" at "+t);
                }
                last=f;
            }
            var end=PunchPose.at(PunchPose.END,distance);
            check(Math.abs(end.z()-distance)<1e-6 && Math.abs(end.x())<1e-6 && Math.abs(end.hop())<1e-6,"feet do not return");
        }
        // One cell a tick, downwards, from fully coated to the fist alone. Bare once it is spent.
        int cell=24;
        for (int t=PunchPose.WIND;t<PunchPose.HOLD;t++) {
            check(PunchPose.cell(t)==cell-1,"coating skips at "+t);
            cell=PunchPose.cell(t);
        }
        check(cell==6,"only the fist stays black, got "+cell);
        check(PunchPose.cell(PunchPose.BOOM+1)==PunchPose.BARE && PunchPose.cell(PunchPose.END)==PunchPose.NORMAL,"bare arm, then normal");
        // The arm as the game draws it must put the knuckles where the numbers say, for both hands.
        for (double t : new double[]{PunchPose.HOLD,PunchPose.SWING+1.4,PunchPose.HIT,PunchPose.BOOM+2}) for (boolean mirror : new boolean[]{false,true}) {
            var p=PunchPose.at(t,42);
            var arm=PunchPose.limb(p,-1,mirror);
            double cx=Math.cos(arm.pitch()),sx=Math.sin(arm.pitch()),cy=Math.cos(arm.yaw()),sy=Math.sin(arm.yaw()),cz=Math.cos(arm.roll()),sz=Math.sin(arm.roll());
            double lx=mirror ? 1 : -1,ly=10;
            double x1=lx,y1=cx*ly,z1=sx*ly, x2=cy*x1+sy*z1,z2=-sy*x1+cy*z1, x3=cz*x2-sz*y1,y3=sz*x2+cz*y1;
            double[] f=PunchPose.fist(p);
            double wx=p.x()-(mirror ? -1 : 1)*(arm.x()+x3)*PunchPose.SCALE, wy=(24-(arm.y()+y3))*PunchPose.SCALE-p.drop(), wz=p.z()+(arm.z()+z2)*PunchPose.SCALE;
            check(Math.hypot(wx-f[0],Math.hypot(wy-f[1],wz-f[2]))<.01,"limb angles drift at "+t+" "+mirror+": "+wx+" "+wy+" "+wz+" / "+f[0]+" "+f[1]+" "+f[2]);
        }
        double max=0,prev=PunchPose.lean(0);
        for (double t=0;t<=PunchPose.END;t+=.05) {
            double l=PunchPose.lean(t);
            check(Math.abs(l-prev)<(t>=PunchPose.HIT && t<PunchPose.BOOM+1 ? 5 : 1.3),"Squire snaps at "+t);
            max=Math.max(max,l); prev=l;
        }
        check(max>40 && Math.abs(prev)<1.5 && Math.abs(PunchPose.turn(PunchPose.END))<1.5 && Math.abs(PunchPose.sway(PunchPose.END))<1.5,"Squire is thrown back and comes to rest: "+max+" "+prev);
        check(PunchPose.turn(PunchPose.BOOM+3)<-20 && PunchPose.sway(PunchPose.BOOM+3)>8,"the Squire goes with the fist");
        // The camera may only cut into the hold, into the swing and into the aftermath. Never around the hit.
        PunchPose.Shot was=null;
        for (double t=PunchPose.WIND;t<PunchPose.BACK;t+=.05) {
            var s=PunchPose.shot(t,42);
            if (was!=null) {
                double d=Math.hypot(s.ex()-was.ex(),Math.hypot(s.ey()-was.ey(),s.ez()-was.ez()));
                boolean cut=false;
                for (int c : new int[]{PunchPose.HOLD,PunchPose.SWING,PunchPose.SETTLE}) cut|=Math.abs(t-c)<.051;
                check(cut || d<1,"camera jumps "+d+" at "+t);
            }
            was=s;
        }
        hand();
        System.out.println("PunchCheck passed");
    }

    /** Each look reaches further and lasts longer. Only the last one keeps the red. */
    private static void hand() {
        int reach=0, time=0;
        for (int step=1;step<=4;step++) {
            int far=0, lit=0, coat=-1;
            for (int t=0;t<HandPose.length(step);t++) {
                var r=HandPose.red(step,t);
                check(t>=HandPose.T0 || r.cells().length==0,"red too early");
                for (int c : r.cells()) { check(c>0 && c<31,"no such cell "+c+" in step "+step+" at "+t); if (c<24) far=Math.max(far,c); }
                for (int c : r.loose()) check(step==4 && c>0 && c<24,"loose cell "+c);
                if (r.cells().length>0) lit++;
                check(step==4 || r.coat()<0,"only the unlock coats the arm");
                check(r.coat()>=coat,"the coat slips back at "+t);
                coat=r.coat();
            }
            var last=HandPose.red(step,HandPose.length(step)-1);
            check(step==4 ? last.coat()==23 && last.cells().length>0 : last.cells().length==0,"step "+step+" ends wrong");
            check(far>reach && lit>time,"step "+step+" is no bigger than the one before");
            reach=far; time=lit;
            for (double t=.05;t<HandPose.length(step);t+=.05) for (boolean mirror : new boolean[]{false,true}) {
                var a=HandPose.hold(step,t-.05,mirror); var b=HandPose.hold(step,t,mirror);
                check(Math.hypot(a.at()[0]-b.at()[0],Math.hypot(a.at()[1]-b.at()[1],a.at()[2]-b.at()[2]))<(Math.abs(t-HandPose.T0-HandPose.SURGE)<.06 ? 2.2 : .75),"the hand jumps in step "+step+" at "+t);
                double[][] m=b.turn();
                double det=m[0][0]*(m[1][1]*m[2][2]-m[1][2]*m[2][1])-m[0][1]*(m[1][0]*m[2][2]-m[1][2]*m[2][0])+m[0][2]*(m[1][0]*m[2][1]-m[1][1]*m[2][0]);
                check(Math.abs(det-1)<1e-9,"the arm is turned inside out");
            }
        }
        check(HandPose.red(4,HandPose.T0+HandPose.SURGE-2).cells().length==0,"a silent beat before the surge");
    }
}
