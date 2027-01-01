package io.github.dr4zzzz.haki;

// Run with ./gradlew check. These checks need no game instance or test framework.
public final class MaceSpinCheck {
    private static void check(boolean ok,String why){
        if(!ok) throw new AssertionError(why);
    }
    public static void main(String[] args){
        check(MaceSpin.altitude(0)==10 && MaceSpin.altitude(200)==100,"height");
        check(MaceSpin.damage(0)==8 && MaceSpin.damage(100)==18 && MaceSpin.damage(200)==48,"damage");
        check(MaceSpin.flight(0)==10 && MaceSpin.flight(200)==4,"flight");
        check(MaceSpin.turns(200)==20 && MaceSpin.turns(240)==27,"terminal speed");
        for(int t=1;t<=1200;t++){
            int c=MaceSpin.clock(t);
            check(c>=0 && c<256 && (c<<24)>>>24==c,"wire clock");
            check(MaceSpin.rate(t)>=MaceSpin.rate(t-1),"speed");
            check(MaceSpin.flight(t)<=MaceSpin.flight(t-1),"flight duration");
            check(MaceSpin.altitude(t)>=MaceSpin.altitude(t-1),"altitude");
            check(MaceSpin.damage(t)>=MaceSpin.damage(t-1),"damage");
            double delta=MaceSpin.turns(t)-MaceSpin.turns(c);
            check(Math.abs(delta-Math.rint(delta))<1e-8,"phase wrap");
            check(MaceSpin.damage(c)==MaceSpin.damage(t),"capped damage");
            check(MaceSpin.altitude(c)==MaceSpin.altitude(t),"capped rebound");
            for(double d:new double[]{0,.4,5,14,32}){
                int rise=MaceSpin.riseTicks(c,MaceSpin.altitude(c)-1,d);
                check(rise>=6 && rise<=54,"rise length");
            }
            int n=MaceSpin.duration(c);
            check(n>=3 && n<=12,"release window");
            check(MaceSpin.stroke(c,0)==0 && MaceSpin.stroke(c,n)==6,"arm stroke");
            double start=MaceSpin.turns(c),prev=start;
            for(int j=0;j<=16*n;j++){
                double theta=MaceSpin.finish(c,j/16.0);
                check(j!=0 || Math.abs(theta-start)<1e-8,"first release frame");
                check(j==0 || theta>prev,"no dead stop or reversal");
                check(theta-prev<.02,"no snap");
                prev=theta;
            }
            check(Math.abs(prev-Math.floor(prev)-MaceSpin.EXIT)<1e-8,"release angle");
            double h=1.e-5;
            double before=(prev-MaceSpin.finish(c,n-h))/h;
            double after=(MaceSpin.airborne(c,h)-MaceSpin.EXIT)/h;
            check(Math.abs((MaceSpin.finish(c,h)-start)/h-MaceSpin.rate(c))<1e-5,"spin continuity");
            check(Math.abs(before-after)<1e-5,"launch continuity");
            check(MaceSpin.carry(c,-h)<0 && MaceSpin.carry(c,h)>0,"hand travels through release");
            check(MaceSpin.airborne(c,MaceSpin.flight(c))==1,"rebound orientation");
        }
        // Full charge finishes the same overhead motion in fewer ticks
        // than a fresh cast, while both move through the same release axis.
        // Every release phase at full charge must beat every release in the first 3 s.
        for(int full=200;full<240;full++) for(int tap=0;tap<=60;tap++)
            check(MaceSpin.duration(full)<MaceSpin.duration(tap),"accelerated throw");
        check(MaceSpin.carry(200,1)>MaceSpin.carry(2,1),"follow-through");
        // A charge cannot reach full after release. The packed clock can
        // revisit 200, but the presentation clock fires only once.
        check(!MaceSpin.burst(false,199,200),"early release");
        check(MaceSpin.burst(false,200,200),"release on cap");
        int bright=0;
        for(int t=0;t<=1200;t++) if(MaceSpin.burst(true,0,t)) bright++;
        check(bright==MaceSpin.BURST,"single full burst");
        for(int hand:new int[]{-1,1}){
            double yaw=Math.toRadians(MaceSpin.wristYaw(hand));
            // Signed normal toward the eye determines projected rotation.
            double view=-hand*.535*Math.sin(yaw)+1.2*Math.cos(yaw);
            check(view<-.18 && view>-.57,"clockwise, edge-on orbit");
        }
        for(int fps:new int[]{24,30,60,144,240}){
            int prior=-1,hits=0;
            for(int frame=0;frame<=fps*14;frame++){
                double t=frame*20.0/fps;
                int loop=(int)Math.max(0,(t-200)/40);
                double a=t-40*loop;
                int pass=MaceSpin.pass(true,a,0)+14*loop;
                if(pass>prior){
                    check(pass==prior+1,"pass order");
                    prior=pass;
                    hits++;
                }
            }
            // The 69th sample is already playing at 14 s. Its peak falls
            // 1.43 ticks later, exactly one quarter into the next revolution.
            check(hits==69 && prior==68,"half-turn cue timing at "+fps+" fps");
        }
    }
}
