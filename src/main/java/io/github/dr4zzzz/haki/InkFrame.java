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
        out vec4 colour;
        float tone(ivec2 p) {
            vec3 rgb=texelFetch(scene,clamp(p,ivec2(0),textureSize(scene,0)-1),0).rgb;
            // Keep the red bolt rim legible even in the dark interior.
            return max(dot(rgb,vec3(0.30,0.59,0.11)),0.69*rgb.r);
        }
        void main() {
            ivec2 p=ivec2(gl_FragCoord.xy)-origin;
            // A negative age is a single pressure front during expansion.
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
            int stride=max(1,textureSize(scene,0).y/640);
            ivec2 dx=ivec2(stride,0), dy=ivec2(0,stride);
            float c=tone(p);
            float a=tone(p+dx), b=tone(p-dx), d=tone(p+dy), e=tone(p-dy);
            float hi=max(max(a,b),max(d,e)), lo=min(min(a,b),min(d,e));
            float mean=0.25*(tone(p+5*dx)+tone(p-5*dx)+tone(p+5*dy)+tone(p-5*dy));
            float cut=mix(0.19,0.29,smoothstep(0.75,1.7,age));
            float value=c+0.53*(c-mean);
            float paper=smoothstep(cut-0.026,cut+0.026,value);
            // Trace real scene contours on their dark side. Lift the illuminated side
            // of shadow edges so the mob silhouette survives under low light.
            paper=max(paper,smoothstep(0.075,0.16,c-lo));
            paper*=1.0-smoothstep(0.085,0.22,hi-c);
            colour=vec4(vec3(step(0.5,paper)),1.0);
        }
        """;
    private static int program, vao, copy, width, height, ageLoc, originLoc;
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
        ageLoc=glGetUniformLocation(program,"age");
        originLoc=glGetUniformLocation(program,"origin");
        vao=glGenVertexArrays();
        copy=glGenTextures();
    }

    static void render(float age) {
        if (failed) return;
        if (program==0) {
            try { init(); }
            catch (RuntimeException ex) {
                failed=true;
                close();
                LoggerFactory.getLogger("Haki").error("Disabling ROOM ink frames",ex);
                return;
            }
        }
        try (var stack=MemoryStack.stackPush()) {
            var view=stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT,view);
            int x=view.get(0), y=view.get(1), w=view.get(2), h=view.get(3);
            if (w<=0 || h<=0 || glGetInteger(GL_SAMPLES)>1) return;
            int oldProgram=glGetInteger(GL_CURRENT_PROGRAM), oldVao=glGetInteger(GL_VERTEX_ARRAY_BINDING);
            int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
            int active=glGetInteger(GL_ACTIVE_TEXTURE);
            boolean depth=glIsEnabled(GL_DEPTH_TEST), blend=glIsEnabled(GL_BLEND), cull=glIsEnabled(GL_CULL_FACE);
            glActiveTexture(GL_TEXTURE0);
            int tex=glGetInteger(GL_TEXTURE_BINDING_2D);
            try {
                glBindFramebuffer(GL_READ_FRAMEBUFFER,draw);
                glBindTexture(GL_TEXTURE_2D,copy);
                if (w!=width || h!=height) {
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
                    glCopyTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,x,y,w,h,0);
                    width=w; height=h;
                } else glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,x,y,w,h);
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_BLEND);
                glDisable(GL_CULL_FACE);
                glUseProgram(program);
                glUniform2i(originLoc,x,y);
                glUniform1f(ageLoc,age);
                glBindVertexArray(vao);
                glDrawArrays(GL_TRIANGLES,0,3);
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
