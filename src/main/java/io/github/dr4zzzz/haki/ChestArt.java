package io.github.dr4zzzz.haki;

import java.util.Arrays;

/**
 * Advanced Armament unlocks as a treasure chest. Draws the whole pop-up into a 480 by 270 picture whose bottom edge is
 * the bottom of the screen. Times are in ticks from the moment it appears.
 * Everything except the lettering sits on a grid of big pixels, 240 by 135: the user wants it chunky, not detailed.
 */
final class ChestArt {
    static final int W=480, H=270;
    /** The lid flies open, the lid comes down again, and the chest is gone. */
    static final int BOOM=66, OUT=148, END=161;
    private static final int SLAM=6;
    /** The bar's quarters turn into padlocks, and the padlocks give way. */
    private static final double[] FIX={7,8.5,10,11.5};
    private static final int[] BREAK={21,32,43,61}, LOCK={-25,-8,8,25};
    /** The lid straining against the last lock. */
    private static final double[] STRAIN={46,50,53.5,56,58,59.6};

    private static final int CX=120, FLOOR=109, BW=68, BH=24, LH=13;
    private static final int INK=0x170c08, IRON=0x5f626e, IRON_LIGHT=0x8f939e, CREAM=0xfff3cc, KEYHOLE=0x8c1a26;
    private static final int[] EYES={0x5a0c1a,0xa01828,0xd02038,0xff3a3e,0xff6a5c}, WOOD={0x4a2c16,0x7a4f28,0x99683a},
            SPARK={0xfff3cc,0xff5a4a,0xe0264a};
    /** Where the parts are in gui/chest.png: x, y, width, height. */
    private static final int SHEET=96;
    private static final int[] BASE={0,0,68,24}, LID={0,24,70,13}, HEAP={0,37,68,20}, SKULL={72,0,10,7}, SHUT={72,16,9,11}, FREE={72,28,9,12};
    private static final int[][] COIN={{72,8,5,5},{78,8,4,5},{83,8,3,5},{78,8,4,5}}, GLINT={{12,-4},{30,-9},{52,-5},{43,-8},{20,-7}};

    final int[] out=new int[W*H];
    private final int[] sheet, burst;
    /** Both pictures as ARGB, row by row: gui/chest.png and the burst from the end of the rope animation. */
    ChestArt(int[] sheet,int[] burst) { this.sheet=sheet; this.burst=burst; }

    private static double unit(double u) { return Math.max(0,Math.min(1,u)); }
    private static double ease(double u) { u=unit(u); return u*u*(3-2*u); }
    private static double spring(double u,double s) { double v=unit(u)-1; return 1+(s+1)*v*v*v+s*v*v; }
    private static int near(double v) { return (int)Math.rint(v); }
    private static int mix(int from,int to,double u) {
        int c=0;
        for (int s=16;s>=0;s-=8) { int a=from>>s&255; c|=(int)(a+((to>>s&255)-a)*u)<<s; }
        return c;
    }

    /** One small pixel. */
    private void dot(int x,int y,int rgb) { if (x>=0 && y>=0 && x<W && y<H) out[y*W+x]=0xff000000|rgb; }
    private void fill(int x,int y,int w,int h,int rgb) { for (int j=0;j<h;j++) for (int i=0;i<w;i++) dot(x+i,y+j,rgb); }
    /** A block of big pixels. */
    private void rect(int x,int y,int w,int h,int rgb) { rect(x,y,w,h,rgb,255); }
    private void rect(int x,int y,int w,int h,int rgb,int alpha) {
        int x0=Math.max(0,2*x), x1=Math.min(W,2*(x+w)), y1=Math.min(H,2*(y+h));
        if (x0<x1) for (int j=Math.max(0,2*y);j<y1;j++) Arrays.fill(out,j*W+x0,j*W+x1,alpha<<24|rgb);
    }
    /** A part of the sheet. The keyhole takes its own colour; flash bleaches the whole part. */
    private void part(int[] p,int x,int y,int rows,int keyhole,double flash) {
        for (int j=0;j<rows;j++) for (int i=0;i<p[2];i++) {
            int c=sheet[(p[1]+j)*SHEET+p[0]+i];
            if (c>>>24==0) continue;
            c&=0xffffff;
            if (keyhole>=0 && c==KEYHOLE) c=keyhole;
            rect(x+i,y+j,1,1,flash>0 ? mix(c,0xfff6dc,flash) : c);
        }
    }
    private void part(int[] p,int x,int y) { part(p,x,y,p[3],-1,0); }

    /** Up from below, down with a slam, a jolt for every lock, and away at the end. In small pixels. */
    private static int hop(double t) {
        if (t<4) return near(78*(1-ease(t/4))-9*ease(t/4));
        if (t<SLAM) return near(-9*(1-Math.pow((t-4)/(SLAM-4),2)));
        double y=jolt(t-SLAM), k=t-BOOM;
        for (int b : BREAK) y+=jolt(t-b);
        if (k>=0 && k<9) y-=6*Math.exp(-k/1.3)*Math.abs(Math.cos(k*1.25));
        if (t>OUT+5) y+=94*ease((t-OUT-5)/7);
        return near(y);
    }
    private static double jolt(double k) { return k>0 && k<6 ? -3*Math.exp(-k)*Math.abs(Math.cos(k*1.9)) : 0; }
    private static int sway(double t) {
        for (double p : STRAIN) {
            double k=t-p;
            if (k>=0 && k<2.5) return near(near(2*Math.sin(k*4.4)*(1-k/2.5))/2.0);
        }
        return 0;
    }
    /** How far the lid is up, in big pixels. */
    private static int lift(double t) {
        if (t>=OUT) return near(Math.max(0,12*(1-(t-OUT)/2.4)));
        if (t>=BOOM) return near(12*spring((t-BOOM)/4.2,2));
        for (int n=0;n<STRAIN.length;n++) {
            double k=t-STRAIN[n];
            if (k>=0 && k<2) return Math.max(2,near((2.2+n*.4)*(1-k/2.6)));
        }
        return 0;
    }

    /** Draws the moment t into out. */
    void draw(double t) {
        Arrays.fill(out,0);
        if (t<0 || t>=END) return;
        double b=t-BOOM;
        int y=FLOOR+near(hop(t)/2.0), sx=sway(t), top=y-BH, x0=CX-BW/2+sx, gap=lift(t);
        boolean open=b>=0 && t<OUT;
        if (b>=0 && t<OUT+3) {
            beams(top-1,spring(b/5,1.9)*(1-ease((b-58)/18)),b);
            int f=(int)(b*.9), by=Math.max(0,top-43);
            if (f<10) for (int j=0;j<80;j++) for (int i=0;i<128;i++) {
                int c=burst[(f*80+j)*128+i];
                if (c>>>24!=0) rect(CX-64+i,by+j,1,1,c&0xffffff);
            }
        }
        if (gap>0) {
            for (int j=0;j<=gap;j++) {
                int k=b>=0 ? near(1+2*Math.min(1,(gap-j)/10.0)) : 1;
                rect(x0+k,top-gap+j,BW-2*k,1,INK);
            }
            if (b<0) rect(x0+2,top-gap+1,BW-4,gap-1,0xffe690); // Gold light through the crack.
            else {
                int rows=near(20*Math.min(1,Math.min(1,gap/12.0)*1.05));
                part(HEAP,x0,top-rows+1,rows,-1,0);
                if (open) coins(top-1,b,false);
                if (open && b>5) for (int n=0;n<GLINT.length;n++) {
                    double k=(b-5-n*3.1)%17;
                    if (k<0) k+=17;
                    if (k>=3) continue;
                    int s=(int)k==1 ? 1 : 0, gx=x0+GLINT[n][0], gy=top+GLINT[n][1];
                    rect(gx-s,gy,2*s+1,1,0xffffff);
                    rect(gx,gy-s,1,2*s+1,0xffffff);
                }
            }
        }
        int lid=top-gap-LH+1, broken=0;
        double since=99;
        for (int k : BREAK) if (t>=k) { broken++; since=Math.min(since,t-k); }
        part(BASE,x0,top);
        part(LID,x0-1,lid);
        part(SKULL,CX-5+sx,lid+2);
        if (t>=SLAM) for (int eye : new int[]{-3,2}) rect(CX+sx+eye,lid+5,1,1,since<2 ? CREAM : EYES[broken]);
        for (int x : LOCK) { // The tabs the locks hang from.
            rect(CX+x+sx-3,top-gap-2,6,5,INK);
            rect(CX+x+sx-2,top-gap-2,4,4,IRON);
            rect(CX+x+sx-2,top-gap-2,1,4,IRON_LIGHT);
        }
        if (b>1.2) {
            word("ADVANCED",W/2-36+2*sx,2*top+13,b-1.2);
            word("ARMAMENT",W/2-36+2*sx,2*top+25,b-3);
        }
        for (int i=0;i<4;i++) lock(i,t,CX+LOCK[i]+sx,top-3);
        if (open) coins(top-1,b,true);
        dust(t-SLAM);
        if (b>11) plaque(2*y-3+near(-7*(1-spring((b-11)/4,1.9))));
    }

    private void lock(int i,double t,int x,int y) {
        double k=t-BREAK[i], a=t-FIX[i];
        if (a<0) { // Still a quarter of the bar, on its way up.
            double u=ease((a+4)/4), from=CX-26+i*13+6, qx=from+(x-from)*u, qy=104.5+(FLOOR-BH+3-104.5)*u-5*Math.sin(Math.PI*u);
            int w=near(12-9*u), h=near(1+u), left=(int)(qx-w/2.0);
            rect(left-1,(int)qy-1,w+2,h+2,INK);
            rect(left,(int)qy,w,h,0xd8263c);
            return;
        }
        boolean last=i==3;
        if (k>=0) {
            sparks(i,x,y+7,k);
            if (k<2.6) y-=near(1.6*Math.sin(Math.min(1,k/2.2)*Math.PI));
            else if (last) { // Hangs open for a breath, then the lid throws it.
                double b=t-BOOM;
                if (b>0) { x+=near(4.2*b); y+=near(-4.5*b+.38*b*b); }
            } else {
                double z=k-2;
                y+=near(.48*z*z);
                x+=near((i==1 ? 1 : -1)*.45*z);
            }
            if (y>135+2 || x>240+6) return;
        }
        double heat=k<0 ? Math.max(0,1+k/(last ? 17 : 7)) : 0, hot=k<0 ? heat*heat : k<2 ? 1.5 : 0;
        if (k<0 && heat>.5) x+=near((.7+(last ? .5 : 0))*heat*Math.sin(t*5.3+i));
        double flash=a<2 ? Math.max(0,1-a/2) : k>=0 && k<1.6 ? 1-k/1.6 : 0;
        int[] p=k>=0 ? FREE : SHUT;
        part(p,x-4,k>=0 ? y-1 : y,p[3],hot>1.2 ? CREAM : mix(KEYHOLE,0xff6a5c,Math.min(1,hot)),flash);
    }

    private void beams(int y,double grow,double t) {
        if (grow<=.03) return;
        double reach=56*grow, turn=(int)(t/2)*.028;
        for (int yy=Math.floorDiv((int)(y-reach),2)*2;yy<y;yy+=2)
            for (int xx=Math.floorDiv((int)(CX-reach*1.35),2)*2;xx<(int)(CX+reach*1.35);xx+=2) {
                double dx=(xx+1-CX)/1.35, dy=yy+1-y, r=Math.hypot(dx,dy), a=Math.atan2(-dy,dx), ray=(a+turn)/Math.PI*7;
                if (r<=reach && Math.abs(dx)<=31+r*.55 && a>.28 && a<Math.PI-.28 && ray-Math.floor(ray)<.5)
                    rect(xx,yy,2,2,0xffdc6e,r/reach<.55 ? 160 : 90);
            }
    }
    /** Coins and gems rise out of the chest. Those that come down over it fall back in, the others past it. */
    private void coins(int y,double t,boolean front) {
        for (double[] c : COINS) {
            double a=t-c[0], px=(c[1]+c[2]*a)/2, py=y+(c[3]*a+.31*a*a)/2;
            if (a<0) continue;
            boolean falls=c[3]+.62*a>0, inside=Math.abs(px)<BW/2+2;
            if (falls && inside && py>y-1 || (falls && !inside)!=front || py>135+3) continue;
            int x=near(CX+px), yy=near(py);
            if (c[6]<2) {
                rect(x-1,yy-1,4,4,INK);
                rect(x,yy,2,2,c[6]==0 ? 0x33ebcb : 0xe0343a);
                continue;
            }
            int[] p=COIN[(int)(c[5]+a*c[4])%4];
            int left=x-p[2]/2;
            if (left>=0 && left<234 && yy>=2 && yy<132) part(p,left,yy-2);
        }
    }
    private void sparks(int lock,int x,int y,double k) {
        if (k>=6) return;
        for (int n=0;n<9;n++) {
            double[] s=SPARKS[lock][n];
            if (s[2]<1.05-k/7) rect((int)(x+Math.cos(s[0])*(3+s[1]*k)),(int)(y+Math.sin(s[0])*(2+s[1]*k)+.2*k*k),1,1,SPARK[n%3]);
        }
    }
    private void dust(double k) {
        if (k<0 || k>=8) return;
        for (int n=0;n<DUST.length;n++) {
            double[] s=DUST[n];
            int z=k<4 ? 2 : 1, side=n%2==0 ? 1 : -1;
            if (s[2]<1.15-k/8) rect((int)(CX+side*(BW/2-3+s[0]*k*(1-k*.045))),(int)(FLOOR-1-s[1]*k+.07*k*k)-z+1,z,z,WOOD[1+n%2]);
        }
    }

    /** Letters drop in from left to right, cream first, then gold. A shine crosses them now and then. */
    private void word(String text,int x,int y,double t) {
        double shine=(t-10)%34;
        shine=(shine<0 ? shine+34 : shine)*5-20;
        for (int n=0;n<text.length();n++) {
            double a=t-n*.45;
            if (a<0) continue;
            int[] rows=glyph(text.charAt(n));
            int left=x+n*9, up=y-near(5*(1-spring(a/3.2,2.6)));
            for (int j=0;j<10;j++) for (int i=0;i<8;i++) if ((rows[j]>>(7-i)&1)!=0)
                for (int[] e : EDGE) dot(left+i+e[0],up+j+e[1],0x18060c);
            for (int j=0;j<10;j++) for (int i=0;i<8;i++) if ((rows[j]>>(7-i)&1)!=0) {
                double k=left+i-x+j*.6-shine;
                dot(left+i,up+j,a<2.2 ? 0xfffae4 : k>=0 && k<7 ? 0xfffcec : GOLD[j]);
            }
        }
    }
    private static final int[][] EDGE={{-1,0},{1,0},{0,-1},{0,1},{1,1},{0,2},{1,2}};
    private static final int[] GOLD={0xfff6ce,0xffeea0,0xffde68,0xffcf4a,0xfaba30,0xeea624,0xdc921c,0xc67c14,0xb06810,0x96540c};
    private static int[] glyph(char c) {
        return switch (c) {
            case 'A' -> new int[]{0x3c,0x7e,0xe7,0xc3,0xc3,0xff,0xff,0xc3,0xc3,0xc3};
            case 'C' -> new int[]{0x3e,0x7f,0xe3,0xc0,0xc0,0xc0,0xc0,0xe3,0x7f,0x3e};
            case 'D' -> new int[]{0xfc,0xfe,0xc7,0xc3,0xc3,0xc3,0xc3,0xc7,0xfe,0xfc};
            case 'E' -> new int[]{0xff,0xff,0xc0,0xc0,0xfc,0xfc,0xc0,0xc0,0xff,0xff};
            case 'M' -> new int[]{0xc3,0xe7,0xff,0xff,0xdb,0xdb,0xc3,0xc3,0xc3,0xc3};
            case 'N' -> new int[]{0xc3,0xe3,0xf3,0xfb,0xff,0xdf,0xcf,0xc7,0xc3,0xc3};
            case 'R' -> new int[]{0xfe,0xff,0xc3,0xc3,0xff,0xfe,0xdc,0xce,0xc7,0xc3};
            case 'T' -> new int[]{0xff,0xff,0x18,0x18,0x18,0x18,0x18,0x18,0x18,0x18};
            case 'V' -> new int[]{0xc3,0xc3,0xc3,0xc3,0xc3,0xe7,0x66,0x7e,0x3c,0x18};
            default -> new int[10];
        };
    }
    /** The small plate under the chest, like those under the HUD icons. */
    private void plaque(int y) {
        int w=39, x=W/2-w/2;
        fill(x+1,y,w-2,11,0xaf8d2d);
        fill(x,y+1,w,9,0xaf8d2d);
        fill(x+1,y,w-2,1,0xbc982d);
        fill(x+1,y+10,w-2,1,0xa47a00);
        fill(x+1,y+1,w-2,9,0x3a0409);
        fill(x+2,y+2,w-4,7,0x4c050c);
        int[] text={055557,075555,044447,075557,074447,055655,074647,065556}; // UNLOCKED
        for (int n=0;n<text.length;n++) for (int k=0;k<15;k++)
            if ((text[n]>>(14-k)&1)!=0) dot(x+4+n*4+k%3,y+3+k/3,0xffe096);
    }

    /** Start, place, drift, speed, spin, first face, and kind: 0 a blue gem, 1 a red one, anything else a coin. */
    private static final double[][] COINS={
            {.5173,41.12056,1.60469,-10.0273,.6412,0,11},{.00246,35.33096,1.96878,-10.62474,.6502,3,10},
            {.82247,11.60884,.42144,-6.75239,.50026,2,9},{.82875,20.04237,.14866,-6.79613,.79819,2,12},
            {.58849,25.17241,.43134,-9.47923,.77885,3,10},{.87842,-35.82088,-2.9923,-9.72396,.5136,1,8},
            {.12906,38.30951,3.54259,-7.37399,.80799,0,11},{.68795,31.74085,.50891,-8.46658,.55069,1,6},
            {.38423,-37.46921,-.8591,-6.83363,.7672,3,0},{.45936,-39.14975,-1.74138,-9.21244,.7178,3,6},
            {.56835,-23.90327,-.07148,-7.67853,.50251,3,9},{.20624,34.61245,1.02203,-7.22661,.60842,0,3},
            {.04223,-41.84349,-2.99444,-8.01765,.57061,0,0},{.14631,-36.4222,-2.48495,-6.83703,.89178,1,2},
            {.54746,35.74341,3.31875,-6.57763,.89674,0,5},{.69911,15.67478,.04403,-10.03461,.74754,2,7},
            {.82118,20.09143,1.57419,-9.75634,.70474,1,9},{2,44.16805,2.39005,-5.73703,.66616,0,12},
            {3.12,11.77696,.58065,-5.8,.90609,0,8},{4.24,10.5087,2.05492,-5.86998,.51439,1,9},
            {5.36,49.07909,1.45721,-6.97299,.91393,1,0},{6.48,-23.54407,-1.5862,-5.73781,.61357,2,1},
            {7.6,15.42608,.71027,-7.4749,.96575,1,4},{8.72,-29.83583,-2.62059,-7.64131,.50761,0,10},
            {9.84,-5.1508,.9126,-7.66691,.70264,3,9},{10.96,39.98117,3.34816,-6.16442,.99036,0,2},
            {12.08,19.79834,1.07537,-7.79723,.8974,1,10},{13.2,-40.80314,-1.88741,-8.96581,.93717,1,9},
            {14.32,25.02756,.57763,-8.37763,.61839,3,6},{15.44,-2.27061,-.13527,-5.33497,.96662,0,11},
            {16.56,45.54067,1.86259,-6.3746,.60698,2,4},{17.68,-7.49571,.35821,-7.57271,.97587,2,1},
            {18.8,44.45036,1.01984,-7.29883,.62951,1,9},{19.92,-32.66406,-1.98308,-5.52376,.56531,0,0},
            {21.04,41.13719,1.10265,-5.33487,.99977,0,10},{22.16,-18.47716,.47356,-6.66754,.72088,1,11},
            {23.28,35.49638,3.21554,-5.65318,.88291,3,6},{24.4,-13.90418,.0469,-6.09041,.52448,0,9},
            {25.52,-38.02604,-2.99306,-6.58094,.92203,0,11},{26.64,-41.63714,-1.87343,-6.79153,.61367,0,1},
            {27.76,-44.83282,-3.59033,-6.51585,.7444,2,8},{28.88,-47.89059,-2.02039,-6.96559,.6208,2,12},
            {30,18.69277,-.43719,-5.33439,.68923,2,11},{31.12,34.98483,2.16615,-7.92123,.65719,2,5},
            {32.24,-12.74601,.20056,-7.37574,.96513,3,4},{33.36,2.7938,.34429,-6.90787,.65894,0,7},
            {34.48,-24.6644,-.95877,-7.5085,.74743,2,4},{35.6,-18.52957,.04504,-5.02891,.59275,1,7},
            {36.72,-36.01818,-1.70125,-7.70752,.97016,0,7},{37.84,-47.81932,-3.80151,-6.82818,.94139,2,0},
            {38.96,-40.82507,-1.23732,-8.73248,.72731,1,4},{40.08,-39.93366,-3.23713,-6.53509,.52609,3,9}
    };
    /** Angle, speed and how soon it dies, for each lock. */
    private static final double[][][] SPARKS={
            {{-2.32149,1.49911,.32318},{-.94594,2.10715,.39825},{-2.02539,1.21693,.17037},{-2.99057,2.30784,.87444},{-2.1838,2.78793,.13154},{-1.56955,1.65859,.22058},{-1.56293,2.2177,.63568},{-3.15253,2.13029,.83919},{-2.3511,2.78069,.54719}},
            {{-.34758,1.49016,.87733},{-1.57249,2.74388,.00355},{.02631,2.20711,.3043},{-2.17049,1.42518,.487},{-.13428,1.92479,.475},{-.12941,2.26794,.08183},{-3.35086,2.35205,.71182},{-3.30543,1.94561,.36739},{-1.19673,2.3595,.19199}},
            {{-3.3285,1.98257,.84609},{-1.9048,2.21026,.29094},{-1.40944,1.56509,.24028},{.1387,2.2333,.01786},{.29955,2.37631,.72194},{-1.90822,1.52605,.9621},{-2.60952,1.27645,.88385},{-.1038,2.74045,.61117},{.26068,1.84494,.15692}},
            {{-1.36744,1.834,.04813},{-1.47401,1.44486,.50001},{-2.49033,2.06895,.54827},{-2.60455,1.34279,.45187},{-.54016,2.29138,.86214},{-1.7448,2.1111,.00527},{-.15887,2.12461,.94523},{-.09379,2.29101,.89035},{-2.72642,2.4841,.02341}}
    };
    private static final double[][] DUST={
            {2.21176,.76652,.2909},{2.12382,.91436,.89629},{1.27629,.36579,.05147},{1.96978,.2239,.45683},
            {2.42812,.42279,.67625},{2.2999,.21919,.55885},{1.57036,.53208,.28353},{2.5249,.55236,.15687},
            {2.19823,.82425,.30636},{1.48831,.51038,.93638},{3.14719,.73791,.90283},{2.86065,.5024,.09222},
            {2.4375,.64627,.36156},{1.49512,.52522,.46894}
    };
}
