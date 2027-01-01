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
            double prev=MaceSpin.turns(c);
            for(int j=0;j<=16*(MaceSpin.extra(c)+6);j++){
                double theta=MaceSpin.finish(c,j/16.0);
                check(j!=0 || Math.abs(theta-prev)<1e-8,"first release frame");
                check(theta+1e-8>=prev,"no reverse spin");
                check(theta-prev<.02,"no snap");
                if(j>=16*(MaceSpin.extra(c)+2)) check(Math.abs(theta-Math.rint(theta))<1e-8,"indexed grip");
                prev=theta;
            }
        }
        for(int fps:new int[]{24,30,60,144,240}){
            int prior=-1,hits=0;
            for(int frame=0;frame<=fps*14;frame++){
                double t=frame*20.0/fps;
                int loop=(int)Math.max(0,(t-200)/40);
                double a=t-40*loop;
                float pitch=.77f+.42f*(float)((MaceSpin.rate(a)-.025)/.15);
                int pass=MaceSpin.pass(true,a,0,pitch)+7*loop;
                if(pass!=prior){
                    check(pass==prior+1,"pass order");
                    prior=pass;
                    hits++;
                }
            }
            check(hits==34,"one swoosh per pass at "+fps+" fps");
        }
    }
}
