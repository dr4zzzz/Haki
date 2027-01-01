package io.github.dr4zzzz.haki;

import static org.lwjgl.opengl.GL32C.*;
import org.lwjgl.system.MemoryStack;
import org.slf4j.LoggerFactory;

/** Render-thread pass on the finished world colour buffer, before the HUD. */
final class InkFrame {
    private static final String VERT = """
        #version 150
        void main() {
            vec2 p = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0);
            gl_Position = vec4(p,0.0,1.0);
        }
        """;
    private static final String FRAG = """
        #version 150
        uniform sampler2D scene;
        uniform sampler2D depth;
        uniform ivec2 origin;
        uniform float age;
        uniform vec2 contact;
        uniform vec2 light;
        uniform float reach;
        uniform float beat;
        uniform float seed;
        // The punch: two bodies in one drawing. This is the puncher alone.
        uniform float duel;
        uniform sampler2D mine;
        uniform sampler2D mineDepth;
        out vec4 colour;
        float solid(ivec2 p) {
            return step(0.1,texelFetch(scene,clamp(p,ivec2(0),textureSize(scene,0)-1),0).a);
        }
        // Distance in blocks; empty pixels are far behind everything.
        float away(ivec2 p) {
            p=clamp(p,ivec2(0),textureSize(scene,0)-1);
            if(texelFetch(scene,p,0).a<.1) return 1e4;
            return min(1e4,.05/max(1e-6,1.0-texelFetch(depth,p,0).r));
        }
        float hash(float n) { return fract(sin(n*127.1+3.7)*43758.5453); }
        float noise(float x) {
            float i=floor(x),f=x-i;
            return mix(hash(i),hash(i+1.0),f*f*(3.0-2.0*f));
        }
        float grain(vec2 q) {
            vec2 i=floor(q),f=q-i;
            f=f*f*(3.0-2.0*f);
            float n=i.x+i.y*57.0;
            return mix(mix(hash(n),hash(n+1.0),f.x),mix(hash(n+57.0),hash(n+58.0),f.x),f.y);
        }
        // Bristle profile across a stroke: broad clumps split by a few hairs.
        float bristle(float x) {
            return .62*noise(x*8.0+seed*40.0)+.28*noise(x*27.0+seed*9.0)+.10*noise(x*80.0);
        }
        // Pixels to the nearest part of the body, up to a limit.
        float gap(ivec2 p,float limit) {
            // A few wide rings first. Most of the screen is empty and stops here; elsewhere a hit
            // shortens every search below. The rings are closer together than an arm is wide.
            float best=0.0;
            for(int r=1;r<=3 && best==0.0;r++) for(int i=0;i<20;i++) {
                float a=(float(i)+.5*float(r))*.3141593;
                if(solid(p+ivec2(round(vec2(cos(a),sin(a))*limit*float(r)/3.0)))>.5) { best=limit*float(r)/3.0; break; }
            }
            if(best==0.0) return limit;
            for(int i=0;i<36;i++) {
                float a=float(i)*.1745329;
                vec2 o=vec2(cos(a),sin(a));
                for(float k=limit/14.0;k-limit/14.0<best;k+=limit/14.0)
                    if(solid(p+ivec2(round(o*k)))>.5) {
                        // Close in on the real edge, or the ring comes out stepped.
                        float lo=k-limit/14.0,hi=k;
                        for(int j=0;j<4;j++) {
                            float m=(lo+hi)*.5;
                            if(solid(p+ivec2(round(o*m)))>.5) hi=m; else lo=m;
                        }
                        best=min(best,hi);
                        break;
                    }
            }
            return best;
        }
        // Brush noise that joins up with itself all the way round the fist. u runs 0..1 once round.
        float ring(float u,float n,float s) {
            float x=u*n,i=floor(x),f=x-i;
            f=f*f*(3.0-2.0*f);
            return mix(hash(mod(i,n)+s*311.0),hash(mod(i+1.0,n)+s*311.0),f);
        }
        float brush(float u,float from) {
            float s=floor(from*40.0);
            return .62*ring(u,25.0,s)+.28*ring(u,84.0,s+7.0)+.10*ring(u,249.0,s+13.0);
        }
        float fan(float u,float n,float y) {
            vec2 q=vec2(u*n,y),i=floor(q),f=q-i;
            f=f*f*(3.0-2.0*f);
            float a=mod(i.x,n)+i.y*257.0,b=mod(i.x+1.0,n)+i.y*257.0;
            return mix(mix(hash(a),hash(b),f.x),mix(hash(a+257.0),hash(b+257.0),f.x),f.y);
        }
        bool puncher(ivec2 p) {
            p=clamp(p,ivec2(0),textureSize(mine,0)-1);
            return texelFetch(mine,p,0).a>.1 && texelFetch(mineDepth,p,0).r<=texelFetch(depth,p,0).r+2e-6;
        }
        // One body black, the other white, both lit out of the fist. The second drawing swaps them.
        float both(ivec2 p,vec2 hit,float pen,float size,float h,bool burnt) {
            float l=length(hit)+1e-6,u=fract(atan(hit.y,hit.x)/6.2831853+1.0);
            if(solid(p)<.5) {
                if(l>2.4) return 0.0;
                float limit=size*h*.46,d=gap(p,limit),e=step(d,pen*(.75+.85*ring(u,19.0,floor(seed*21.0))));
                if(burnt && d<pen*.35) e=0.0;
                float turn=grain(hit*1.5+seed*50.0);
                float wave=size*h*(.15+.16*beat+.11*(grain(hit*2.3+seed*23.0)-.5));
                float thick=size*h*.075*smoothstep(.42,.80,turn)*(1.0-.35*beat);
                float dry=grain(vec2(d/(size*h)*64.0,turn*9.0)+seed*13.0);
                if(d<limit && abs(d-wave)<thick && dry>.20+.25*beat) e=1.0;
                return e;
            }
            bool me=puncher(p),white=me==burnt,fold=false,seam=false,rim=false,lit=false,dark=false;
            float here=away(p),line=max(1.0,pen*.75);
            for(int i=0;i<12;i++) {
                float a=float(i)*.5235988;
                vec2 o=vec2(cos(a),sin(a));
                ivec2 q=ivec2(round(line*o));
                float drop=here-away(p+q);
                if(drop>.09 && away(p-q)-here<.5*drop) fold=true;
                if(!me && (puncher(p+ivec2(round(pen*o))) || puncher(p+ivec2(round(pen*.5*o))))) seam=true;
                if(me && !puncher(p+ivec2(round(max(1.0,pen*.5)*o)))) rim=true;
            }
            vec2 dir=-hit/l;
            float b=brush(u,seed),c=brush(u,seed+.5);
            float bite=size*h*(.03+.42*b*b),shade=size*h*(.015+.30*c*c);
            for(int k=1;k<=16;k++) {
                float s=float(k)/16.0;
                if(away(p+ivec2(round(dir*bite*s)))>here+.09) lit=true;
                if(away(p-ivec2(round(dir*shade*s)))>here+.09) dark=true;
            }
            float stroke=fan(u,85.0,l*2.4+seed*29.0),split=fan(u,249.0,l*3.1+seed*17.0);
            bool core=l<.13+.10*(brush(u,seed+.25)-.3);
            bool on;
            if(white) on=(!(dark || fold || (stroke>=.81 && split>=.35)) || core) && !seam;
            else {
                on=(lit || fold || (stroke>=.79 && split>=.35 && !dark)) && !core;
                if(!burnt && rim) on=true;
            }
            return on ? 1.0 : 0.0;
        }
        void main() {
            ivec2 p=ivec2(gl_FragCoord.xy)-origin;
            // A negative age is a single pressure front during expansion.
            if (age < -3.0) {
                vec2 uv=vec2(p)/vec2(textureSize(scene,0))-.5;
                float shade=clamp(-age-4.0,0.0,1.0)*(.26+.6*dot(uv,uv));
                colour=vec4(texelFetch(scene,p,0).rgb*(1.0-shade),1.0);
                return;
            }
            if (age < 0.0) {
                ivec2 size=textureSize(scene,0);
                vec2 v=vec2(p)-vec2(size)*0.5;
                float t=clamp(-age-1.0,0.0,1.0);
                float d=length(v)/float(size.y);
                float band=1.0-smoothstep(0.0,0.085,abs(d-t*1.1));
                ivec2 shift=ivec2(v/max(1.0,length(v))*band*sin(t*3.14159)*float(size.y)*0.009);
                colour=texelFetch(scene,clamp(p-shift,ivec2(0),size-1),0);
                return;
            }
            float h=float(textureSize(scene,0).y);
            int r=clamp(int(h)/540,1,5);
            float center=solid(p), edge=0.0;
            if(age>.5) {
                for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++)
                    edge=max(edge,abs(solid(p+r*ivec2(i,j))-center));
                colour=vec4(vec3(edge),1.0);
                return;
            }
            // Stroke weight follows the target's size on screen.
            float pen=clamp(reach*h*.030,1.3*float(r),5.0*float(r));
            float size=clamp(reach,.03,.5);
            vec2 hit=(vec2(p)-contact*vec2(textureSize(scene,0)))/(size*h);
            // Two drawings, as in animation: a dark body with torn light, then the
            // same body burnt out to white. The background is black in both.
            bool burnt=beat>=.5;
            if(duel>.5) { colour=vec4(vec3(both(p,hit,pen,size,h,burnt)),1.0); return; }
            if(center<.5) {
                // Beyond this nothing is drawn, so most of the screen stops here.
                if(length(hit)>3.2) { colour=vec4(0.0,0.0,0.0,1.0); return; }
                float limit=size*h*.46, d=gap(p,limit);
                // Unbroken brush contour, so the dark side never loses its silhouette.
                float weight=pen*(.75+.85*noise(atan(hit.y,hit.x)*3.0+seed*21.0+20.0));
                edge=step(d,weight);
                if(burnt && d<pen*.35) edge=0.0;
                // The blow pushes a broken brush ring off the outline. It follows the
                // body, opens as the frame plays and points nowhere in particular.
                float turn=grain(hit*1.5+seed*50.0);
                float wave=size*h*(.15+.16*beat+.11*(grain(hit*2.3+seed*23.0)-.5));
                float thick=size*h*.075*smoothstep(.42,.80,turn)*(1.0-.35*beat);
                float dry=grain(vec2(d/(size*h)*64.0,turn*9.0)+seed*13.0);
                if(d<limit && abs(d-wave)<thick && dry>.20+.25*beat) edge=1.0;
            } else {
                // Form comes from depth, never from the skin, so texture noise
                // cannot turn into loose white detail.
                float here=away(p),line=max(1.0,pen*.75),fold=0.0;
                for(int i=0;i<12;i++) {
                    float a=float(i)*.5235988;
                    ivec2 o=ivec2(round(line*vec2(cos(a),sin(a))));
                    float drop=here-away(p+o);
                    // Ignore an even slope: it falls away just as far on the other side.
                    if(drop>.09 && away(p-o)-here<.5*drop) fold=1.0;
                }
                // Torn light on one side of every limb and torn shadow on the other.
                // It falls from the side the blow came from.
                vec2 dir=normalize(light), side=vec2(-dir.y,dir.x);
                float x=dot(hit,side);
                float b=bristle(x*.55),c=bristle(x*.48+5.0);
                float bite=size*h*(.05+.78*b*b),shade=size*h*(.03+.62*c*c);
                float lit=0.0,dark=0.0;
                for(int k=1;k<=16;k++) {
                    float u=float(k)/16.0;
                    if(away(p+ivec2(round(dir*bite*u)))>here+.09) lit=1.0;
                    if(away(p-ivec2(round(dir*shade*u)))>here+.09) dark=1.0;
                }
                // Loose strokes in the middle of each plane, laid along the same light.
                float stroke=grain(vec2(x*15.0,dot(hit,dir)*2.4)+seed*29.0);
                float split=grain(vec2(x*44.0,dot(hit,dir)*3.1)+seed*17.0);
                if(burnt) edge=1.0-max(max(dark,fold),step(.74,stroke)*step(.35,split));
                else edge=max(max(lit,fold),step(.72,stroke)*step(.35,split)*(1.0-dark));
            }
            colour=vec4(vec3(edge),1.0);
        }
        """;
    private static int program, vao, copy, width, height, ageLoc, originLoc, contactLoc, lightLoc, depthLoc, reachLoc, beatLoc, seedLoc,
            duelLoc, mineLoc, mineDepthLoc, kept, shelf, keptWidth, keptHeight;
    private static boolean failed;

    private static int compile(int type,String source) {
        int id=glCreateShader(type);
        glShaderSource(id,source);
        glCompileShader(id);
        if (glGetShaderi(id,GL_COMPILE_STATUS)==GL_FALSE) {
            String log=glGetShaderInfoLog(id);
            glDeleteShader(id);
            throw new IllegalStateException(log);
        }
        return id;
    }

    private static void init() {
        int v=compile(GL_VERTEX_SHADER,VERT), f=0;
        try {
            f=compile(GL_FRAGMENT_SHADER,FRAG);
            program=glCreateProgram();
            glAttachShader(program,v);
            glAttachShader(program,f);
            glLinkProgram(program);
            if (glGetProgrami(program,GL_LINK_STATUS)==GL_FALSE)
                throw new IllegalStateException(glGetProgramInfoLog(program));
        } finally {
            glDeleteShader(v);
            if (f!=0) glDeleteShader(f);
        }
        contactLoc=glGetUniformLocation(program,"contact");
        lightLoc=glGetUniformLocation(program,"light");
        ageLoc=glGetUniformLocation(program,"age");
        depthLoc=glGetUniformLocation(program,"depth");
        reachLoc=glGetUniformLocation(program,"reach");
        beatLoc=glGetUniformLocation(program,"beat");
        seedLoc=glGetUniformLocation(program,"seed");
        duelLoc=glGetUniformLocation(program,"duel");
        mineLoc=glGetUniformLocation(program,"mine");
        mineDepthLoc=glGetUniformLocation(program,"mineDepth");
        originLoc=glGetUniformLocation(program,"origin");
        vao=glGenVertexArrays();
        copy=glGenTextures();
    }

    static void shade(float amount){drawPass(-4-amount,null);}
    static void render(float age) { drawPass(age,null); }
    /**
     * Isolated victim colour and depth. The contact is in texture space, reach is the
     * half extent in screen heights and beat runs 0..1 over the frame.
     */
    record Cutout(int colour,int depth,float x,float y,float reach,float beat,float seed,boolean above,int mine,int mineDepth) {}
    static boolean outline(Cutout cut) { return drawPass(ImpactOptions.detail?0:1,cut); }

    /** The punch: both bodies, and the puncher alone. The finished drawing is kept for hold(). */
    static boolean duel(Cutout cut) {
        if (!drawPass(0,cut)) return false;
        int[] view=new int[4];
        glGetIntegerv(GL_VIEWPORT,view);
        int tex=glGetInteger(GL_TEXTURE_BINDING_2D), read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        if (kept==0) { kept=glGenTextures(); shelf=glGenFramebuffers(); }
        glBindFramebuffer(GL_READ_FRAMEBUFFER,glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
        glBindTexture(GL_TEXTURE_2D,kept);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        glCopyTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,view[0],view[1],view[2],view[3],0);
        glBindFramebuffer(GL_READ_FRAMEBUFFER,shelf);
        glFramebufferTexture2D(GL_READ_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,kept,0);
        keptWidth=view[2];
        keptHeight=view[3];
        glBindTexture(GL_TEXTURE_2D,tex);
        glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
        return true;
    }
    /** Shows the last duel drawing again. A plain copy: the shader is far too heavy to run every frame. */
    static boolean hold() {
        if (kept==0) return false;
        int[] view=new int[4];
        glGetIntegerv(GL_VIEWPORT,view);
        int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        glBindFramebuffer(GL_READ_FRAMEBUFFER,shelf);
        glBlitFramebuffer(0,0,keptWidth,keptHeight,view[0],view[1],view[0]+view[2],view[1]+view[3],GL_COLOR_BUFFER_BIT,GL_NEAREST);
        glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
        return true;
    }

    private static boolean drawPass(float age,Cutout cut) {
        if (failed) return false;
        if (program==0) {
            try { init(); }
            catch (RuntimeException ex) {
                failed=true;
                close();
                LoggerFactory.getLogger("Haki").error("Disabling ROOM ink frames",ex);
                return false;
            }
        }
        try (var stack=MemoryStack.stackPush()) {
            var view=stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT,view);
            int x=view.get(0), y=view.get(1), w=view.get(2), h=view.get(3);
            if (w<=0 || h<=0 || glGetInteger(GL_SAMPLES)>1) return false;
            int oldProgram=glGetInteger(GL_CURRENT_PROGRAM), oldVao=glGetInteger(GL_VERTEX_ARRAY_BINDING);
            int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
            int active=glGetInteger(GL_ACTIVE_TEXTURE);
            boolean depth=glIsEnabled(GL_DEPTH_TEST), blend=glIsEnabled(GL_BLEND), cull=glIsEnabled(GL_CULL_FACE);
            glActiveTexture(GL_TEXTURE0);
            int tex=glGetInteger(GL_TEXTURE_BINDING_2D), second=0, third=0, fourth=0;
            boolean pair=cut!=null && cut.mine!=0;
            if (cut!=null) {
                glActiveTexture(GL_TEXTURE1);
                second=glGetInteger(GL_TEXTURE_BINDING_2D);
                glBindTexture(GL_TEXTURE_2D,cut.depth);
                if (pair) {
                    glActiveTexture(GL_TEXTURE2);
                    third=glGetInteger(GL_TEXTURE_BINDING_2D);
                    glBindTexture(GL_TEXTURE_2D,cut.mine);
                    glActiveTexture(GL_TEXTURE3);
                    fourth=glGetInteger(GL_TEXTURE_BINDING_2D);
                    glBindTexture(GL_TEXTURE_2D,cut.mineDepth);
                }
                glActiveTexture(GL_TEXTURE0);
            }
            try {
                if (cut!=null) glBindTexture(GL_TEXTURE_2D,cut.colour);
                else {
                glBindFramebuffer(GL_READ_FRAMEBUFFER,draw);
                glBindTexture(GL_TEXTURE_2D,copy);
                if (w!=width || h!=height) {
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
                    glCopyTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,x,y,w,h,0);
                    width=w; height=h;
                } else glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,x,y,w,h);
                }
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_BLEND);
                glDisable(GL_CULL_FACE);
                glUseProgram(program);
                glUniform2i(originLoc,x,y);
                glUniform1f(ageLoc,age);
                glUniform1i(depthLoc,1);
                glUniform1i(mineLoc,2);
                glUniform1i(mineDepthLoc,3);
                glUniform1f(duelLoc,pair ? 1 : 0);
                if (cut!=null) {
                    glUniform2f(contactLoc,cut.x,cut.y);
                    // A blow from above lights the body from above.
                    glUniform2f(lightLoc,cut.above?0:-.64f,cut.above?1:.77f);
                    glUniform1f(reachLoc,cut.reach);
                    glUniform1f(beatLoc,cut.beat);
                    glUniform1f(seedLoc,cut.seed);
                }
                glBindVertexArray(vao);
                glDrawArrays(GL_TRIANGLES,0,3);
                return true;
            } finally {
                glBindVertexArray(oldVao);
                glUseProgram(oldProgram);
                if (depth) glEnable(GL_DEPTH_TEST);
                if (blend) glEnable(GL_BLEND);
                if (cull) glEnable(GL_CULL_FACE);
                if (cut!=null) {
                    glActiveTexture(GL_TEXTURE1);
                    glBindTexture(GL_TEXTURE_2D,second);
                    if (pair) {
                        glActiveTexture(GL_TEXTURE2);
                        glBindTexture(GL_TEXTURE_2D,third);
                        glActiveTexture(GL_TEXTURE3);
                        glBindTexture(GL_TEXTURE_2D,fourth);
                    }
                    glActiveTexture(GL_TEXTURE0);
                }
                glBindTexture(GL_TEXTURE_2D,tex);
                glActiveTexture(active);
                glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
            }
        }
    }

    static void close() {
        if (copy!=0) glDeleteTextures(copy);
        if (kept!=0) { glDeleteTextures(kept); glDeleteFramebuffers(shelf); }
        if (vao!=0) glDeleteVertexArrays(vao);
        if (program!=0) glDeleteProgram(program);
        copy=kept=vao=program=width=height=0;
    }
}
