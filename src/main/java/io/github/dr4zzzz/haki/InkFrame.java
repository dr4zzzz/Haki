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
        uniform ivec2 origin;
        uniform float age;
        uniform vec2 focus;
        out vec4 colour;
        float solid(ivec2 p) {
            return step(0.1,texelFetch(scene,clamp(p,ivec2(0),textureSize(scene,0)-1),0).a);
        }
        float valueAt(ivec2 q) {
            vec4 c=texelFetch(scene,clamp(q,ivec2(0),textureSize(scene,0)-1),0);
            return dot(c.rgb,vec3(.30,.55,.15));
        }
        // Require agreement along the line. Lone texels and alternating
        // speckles cannot create a contour on their own.
        float crease(ivec2 p,ivec2 across,ivec2 along) {
            float a=valueAt(p-along)-valueAt(p+across-along);
            float b=valueAt(p)-valueAt(p+across);
            float c=valueAt(p+along)-valueAt(p+across+along);
            return step(.16,abs(b))*step(.21,abs(a+2.0*b+c)*.25)*step(.012,a*c);
        }
        float accent(ivec2 p,int r) {
            vec2 v=vec2(p)-focus*vec2(textureSize(scene,0));
            float d=length(v);
            if(d<8.0*float(r)) return 0.0;
            float angle=atan(v.y,v.x);
            float sector=floor((angle+3.14159)*2.54648);
            float seed=fract(sector*.618034+.27);
            if(seed<.28) return 0.0;
            float ray=(sector+.19+.61*fract(seed*7.1))*.392699-3.14159;
            float offset=(angle-ray)*d/float(r);
            float span=14.0+seed*38.0;
            if(abs(offset)>2.2) return 0.0;
            vec2 dir=v/d;
            // Measure back to the actual outline along this ray, leaving
            // clear space between the mob and the tapered ink mark.
            for(int i=1;i<=28;i++) {
                float dist=float(2*i);
                if(dist>d/float(r) || dist>span) break;
                if(solid(p-ivec2(round(dir*dist*float(r))))>.5) {
                    float t=(dist-5.0)/(span-5.0);
                    float halfWidth=(.7+seed*1.35)*min(t*4.0,(1.0-t)*1.35);
                    return step(abs(offset),halfWidth);
                }
            }
            return 0.0;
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
            int r=clamp(textureSize(scene,0).y/540,1,5);
            float center=solid(p);
            float edge=0.0;
            for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++)
                edge=max(edge,abs(solid(p+r*ivec2(i,j))-center));
            if(age<.5 && edge<.5) {
                if(center<.5) edge=accent(p,r);
                else {
                    ivec2 x=ivec2(r,0),y=ivec2(0,r);
                    if(solid(p+x+y)*solid(p+x-y)*solid(p-x+y)*solid(p-x-y)>.5)
                        edge=max(crease(p,x,y),crease(p,y,x));
                }
            }
            colour=vec4(vec3(edge),1.0);
        }
        """;
    private static int program, vao, copy, width, height, ageLoc, originLoc, focusLoc;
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
        originLoc=glGetUniformLocation(program,"origin");
        vao=glGenVertexArrays();
        copy=glGenTextures();
    }

    static void shade(float amount){drawPass(-4-amount,0,0,0);}
    static void render(float age) { drawPass(age,0,0,0); }
    static boolean outline(int texture,float x,float y) { return drawPass(ImpactOptions.detail?0:1,texture,x,y); }

    private static boolean drawPass(float age,int maskTexture,float fx,float fy) {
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
            int tex=glGetInteger(GL_TEXTURE_BINDING_2D);
            try {
                if (maskTexture!=0) glBindTexture(GL_TEXTURE_2D,maskTexture);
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
                glUniform2f(focusLoc,fx,fy);
                glBindVertexArray(vao);
                glDrawArrays(GL_TRIANGLES,0,3);
                return true;
            } finally {
                glBindVertexArray(oldVao);
                glUseProgram(oldProgram);
                if (depth) glEnable(GL_DEPTH_TEST);
                if (blend) glEnable(GL_BLEND);
                if (cull) glEnable(GL_CULL_FACE);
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
