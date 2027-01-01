package io.github.dr4zzzz.haki;

/**
 * The punch on the Iron Squire as plain numbers: timing, poses, camera and coating.
 * No Minecraft classes here, so PunchCheck can test all of it.
 * Local space: the Squire's feet are the origin, +z points back at the puncher, +x is the
 * puncher's right and 16 units are one block.
 */
final class PunchPose {
    private PunchPose() {}

    // Ticks. The server grants progress on HIT. Everything else is drawn by the client.
    static final int WIND=4, HOLD=22, SWING=28, HIT=31, BOOM=34, SETTLE=47, BACK=59, END=69;
    /** Model pixels are slightly smaller than world pixels on a player. */
    static final double SCALE=.9375;
    static final double[] TARGET={0,18.5,3.2};

    /** Degrees, except x and z, which place the feet. "off" is the other arm. */
    record Pose(double twist,double arm,double armYaw,double lean,double legs,double off,double offYaw,
                double head,double nod,double x,double z) {
        Pose mix(Pose b,double u) {
            return new Pose(l(twist,b.twist,u),l(arm,b.arm,u),l(armYaw,b.armYaw,u),l(lean,b.lean,u),l(legs,b.legs,u),
                    l(off,b.off,u),l(offYaw,b.offYaw,u),l(head,b.head,u),l(nod,b.nod,u),l(x,b.x,u),l(z,b.z,u));
        }
        /** How far the hips sink so that the spread feet stay on the floor. */
        double drop() {
            double a=Math.toRadians(legs);
            return Math.max(0,12*(1-Math.cos(a))-.6*Math.sin(a))*SCALE;
        }
    }
    private static final Pose READY=new Pose(-8,-60,0,4,12,-40,0,8,0,0,42);
    private static final Pose WOUND=new Pose(-72,-132,-70,-17,38,-48,66,66,10,-5,46);
    private static final Pose STRIKE=aim(new Pose(54,-80,-54,26,44,58,-20,-48,-16,-3,24));
    private static final Pose LATE=new Pose(30,-52,-32,12,32,30,-16,-26,-6,STRIKE.x,STRIKE.z+1);

    /** Move the feet and raise the arm until the knuckles rest on the chest plate. */
    private static Pose aim(Pose p) {
        for (int i=0;i<40;i++) {
            double[] f=fist(p);
            p=new Pose(p.twist,p.arm-(TARGET[1]-.3-f[1])*2.5,p.armYaw,p.lean,p.legs,p.off,p.offYaw,p.head,p.nod,
                    p.x-f[0],p.z-(f[2]-TARGET[2]-.2));
        }
        return p;
    }

    /** @param distance the puncher's real distance from the Squire, in units */
    static Pose at(double t,double distance) {
        Pose ready=place(READY,0,distance), wound=place(WOUND,WOUND.x,Math.max(34,Math.min(46,distance+4)));
        if (t<WIND) return ready;
        if (t<HOLD) return ready.mix(wound,ease((t-WIND)/15));
        if (t<SWING) return strain(wound,t-HOLD);
        if (t<HIT) {
            double left=1-(t-SWING)/(HIT-SWING);
            return strain(wound,SWING-HOLD).mix(STRIKE,1-left*left);
        }
        if (t<BOOM) return STRIKE;
        if (t<SETTLE) return STRIKE.mix(LATE,ease((t-BOOM-5)/7));
        return LATE.mix(ready,ease((t-SETTLE)/10));
    }
    private static Pose place(Pose p,double x,double z) {
        return new Pose(p.twist,p.arm,p.armYaw,p.lean,p.legs,p.off,p.offYaw,p.head,p.nod,x,z);
    }
    // The body keeps creeping back while everything else holds still.
    private static Pose strain(Pose p,double t) {
        return new Pose(p.twist-3*ease(t/2)-.5*t,p.arm,p.armYaw,p.lean,p.legs,p.off,p.offYaw,p.head,p.nod,p.x,p.z);
    }

    /** Knuckles in local space. */
    static double[] fist(Pose p) {
        // In body space the player faces +z with the feet at 0, so the right arm sits at -5.
        double[][] upper=mul(rx(p.lean),ry(p.twist)), arm=mul(upper,mul(ry(p.armYaw),rx(p.arm)));
        double[] s=apply(upper,-5,10,0), h=apply(arm,-1,-10,0);
        return new double[]{p.x-(s[0]+h[0])*SCALE,(s[1]+h[1]+12)*SCALE-p.drop(),p.z-(s[2]+h[2])*SCALE};
    }

    static final int NORMAL=-2, BARE=-1;
    /** Cell of the arm sheet. The wind-up is the coating animation backwards, one cell a tick. */
    static int cell(double t) {
        int i=(int)Math.floor(t);
        if (i<WIND || i>=END) return NORMAL;
        if (i<HOLD) return 23-(i-WIND);
        if (i<SWING) return new int[]{6,6,5,6,5,5}[i-HOLD];
        if (i<HIT) return 5;
        if (i<BOOM) return 4-(i-HIT);
        return i==BOOM ? 1 : BARE;
    }

    /** Backward lean of the Squire in degrees. */
    static double lean(double t) {
        if (t<WIND) return 0;
        if (t<HIT) return -1.5*ease((t-WIND)/15);
        if (t<BOOM) return 3+(t-HIT)*1.2;
        double b=t-BOOM, peak=32;
        if (b<4) return 6.6+(peak-6.6)*(1-(1-b/4)*(1-b/4));
        return peak*Math.exp(-(b-4)/9)*Math.cos((b-4)/4.3);
    }

    private static final double[] SHAKE={0,1.5,-1.3,1,-.8,.5,-.3,.2,0};
    /** Eye, then the point it looks at, then the vertical field of view it was composed for. */
    record Shot(double ex,double ey,double ez,double lx,double ly,double lz,double fov,boolean onFist) {}
    static Shot shot(double t,double distance) {
        if (t<HOLD) {
            double u=ease((t-WIND)/15);
            return new Shot(50-11*u,10-2.5*u,33+11*u,-4-2*u,15.5+1.5*u,30+7*u,56,false);
        }
        if (t<SWING) {
            double[] f=fist(at(t,distance));
            return new Shot(f[0]+8.5,f[1]+1.5,f[2]+12.5,-3,19,14,52,true);
        }
        if (t<HIT) return new Shot(54,19,40,0,16.5,13,50,false);
        if (t<BOOM) {
            double j=(t-HIT<1 ? .5 : t-HIT<2 ? -.4 : .3);
            return new Shot(33,21+j,22,-1,18.3+j,8,50,false);
        }
        if (t<SETTLE) {
            double b=t-BOOM, k=ease(b/6);
            int i=Math.min(7,(int)b);
            double s=SHAKE[i]+(SHAKE[i+1]-SHAKE[i])*(Math.min(b,8)-i);
            return new Shot(66+30*k,21+9*k+s,24+12*k,0,17+s*.8+2*k,-6-16*k,50,false);
        }
        double s=Math.min(t,BACK)-SETTLE;
        return new Shot(31-.3*s,27,38-.2*s,0,17.2,1,48,false);
    }

    /** Shockwaves leave the back one after another: tick, distance behind, full radius in blocks. */
    static final double[][] RINGS={{0,13,1.3},{2,27,1.9},{4,45,2.55}};

    static double ease(double t) {
        double x=Math.max(0,Math.min(1,t));
        return x*x*(3-2*x);
    }
    private static double l(double a,double b,double u) { return a+(b-a)*u; }

    // ---- three by three rotations, for folding the torso's turn into each limb
    static double[][] rx(double deg) {
        double c=Math.cos(Math.toRadians(deg)), s=Math.sin(Math.toRadians(deg));
        return new double[][]{{1,0,0},{0,c,-s},{0,s,c}};
    }
    static double[][] ry(double deg) {
        double c=Math.cos(Math.toRadians(deg)), s=Math.sin(Math.toRadians(deg));
        return new double[][]{{c,0,s},{0,1,0},{-s,0,c}};
    }
    static double[][] mul(double[][] a,double[][] b) {
        double[][] r=new double[3][3];
        for (int i=0;i<3;i++) for (int j=0;j<3;j++) for (int k=0;k<3;k++) r[i][j]+=a[i][k]*b[k][j];
        return r;
    }
    static double[] apply(double[][] m,double x,double y,double z) {
        return new double[]{m[0][0]*x+m[0][1]*y+m[0][2]*z,m[1][0]*x+m[1][1]*y+m[1][2]*z,m[2][0]*x+m[2][1]*y+m[2][2]*z};
    }

    /** Where a model part ends up: pivot in model pixels, then pitch, yaw and roll in radians. */
    record Part(float x,float y,float z,float pitch,float yaw,float roll) {}
    /**
     * Turns a part with the torso about the hips. Model space is body space rolled half a turn
     * about x (y down, facing -z), so yaw changes sign and pitch does not.
     */
    static Part upper(Pose p,boolean mirror,double x,double y,double z,double yaw,double pitch) {
        double side=mirror ? 1 : -1;
        double[][] torso=mul(rx(p.lean),ry(side*p.twist)), all=mul(torso,mul(ry(side*yaw),rx(pitch)));
        double[] at=apply(torso,x,y-12,z);
        return new Part((float)at[0],(float)(at[1]+12),(float)at[2],
                (float)Math.atan2(all[2][1],all[2][2]),(float)Math.asin(Math.max(-1,Math.min(1,-all[2][0]))),
                (float)Math.atan2(all[1][0],all[0][0]));
    }
}
