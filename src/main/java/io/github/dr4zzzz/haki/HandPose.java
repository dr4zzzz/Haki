package io.github.dr4zzzz.haki;

import java.util.*;

/**
 * The look at the hand after each step towards Advanced Armament: where the arm is and how much red is on it.
 * Plain numbers, so the build can check them. Times are in ticks. Space is the camera's own: 16 units to a block,
 * x right, y up, -z ahead. HandLook draws it; the hand sounds are cut to these same ticks.
 */
final class HandPose {
    private HandPose() {}
    /** The red begins here. */
    static final int T0=9;
    /** From here the red slips away, and on the last step it comes back for good. Counted from T0. */
    static final int DIE=23, SURGE=35;
    private static final int[] LENGTH={0,31,36,50,100}, PEAK={0,1,5,16,SURGE+2};
    static int length(int step) { return LENGTH[step]; }

    /**
     * @param cells lightning cells of the Advanced arm sheet, drawn over each other
     * @param coat  cell of the Advanced coat, or -1 for bare skin
     * @param loose the same lightning again on a bigger shell, pad units off the arm
     */
    record Red(int[] cells,int coat,int[] loose,float pad) {}
    private static final int[] NONE={};
    private static Red only(int... cells) { return new Red(cells,-1,NONE,0); }

    static Red red(int step,double t) {
        int k=(int)Math.floor(t-T0);
        if (k<0) return only();
        if (step==1) return switch (k) { // One spark.
            case 0 -> only(1); case 1 -> only(2); case 2 -> only(3); case 3 -> only(4); case 6 -> only(1);
            default -> only();
        };
        if (step==2) return switch (k) { // The whole fist, cut off, and one more flicker.
            case 0 -> only(1); case 1 -> only(2); case 2 -> only(3,24); case 3 -> only(4,25); case 4 -> only(5,26);
            case 5 -> only(6,24); case 6 -> only(6,25); case 7 -> only(5,26); case 8 -> only(3);
            case 13 -> only(24); case 14 -> only(3,25); case 15 -> only(2,26); case 16 -> only(1);
            default -> only();
        };
        if (k<9) return k>5 ? only(k+1,k-3,24+k%4) : k>3 ? only(k+1,k-3) : only(k+1);
        if (k<DIE) return only(new int[]{10,11,10,9,10,11,11}[k%7],new int[]{3,5,7,4,6}[k%5],24+k%6);
        if (step==3 || k<SURGE) return switch (k-DIE) {
            case 0 -> only(8,25); case 2 -> only(5); case 3 -> only(2);
            case 6 -> step==3 ? only(1) : only();
            default -> only();
        };
        int j=k-SURGE, front=2*j+1;
        var cells=new ArrayList<Integer>();
        if (j<34) { // Wave after wave up the arm, closest together at the start.
            int gap=j<16 ? 4 : 7;
            for (int c=front;c>0;c-=gap) if (c<24 && (j<16 || front-c<26)) cells.add(c);
            if (j>=10) for (int o : j<20 ? new int[]{0,5,11,17} : new int[]{0,11}) cells.add((2*j+o)%23+1);
            cells.add(24+j%6);
        } else {
            cells.add(24+j%7);
            if (j%21<14) cells.add(j%21+1);
        }
        int[] loose=NONE;
        if (j<22 && j%3!=2) loose=j>2 ? new int[]{(2*j)%21+2,(2*j+9)%21+2} : new int[]{front+2};
        return new Red(cells.stream().mapToInt(i -> i).toArray(),Math.min(front,23),loose,.9f+.5f*(j%2));
    }

    /** How full the newest quarter of the bar is. It fills as the red peaks. */
    static double fill(int step,double t) { return clamp((t-T0-PEAK[step])/5); }
    /** How solid the bar is. */
    static double shown(int step,double t) { return clamp((t-4)/4)*clamp((LENGTH[step]-t)/5); }

    /** Where the top of the arm is, and three columns: the arm's own x, y (fist to shoulder) and z. */
    record Hold(double[] at,double[][] turn) {}
    static Hold hold(int step,double t,boolean mirror) {
        double length=LENGTH[step], k=t-T0;
        double up=Math.min(1,Math.max(0,t/8))-1;
        up=1+2.2*up*up*up+1.2*up*up;
        double down=PunchPose.ease((t-(length-8))/8);
        double heat=switch (step) {
            case 1 -> k>=0 && k<4 ? .25 : 0;
            case 2 -> k>=0 && k<9 || k>=13 && k<17 ? .5 : 0;
            default -> k>=0 && k<DIE ? Math.min(1,k/9) : 0;
        };
        if (step==4 && k>=SURGE) heat=1.5*Math.exp(-(k-SURGE)/16)+.35;
        heat*=.13;
        // The clench: one short hard pull into itself.
        double c=k-new double[]{0,10,18.5,31,29.8}[step];
        double clench=c>-.5 ? Math.exp(-Math.max(0,c)/1.6)*Math.min(1,(c+.5)/.5) : 0;
        double turn=-38+(step<4 ? 62 : 74)*PunchPose.ease((t-5)/(length-18))+7*clench;
        double x=3.8+3*(1-up)+2.5*down+heat*Math.sin(t*9.1);
        double y=2.1-15*(1-up)-16*down+.35*Math.sin(t*.16)-.9*clench+.6*jolt(step,t)+heat*Math.sin(t*11.7+1);
        double z=-15.9+heat*Math.sin(t*7.3+2);
        double[] b={.36/LINE,-.84/LINE,.42/LINE}; // From the fist up to the shoulder, upside down: the fist is raised.
        double flat=Math.hypot(b[0],b[1]);
        double[] a={b[1]/flat,-b[0]/flat,0};
        double[] n={a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]};
        double[][] m=PunchPose.mul(new double[][]{{a[0],b[0],n[0]},{a[1],b[1],n[1]},{a[2],b[2],n[2]}},PunchPose.ry(turn));
        double[] top=PunchPose.apply(m,0,10,0);
        top=new double[]{x+top[0],y+top[1],z+top[2]};
        if (mirror) {
            top[0]=-top[0];
            m[0][1]=-m[0][1]; m[0][2]=-m[0][2]; m[1][0]=-m[1][0]; m[2][0]=-m[2][0];
        }
        return new Hold(top,m);
    }
    private static final double LINE=Math.sqrt(.36*.36+.84*.84+.42*.42);
    /** The surge kicks the arm and the view. */
    static double jolt(int step,double t) {
        double j=t-T0-SURGE;
        return step==4 && j>=0 ? 3*Math.exp(-j/2.2)*Math.cos(j*2.1) : 0;
    }
    private static double clamp(double v) { return Math.max(0,Math.min(1,v)); }
}
