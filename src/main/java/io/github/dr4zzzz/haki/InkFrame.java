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
        uniform vec2 focus;
        uniform float reach;
        uniform float beat;
        uniform float seed;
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
        // Bristle profile across a stroke: broad clumps split by fine hairs.
        float bristle(float x) {
            return .55*noise(x*9.0+seed*40.0)+.30*noise(x*31.0+seed*9.0)+.15*noise(x*95.0);
        }
        // The body dragged along the blow. Each bristle runs out at its own length
        // and tears open towards its tail, like a dry brush.
        float smear(vec2 p,float h,vec2 dir) {
            vec2 q=p/h;
            float across=dot(q,vec2(-dir.y,dir.x)),along=dot(q,dir);
            float size=clamp(reach,.05,.5);
            float b=bristle(across*.34/size);
            float span=size*(.16+3.2*b*b*b+1.3*step(.80,noise(across*16.0/size+seed*70.0))*b)*(1.0+.35*beat);
            float stride=max(1.5,size*h*.022);
            for(int i=1;i<=64;i++) {
                float k=float(i)*stride;
                if(k>span*h) break;
                if(solid(ivec2(p-dir*k))>.5) {
                    float t=k/(span*h);
                    float tear=grain(vec2(across*70.0/size,along*5.0/size+seed*30.0));
                    return step(t*t*.95,tear+.12);
                }
            }
            return 0.0;
        }
        // Long radial brush strokes with torn sides, in uneven clusters.
        float lines(vec2 v,float h) {
            float d=length(v)/h, angle=atan(v.y,v.x)/6.2831853+.5, ink=0.0;
            for(int layer=0;layer<2;layer++) {
                float count=layer==0?26.0:71.0;
                float at=angle*count, id=floor(at), key=hash(id+float(layer)*91.0+seed*53.0);
                if(key<(layer==0?.36:.46)) continue;
                float inner=reach*1.4+.07+.34*hash(id+17.0+seed*31.0)+beat*.14;
                float t=d-inner;
                if(t<=0.0) continue;
                float side=(at-id-.5)/count*6.2831853*d;
                float wide=(layer==0?.030:.009)*(.3+.7*key)*min(t*2.1,1.0);
                // Hairs pull away from both sides of the stroke.
                float torn=grain(vec2(side*210.0+id*7.0,d*7.0+id));
                wide*=.45+.95*torn;
                ink=max(ink,clamp((wide-abs(side))*h+.5,0.0,1.0)*step(.6,wide*h));
            }
            return ink;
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
            ivec2 size=textureSize(scene,0);
            float h=float(size.y);
            int r=clamp(size.y/540,1,5);
            float center=solid(p), edge=0.0;
            if(age>.5) {
                for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++)
                    edge=max(edge,abs(solid(p+r*ivec2(i,j))-center));
                colour=vec4(vec3(edge),1.0);
                return;
            }
            vec2 v=vec2(p)-focus*vec2(size);
            // Stroke weight follows the target's size on screen.
            float pen=clamp(reach*h*.030,1.3*float(r),5.0*float(r));
            // The stroke leans a little and can run either way, but never changes mid-frame.
            float lean=(seed-.5)*.9;
            vec2 dir=normalize(vec2(fract(seed*7.0)<.5?-1.0:1.0,.28+lean*.5));
            // Two drawings, as in animation: a dark body with torn light, then the
            // same body burnt out to white. The background is black in both.
            bool burnt=beat>=.5;
            if(center<.5) {
                edge=max(smear(vec2(p),h,dir),lines(v,h));
                // Heavy contour on the far side so the whole body stays readable.
                for(int i=0;i<20 && edge<1.0;i++) {
                    float a=float(i)*.3141593;
                    vec2 o=vec2(cos(a),sin(a));
                    float weight=pen*(.95+.45*dot(o,dir));
                    for(int k=1;k<=3;k++)
                        if(solid(p+ivec2(round(o*weight*float(k)/3.0)))>.5) edge=1.0;
                }
                // Burnt out, the body is as white as its trail. Cut a black line
                // between them or the silhouette would dissolve.
                if(burnt) for(int i=0;i<20;i++) {
                    float a=float(i)*.3141593;
                    if(solid(p+ivec2(round(pen*.85*vec2(cos(a),sin(a)))))>.5) edge=0.0;
                }
            } else {
                // Form comes from depth, never from the skin, so texture noise
                // cannot turn into loose white detail.
                float here=away(p),line=max(1.0,pen*.8),fold=0.0;
                for(int i=0;i<12;i++) {
                    float a=float(i)*.5235988;
                    ivec2 o=ivec2(round(line*vec2(cos(a),sin(a))));
                    float drop=here-away(p+o);
                    // Ignore an even slope: it falls away just as far on the other side.
                    if(drop>.09 && away(p-o)-here<.5*drop) fold=1.0;
                }
                // Bristled light catches the leading side of every limb, away from the trail.
                float size=clamp(reach,.05,.5);
                float across=dot(vec2(p)/h,vec2(-dir.y,dir.x));
                float bite=size*h*(.035+.50*pow(bristle(across*.55/size),2.0));
                float lit=0.0;
                for(int k=1;k<=12;k++)
                    if(away(p-ivec2(round(dir*bite*float(k)/12.0)))>here+.09) lit=1.0;
                if(burnt) {
                    // Only torn shadow on the trailing side survives the flash.
                    float dark=0.0;
                    for(int k=1;k<=8;k++)
                        if(away(p+ivec2(round(dir*bite*.6*float(k)/8.0)))>here+.09) dark=1.0;
                    edge=1.0-max(dark,fold);
                } else edge=max(lit,fold);
            }
            colour=vec4(vec3(edge),1.0);
        }
        """;
    private static int program, vao, copy, width, height, ageLoc, originLoc, focusLoc, depthLoc, reachLoc, beatLoc, seedLoc;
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
        focusLoc=glGetUniformLocation(program,"focus");
        ageLoc=glGetUniformLocation(program,"age");
        depthLoc=glGetUniformLocation(program,"depth");
        reachLoc=glGetUniformLocation(program,"reach");
        beatLoc=glGetUniformLocation(program,"beat");
        seedLoc=glGetUniformLocation(program,"seed");
        originLoc=glGetUniformLocation(program,"origin");
        vao=glGenVertexArrays();
        copy=glGenTextures();
    }

    static void shade(float amount){drawPass(-4-amount,null);}
    static void render(float age) { drawPass(age,null); }
    /**
     * Isolated victim colour and depth. Focus is in texture space, reach is the
     * half extent in screen heights and beat runs 0..1 over the frame.
     */
    record Cutout(int colour,int depth,float x,float y,float reach,float beat,float seed) {}
    static boolean outline(Cutout cut) { return drawPass(ImpactOptions.detail?0:1,cut); }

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
            int tex=glGetInteger(GL_TEXTURE_BINDING_2D), second=0;
            if (cut!=null) {
                glActiveTexture(GL_TEXTURE1);
                second=glGetInteger(GL_TEXTURE_BINDING_2D);
                glBindTexture(GL_TEXTURE_2D,cut.depth);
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
                if (cut!=null) {
                    glUniform2f(focusLoc,cut.x,cut.y);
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
        if (vao!=0) glDeleteVertexArrays(vao);
        if (program!=0) glDeleteProgram(program);
        copy=vao=program=width=height=0;
    }
}
