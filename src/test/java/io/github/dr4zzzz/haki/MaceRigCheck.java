package io.github.dr4zzzz.haki;

/** First-person cast: joined up in time, and hand, arm and mace joined up in space. */
final class MaceRigCheck {
    private static void check(boolean ok,String why){ if(!ok) throw new AssertionError(why); }
    private static double gap(MaceRig.Pose a,MaceRig.Pose b){
        return Math.sqrt(Math.pow(a.x()-b.x(),2)+Math.pow(a.y()-b.y(),2)+Math.pow(a.z()-b.z(),2));
    }
    private static double turn(MaceRig.Pose a,MaceRig.Pose b){
        return Math.acos(Math.clamp(a.dx()*(double)b.dx()+a.dy()*(double)b.dy()+a.dz()*(double)b.dz(),-1,1));
    }
    private static double swing(MaceRig.Pose a,MaceRig.Pose b){
        return Math.abs(Math.IEEEremainder(a.theta()-b.theta(),2*Math.PI));
    }
    private static void join(MaceRig.Pose a,MaceRig.Pose b,boolean mace,String why){
        check(gap(a,b)<2e-3 && turn(a,b)<4e-3 && (!mace || swing(a,b)<4e-3),why);
    }
    // Head direction and swing normal, in the same order as SkyView.grip.
    private static double[] turned(MaceRig.Pose r,double x,double y,double z){
        double c=Math.cos(r.plane()),s=Math.sin(r.plane()),x1=c*x+s*z,z1=-s*x+c*z;
        double d=Math.cos(r.lean()),e=Math.sin(r.lean());
        return new double[]{d*x1-e*y,e*x1+d*y,z1};
    }
    private static void frame(MaceRig.Pose r,boolean head){
        // The drawn arm must always run off the bottom of a 70 degree hand view.
        double ey=r.y()-MaceRig.REACH*r.dy(),ez=r.z()-MaceRig.REACH*r.dz();
        check(ez>-.08 || ey+.1<ez*Math.tan(Math.toRadians(35)),"shoulder end in view");
        double[] n=turned(r,0,0,1);
        double out=Math.abs(n[0]*r.dx()+n[1]*r.dy()+n[2]*r.dz());
        check(out<Math.sin(Math.toRadians(30)),"forearm follows the swing");
        if(!head) return;
        double[] v=turned(r,-Math.sin(r.theta()),Math.cos(r.theta()),0);
        for(double q=.38;q<=.68;q+=.06){
            double along=q*(v[0]*r.dx()+v[1]*r.dy()+v[2]*r.dz());
            if(along<-.1) check(Math.sqrt(q*q-along*along)>.124,"head clears the arm");
        }
    }
    static void run(){
        double e=1e-3;
        for(float h:new float[]{-1,1}){
            join(MaceRig.charge(26,h),MaceRig.swing(0,h),true,"raise to spin");
            double opening=swing(MaceRig.charge(26,h),MaceRig.charge(26-e,h))/(2*Math.PI*e);
            check(Math.abs(opening-MaceSpin.rate(0))<1e-3,"spin is already moving at contact");
            for(double a=0;a<260;a+=.05){
                var p=MaceRig.swing(a,h);
                frame(p,true);
                check(gap(p,MaceRig.swing(a+.05,h))<.008,"smooth spin");
            }
            join(MaceRig.swing(240-1e-5,h),MaceRig.swing(200,h),true,"held spin loop");
            for(int c=1;c<240;c++){
                int n=MaceSpin.duration(c);
                join(MaceRig.swing(c,h),MaceRig.release(c,0,h),true,"spin to throw");
                join(MaceRig.release(c,n,h),MaceRig.follow(c,0,h),true,"throw to follow-through");
                double before=gap(MaceRig.release(c,n-.02,h),MaceRig.release(c,n,h));
                double after=gap(MaceRig.follow(c,0,h),MaceRig.follow(c,.02,h));
                check(before>.0004 && Math.abs(before-after)<.25*Math.max(before,after),"hand keeps its speed at release");
                for(double a=0;a<n;a+=.05){
                    var p=MaceRig.release(c,a,h);
                    frame(p,false);
                    check(gap(p,MaceRig.release(c,a+.05,h))<.025,"smooth throw");
                }
                for(double a=0;a<20;a+=.05){
                    frame(MaceRig.follow(c,a,h),false);
                    check(gap(MaceRig.follow(c,a,h),MaceRig.follow(c,a+.05,h))<.025,"smooth follow-through");
                }
                for(double s:new double[]{2,9,30}){
                    join(MaceRig.follow(c,s,h),MaceRig.reach(c,s,0,h),false,"follow-through to reach");
                    join(MaceRig.reach(c,s+12,12,h),MaceRig.caught(0,h),false,"reach to catch");
                }
            }
        }
        check(gap(MaceRig.follow(200,0,1),MaceRig.follow(200,1,1))
                >1.3*gap(MaceRig.follow(2,0,1),MaceRig.follow(2,1,1)),"full charge throws the hand harder");
        check(MaceRig.raised(26)==1 && MaceRig.lowered(0)==1 && MaceRig.lowered(12)==0,"idle blend");
    }
}
