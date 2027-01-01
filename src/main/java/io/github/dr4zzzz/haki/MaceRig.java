package io.github.dr4zzzz.haki;

/**
 * First-person mace cast. One function of time gives the hand, the forearm and
 * the swing angle, so the three cannot drift apart. View space: x right, y up,
 * -z forward. Everything is authored for the right hand and mirrored.
 */
final class MaceRig {
    /** Grip position, unit forearm direction (elbow to fist), twist, swing plane yaw and mace angle in radians. */
    record Pose(float x,float y,float z,float dx,float dy,float dz,float twist,float plane,float lean,float theta) {}

    static final float ARM=.86f, STRETCH=1.3f, MACE=.72f;
    /** Grip to shoulder end of the drawn arm. */
    static final double REACH=(.75-.11)*ARM*STRETCH;
    // The swing follows the forearm, tipped in over the top and out at the
    // bottom so the head clears the outside of the arm on its way back.
    static final double YAW=Math.toRadians(15), LEAN=Math.toRadians(16);
    private static final double FX=-Math.sin(YAW), FZ=-Math.cos(YAW);

    // Hand, then elbow.
    private static final double[] SWING={.43,-.15,-.96, .45,-.84,-.24};
    private static final double[] REST={.47,-.95,-.74, .50,-1.58,-.20};
    private static final double[] CATCH={.41,-.12,-1.0, .44,-.82,-.26};
    private static final double[] LOAD={.06,.07,.17, .04,.07,.10};
    private static final double[] OPEN={-.07,.07,-.15, -.01,.02,-.06};
    private static final double[] THROUGH={-.25,-.24,-.20, -.08,-.10,-.10};
    private MaceRig() {}

    static double ease(double x) { x=Math.clamp(x,0,1); return x*x*x*(10+x*(6*x-15)); }
    private static double[] mix(double[] a,double[] b,double t) {
        double[] r=new double[6];
        for(int i=0;i<6;i++) r[i]=a[i]+(b[i]-a[i])*t;
        return r;
    }
    private static double[] add(double[] a,double[] b,double k) {
        double[] r=a.clone();
        for(int i=0;i<6;i++) r[i]+=b[i]*k;
        return r;
    }

    /** Hand drives a small circle opposite the head and slightly ahead of it. */
    private static void orbit(double[] p,double theta,double drive,double amount) {
        double r=(.040+.045*drive)*amount, q=theta+.55;
        double up=-r*Math.cos(q), out=-r*Math.sin(q);
        p[0]+=out*FX; p[1]+=up; p[2]+=out*FZ;
        // The elbow gives a little the same way, so the arm pumps rather than hinges.
        p[3]+=.3*out*FX; p[4]+=.35*up; p[5]+=.3*out*FZ;
    }

    /** s is ticks from the hand opening, negative while the throw is still held. */
    private static double[] stroke(int release,double s) {
        double n=MaceSpin.duration(release), k=.75+.45*MaceSpin.drive(release);
        double through=3.4-1.2*MaceSpin.drive(release);
        double[] time={-n,-.5*n,0,through,through+11};
        double[][] key={SWING,add(SWING,LOAD,k),add(SWING,OPEN,k),add(SWING,THROUGH,k),REST};
        if(s<=time[0]) return SWING.clone();
        if(s>=time[4]) return REST.clone();
        int i=0;
        while(s>time[i+1]) i++;
        double w=time[i+1]-time[i],u=(s-time[i])/w,v=1-u;
        double[] r=new double[6];
        for(int c=0;c<6;c++) {
            double a=slope(time,key,i,c),b=slope(time,key,i+1,c);
            r[c]=key[i][c]+(key[i+1][c]-key[i][c])*u*u*(3-2*u)+w*u*v*(a*v-b*u);
        }
        return r;
    }
    private static double slope(double[] t,double[][] k,int i,int c) {
        return i==0 || i==4 ? 0 : (k[i+1][c]-k[i-1][c])/(t[i+1]-t[i-1]);
    }

    private static Pose pose(double[] p,double twist,double turns,float h) {
        double x=p[0]-p[3],y=p[1]-p[4],z=p[2]-p[5],l=Math.sqrt(x*x+y*y+z*z);
        return new Pose((float)(h*p[0]),(float)p[1],(float)p[2],(float)(h*x/l),(float)(y/l),(float)(z/l),
                (float)(h*twist),(float)(-Math.PI/2+h*YAW),(float)(h*LEAN),(float)(2*Math.PI*(turns-Math.rint(turns))));
    }

    /** Raise, lean back a little, then meet the lightning already moving at the opening spin rate. */
    static Pose charge(double age,float h) {
        double u=Math.clamp((age-12)/14,0,1), lean=14*MaceSpin.rate(0)*u*u*(u-1);
        double[] p=SWING.clone();
        double dip=.05*Math.sin(Math.PI*u)*Math.sin(Math.PI*u);
        p[1]-=dip; p[2]+=dip;
        return pose(p,0,lean,h);
    }
    static Pose swing(double age,float h) {
        double turns=MaceSpin.turns(age),theta=2*Math.PI*turns,on=ease(age/12),d=MaceSpin.drive(age);
        double[] p=SWING.clone();
        orbit(p,theta,d,on);
        // The bolt knocks the hand down once.
        p[1]-=.05*impulse(age/1.6);
        return pose(p,twist(theta,d)*on,turns,h);
    }
    static Pose release(int release,double age,float h) {
        double n=MaceSpin.duration(release),turns=MaceSpin.finish(release,age),theta=2*Math.PI*turns;
        double d=MaceSpin.drive(release),on=ease(release/12.0)*(1-ease(age/n));
        double[] p=stroke(release,age-n);
        orbit(p,theta,d,on);
        p[1]-=.05*impulse((release+age)/1.6);
        return pose(p,twist(theta,d)*on,turns,h);
    }
    /** Empty hand after launch. Runs on its own clock, so a hit or a miss never cuts it short. */
    static Pose follow(int release,double since,float h) {
        return pose(stroke(release,since),0,MaceSpin.airborne(release,since),h);
    }
    static Pose reach(int release,double since,double age,float h) {
        return pose(mix(stroke(release,since),CATCH,ease((age-1)/10)),0,0,h);
    }
    static Pose caught(double age,float h) {
        double[] p=CATCH.clone();
        double kick=impulse(age/1.8);
        p[1]-=.08*kick; p[2]+=.17*kick; p[5]+=.07*kick;
        return pose(p,-.10*kick,-.075*impulse(age/2.4),h);
    }
    static double raised(double age) { return ease(age/17); }
    static double lowered(double age) { return 1-ease((age-4)/8); }

    private static double twist(double theta,double drive) { return (.10+.10*drive)*Math.sin(theta); }
    /** Zero at rest, one at x=1, then a soft decay. */
    private static double impulse(double x) { return x<=0?0:x*Math.exp(1-x); }
}
