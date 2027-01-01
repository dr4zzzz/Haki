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
    static final int WIND=4, HOLD=22, SWING=28, HIT=31, BOOM=32, SETTLE=45, BACK=57, END=67;
    /** The ink frame hides the contact and lifts when the drive is already under way, so nobody ever stands still. 75 ms. */
    static final double INK=1.5;
    /** Model pixels are slightly smaller than world pixels on a player. */
    static final double SCALE=.9375;
    /** How far he is off the floor at the top of it, and how far over the top the arm comes. */
    private static final double HOP=4.6, OVER=42;

    /**
     * One solid Minecraft arm, never bent. Slide draws it back along its own line, below zero it is thrown out
     * past the socket. Front lays it against the chest instead of beside it. Rise tips the fist up, -90 hangs it
     * down. Across points it over the middle line, roll turns the whole arm over, thumb down.
     */
    record Arm(double slide,double front,double rise,double across,double roll) {
        Arm(double slide,double front,double rise) { this(slide,front,rise,0,0); }
        Arm mix(Arm b,double u) { return new Arm(l(slide,b.slide,u),l(front,b.front,u),l(rise,b.rise,u),l(across,b.across,u),l(roll,b.roll,u)); }
        Arm rise(double r) { return new Arm(slide,front,r,across,roll); }
    }
    /** Degrees, except x and z, which place the feet, and hop, which takes them off the floor. Tilt drops the head off to the far side and brings the punching shoulder up. */
    record Pose(double twist,double lean,double tilt,double legs,double hop,double head,double nod,double x,double z,Arm fist,Arm guard) {
        Pose mix(Pose b,double u) { return mix(b,u,u,u); }
        /** Feet and hips, shoulders and fist each on their own clock, so the punch can run up the body. */
        Pose mix(Pose b,double hips,double chest,double hand) { return mix(b,hips,chest,hand,chest); }
        Pose mix(Pose b,double hips,double chest,double hand,double lead) {
            return new Pose(l(twist,b.twist,chest),l(lean,b.lean,hips),l(tilt,b.tilt,chest),l(legs,b.legs,hips),l(hop,b.hop,hips),l(head,b.head,chest),l(nod,b.nod,chest),
                    l(x,b.x,hips),l(z,b.z,hips),fist.mix(b.fist,hand),guard.mix(b.guard,lead));
        }
        Pose stand(double x,double z) { return new Pose(twist,lean,tilt,legs,hop,head,nod,x,z,fist,guard); }
        Pose with(double hop,Arm fist) { return new Pose(twist,lean,tilt,legs,hop,head,nod,x,z,fist,guard); }
        /** How far the whole body sinks so that the spread feet stay on the floor, less the hop. */
        double drop() {
            double a=Math.toRadians(legs);
            return (Math.max(0,12*(1-Math.cos(a))-.6*Math.sin(a))-hop)*SCALE;
        }
    }
    private static final Pose READY=new Pose(-24,3,0,15,0,20,2,0,42,new Arm(1.5,2,16),new Arm(2,2,28));
    // Weight on the back foot, chest turned away, the fist pulled back beside the chin. The lead hand finds the distance.
    private static final Pose WOUND=new Pose(-52,-8,-5,32,0,46,4,-3,46,new Arm(5.5,4,10),new Arm(3.5,2,42));
    /** One last, deeper coil right before it goes. */
    private static final Pose LOADED=new Pose(-70,-15,-9,45,0,62,8,-3,49,new Arm(7,4,14),new Arm(4,2.5,50));
    /** First touch: an overhand on the jaw, off the floor, the arm turned over and already on its way down. */
    private static final Pose STRIKE=aim(new Pose(56,8,20,34,HOP,-48,8,-3,20,new Arm(0,0,0,10,34),new Arm(0,0,-112)),jaw(-1.5,0,0),0);
    /** Half a tick later: the whole body is behind a fist that is sunk into the collar. */
    private static final Pose BURIED=aim(new Pose(66,11,24,36,HOP-.4,-58,10,-3,18,new Arm(-1,0,0,16,44),new Arm(0,0,-126)),low(jaw(16,-10,4)),1.2);
    /** Down and across, his weight dropped through it, while the Squire is already leaving the fist. */
    private static final Pose THROUGH=aim(new Pose(76,20,27,45,0,-66,14,-3,10,new Arm(-3,0,0,24,62),new Arm(0,0,-140)),new double[]{-8,12.5,-4.5},0);
    /** Snapped back behind the hands, a touch further than it will rest. */
    private static final Pose GUARD=new Pose(-32,-1,0,22,0,28,2,-3,27,new Arm(2.5,2.5,16),new Arm(2,2,28));

    /** Where the front of the collar, right under the helm, has gone. */
    static double[] jaw(double lean,double turn,double sway) {
        double[] j=apply(mul(rx(-lean),mul(rz(sway),ry(turn))),0,19.6,3.6);
        return new double[]{j[0],j[1]+3,j[2]};
    }
    private static double[] low(double[] at) { return new double[]{at[0],at[1]-2.2,at[2]}; }
    /** Move the feet and tip the arm until the knuckles are this deep in that spot. */
    private static Pose aim(Pose p,double[] at,double deep) {
        for (int i=0;i<60;i++) {
            double[] f=fist(p);
            p=p.stand(p.x-f[0]+at[0],p.z-f[2]+at[2]-deep).with(p.hop,p.fist.rise(p.fist.rise+(at[1]-f[1])*3));
        }
        return p;
    }

    /** @param distance the puncher's real distance from the Squire, in units */
    static Pose at(double t,double distance) {
        Pose ready=READY.stand(0,distance), wound=WOUND.stand(WOUND.x,Math.max(34,Math.min(46,distance+4)));
        Pose loaded=LOADED.stand(LOADED.x,wound.z+3);
        if (t<WIND) return ready;
        if (t<HOLD) return ready.mix(wound,ease((t-WIND)/13));
        if (t<SWING) return wound.mix(loaded,.2*ease((t-HOLD)/4)+.8*ease((t-SWING+2.5)/2.5));
        if (t<HIT) {
            // Load, explode, accelerate: the hips go first and drag the shoulders round. The fist stays
            // behind until the body has almost arrived, then fires in about a single tick.
            double u=(t-SWING)/(HIT-SWING), h=Math.pow(Math.max(0,(u-.4)/.6),2.8);
            Pose p=loaded.mix(STRIKE,Math.pow(u,2.2),Math.pow(u,2.4),h,Math.pow(Math.max(0,(u-.6)/.4),1.3));
            // The guard stays up until the fist is on its way past it.
            // He leaves the floor on the way in and the fist comes over the top, so it lands falling.
            return p.with(HOP*Math.sin(Math.PI/2*Math.min(1,u*1.25)),p.fist.rise(p.fist.rise+OVER*Math.sin(Math.PI*Math.pow(u,1.7))));
        }
        if (t<BOOM) {
            Pose p=STRIKE.mix(BURIED,Math.min(1,(t-HIT)*2));
            return p.stand(p.x+Math.sin(t*14)*.35*(1-(t-HIT)/(BOOM-HIT)),p.z);
        }
        double b=t-BOOM;
        if (b<3.2) return BURIED.mix(THROUGH,1-Math.pow(1-b/3.2,2.4));
        if (t<SETTLE) return THROUGH.mix(GUARD,ease((b-3.2)/3.6));
        return GUARD.mix(ready,ease((t-SETTLE)/10));
    }

    private static double[][] torso(Pose p) { return mul(rz(-p.tilt),mul(rx(p.lean),ry(p.twist))); }
    private static double[][] turned(Arm a) { return mul(ry(a.across),mul(rx(-90-a.rise),ry(a.roll))); }
    /** Middle of a shoulder. Body space: facing +z, y up from the soles, the right arm at -x. */
    private static double[] socket(Pose p,int side) {
        Arm a=side<0 ? p.fist : p.guard;
        double[] s=apply(torso(p),6*side,10,a.front), d=apply(turned(a),0,a.slide,0);
        return new double[]{s[0]+d[0],s[1]+12+d[1],s[2]+d[2]};
    }
    /** @param side -1 for the punching arm, 1 for the other. Model pixels, ready for the vanilla arm. */
    static Part limb(Pose p,int side,boolean mirror) {
        Arm a=side<0 ? p.fist : p.guard;
        double[] s=socket(p,side), o=apply(turned(a),side,0,0); // Vanilla hangs the arm one pixel inside its middle.
        double f=mirror ? 1 : -1;
        return part((mirror ? -1 : 1)*(s[0]-o[0]),24-(s[1]-o[1]),-(s[2]-o[2]),mul(ry(f*a.across),mul(rx(-90-a.rise),ry(f*a.roll))));
    }
    /** Knuckles in local space. */
    static double[] fist(Pose p) {
        double[] s=socket(p,-1), d=apply(turned(p.fist),0,-10,0);
        return new double[]{p.x-(s[0]+d[0])*SCALE,(s[1]+d[1])*SCALE-p.drop(),p.z-(s[2]+d[2])*SCALE};
    }

    static final int NORMAL=-2, BARE=-1;
    /** Cell of the arm sheet. The wind-up is the coating animation backwards, one cell a tick. */
    static int cell(double t) {
        int i=(int)Math.floor(t);
        if (i<WIND || i>=END) return NORMAL;
        if (i<HOLD) return 23-(i-WIND);
        if (i<SWING) return new int[]{6,6,5,6,5,6,5}[i-HOLD];
        if (i<HIT) return 5;
        if (i<BOOM) return 4-(i-HIT);
        return i==BOOM ? 1 : BARE;
    }

    /** Backward lean of the Squire in degrees. The chest stays against the fist for as long as it drives. */
    static double lean(double t) {
        if (t<WIND) return 0;
        if (t<HIT) return -1.5*ease((t-WIND)/15);
        if (t<BOOM) return -1.5+17.5*Math.min(1,(t-HIT)*2)+.8*Math.sin(t*14)*(1-(t-HIT)/(BOOM-HIT));
        double b=t-BOOM, peak=47;
        if (b<2) return 16+(peak-16)*(1-Math.pow(1-b/2,2));
        if (b<4.5) return peak-4*ease((b-2)/2.5); // Hangs at the bottom of it, out of the arm's way.
        return 43*Math.exp(-(b-4.5)/7)*Math.cos((b-4.5)/3.6);
    }
    /** It goes with the fist: spun round on its post and thrown over sideways, then swung back. */
    static double turn(double t) { return -follow(t,10,30); }
    static double sway(double t) { return follow(t,4,14); }
    private static double follow(double t,double first,double peak) {
        if (t<HIT) return 0;
        if (t<BOOM) return first*Math.min(1,(t-HIT)*2);
        double b=t-BOOM;
        if (b<2.6) return first+(peak-first)*(1-Math.pow(1-b/2.6,2));
        if (b<4.5) return peak;
        return peak*Math.exp(-(b-4.5)/6)*Math.cos((b-4.5)/3.9);
    }
    /** The blow lifts the front of the iron foot. It slams down again on LAND. */
    static final int LAND=BOOM+7;
    static double tip(double t) {
        double u=(t-BOOM)/(LAND-BOOM);
        return u<=0 || u>=1 ? 0 : 12*4*Math.pow(u,.75)*(1-Math.pow(u,.75));
    }

    private static final double[] SHAKE={0,3,-2.4,1.8,-1.2,.8,-.5,1,-.6,.2,0};
    /** Eye, then the point it looks at, then the vertical field of view it was composed for. */
    record Shot(double ex,double ey,double ez,double lx,double ly,double lz,double fov,boolean onFist) {}
    static Shot shot(double t,double distance) {
        if (t<HOLD) {
            double u=ease((t-WIND)/15);
            return new Shot(50-11*u,10-2.5*u,33+11*u,-4-2*u,15.5+1.5*u,30+7*u,56,false);
        }
        if (t<SWING) {
            double[] f=fist(at(t,distance));
            return new Shot(f[0]+24,f[1]-3,f[2]-19,f[0]-4,f[1]-1.2,f[2]+4,50,true);
        }
        if (t<SETTLE) {
            // One unbroken shot from the swing to the last ring. The lens closes in on the hit and is
            // thrown open when it goes through.
            double b=Math.max(0,t-BOOM), k=ease(b/9);
            int i=Math.min(SHAKE.length-2,(int)b);
            double s=SHAKE[i]+(SHAKE[i+1]-SHAKE[i])*(Math.min(b,SHAKE.length-1)-i);
            if (t>=HIT && t<BOOM) s=.5*Math.sin(t*17);
            double fov=t<BOOM ? 52-14*Math.pow(Math.max(0,Math.min(1,(t-SWING)/(HIT-SWING))),2) : 38+14*(1-Math.pow(1-Math.min(1,b/3),3))-2*ease((b-4)/8);
            return new Shot(57+24*k,19+8*k+s,44-9*k,0,16.5+1.5*k+s*.8,17-33*k+10*(1-Math.max(0,Math.min(1,(t-SWING)/(HIT-SWING)))),fov,false);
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
    static double[][] rz(double deg) {
        double c=Math.cos(Math.toRadians(deg)), s=Math.sin(Math.toRadians(deg));
        return new double[][]{{c,-s,0},{s,c,0},{0,0,1}};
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
        double[][] torso=mul(rz(-side*p.tilt),mul(rx(p.lean),ry(side*p.twist))), all=mul(torso,mul(ry(side*yaw),rx(pitch)));
        double[] at=apply(torso,x,y-12,z);
        return part(at[0],at[1]+12,at[2],all);
    }
    private static Part part(double x,double y,double z,double[][] m) {
        return new Part((float)x,(float)y,(float)z,(float)Math.atan2(m[2][1],m[2][2]),
                (float)Math.asin(Math.max(-1,Math.min(1,-m[2][0]))),(float)Math.atan2(m[1][0],m[0][0]));
    }
}
