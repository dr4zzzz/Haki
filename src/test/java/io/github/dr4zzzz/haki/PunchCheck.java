package io.github.dr4zzzz.haki;

/** Guards the Iron Squire punch: it must land, join up between stages and peel the coating in order. */
public final class PunchCheck {
    private static void check(boolean ok,String why) { if (!ok) throw new AssertionError(why); }
    public static void main(String[] args) {
        for (double distance : new double[]{20,32,42,56}) {
            double[] hit=PunchPose.fist(PunchPose.at(PunchPose.HIT,distance));
            check(Math.abs(hit[0])<.1 && Math.abs(hit[1]-18.2)<.15 && Math.abs(hit[2]-3.4)<.1,
                    "fist misses the chest: "+hit[0]+" "+hit[1]+" "+hit[2]);
            double[] back=PunchPose.fist(PunchPose.at(PunchPose.SWING-.01,distance));
            check(back[2]-hit[2]>34,"wind-up too small at "+distance+": "+(back[2]-hit[2]));
            check(back[1]>20.5,"fist is not cocked high: "+back[1]);
            double[] last=null;
            for (double t=0;t<=PunchPose.END;t+=.05) {
                double[] f=PunchPose.fist(PunchPose.at(t,distance));
                if (last!=null) {
                    double d=Math.hypot(f[0]-last[0],Math.hypot(f[1]-last[1],f[2]-last[2]));
                    boolean fast=t>=PunchPose.SWING && t<PunchPose.HIT+.06;
                    check(d<(fast ? 3.2 : .8),"fist jumps "+d+" at "+t);
                }
                last=f;
            }
            var end=PunchPose.at(PunchPose.END,distance);
            check(Math.abs(end.z()-distance)<1e-6 && Math.abs(end.x())<1e-6,"feet do not return");
        }
        // One cell a tick, downwards, from fully coated to the fist alone.
        int cell=24;
        for (int t=PunchPose.WIND;t<PunchPose.HOLD;t++) {
            check(PunchPose.cell(t)==cell-1,"coating skips at "+t);
            cell=PunchPose.cell(t);
        }
        check(cell==6,"only the fist stays black, got "+cell);
        check(PunchPose.cell(PunchPose.BOOM+1)==PunchPose.BARE && PunchPose.cell(PunchPose.END)==PunchPose.NORMAL,"bare arm, then normal");
        // Folding the torso into a limb must give the same knuckles as the plain chain.
        var p=PunchPose.at(PunchPose.HOLD,42);
        var arm=PunchPose.upper(p,false,-5,2,0,p.armYaw(),p.arm());
        double cx=Math.cos(arm.pitch()),sx=Math.sin(arm.pitch()),cy=Math.cos(arm.yaw()),sy=Math.sin(arm.yaw()),cz=Math.cos(arm.roll()),sz=Math.sin(arm.roll());
        double lx=-1,ly=10; // knuckles, from the arm's pivot
        double x1=lx,y1=cx*ly,z1=sx*ly, x2=cy*x1+sy*z1,z2=-sy*x1+cy*z1, x3=cz*x2-sz*y1,y3=sz*x2+cz*y1;
        double[] f=PunchPose.fist(p);
        double wx=p.x()-(arm.x()+x3)*PunchPose.SCALE, wy=(24-(arm.y()+y3))*PunchPose.SCALE-p.drop(), wz=p.z()+(arm.z()+z2)*PunchPose.SCALE;
        check(Math.hypot(wx-f[0],Math.hypot(wy-f[1],wz-f[2]))<.01,"limb angles drift: "+wx+" "+wy+" "+wz+" / "+f[0]+" "+f[1]+" "+f[2]);
        double max=0,prev=PunchPose.lean(0);
        for (double t=0;t<=PunchPose.END;t+=.05) {
            double l=PunchPose.lean(t);
            check(Math.abs(l-prev)<(Math.abs(t-PunchPose.HIT)<.06 ? 5 : 1.1),"Squire snaps at "+t);
            max=Math.max(max,l); prev=l;
        }
        check(max>30 && Math.abs(prev)<1.5,"Squire slams back and comes to rest: "+max+" "+prev);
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
        System.out.println("PunchCheck passed");
    }
}
