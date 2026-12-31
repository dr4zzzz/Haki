package io.github.dr4zzzz.haki;

import java.util.Locale;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.*;
import net.minecraft.text.Text;

final class ColourOptions extends Screen {
    private final Screen parent;
    private final int[] rgb={HakiPalette.lightning,HakiPalette.slash};
    private final TextFieldWidget[] fields=new TextFieldWidget[2];
    private final Channel[][] channels=new Channel[2][3];
    private ButtonWidget done;
    private boolean syncing;
    ColourOptions(Screen parent){
        super(Text.literal("Haki colours"));
        this.parent=parent;
    }
    private int value(int i){return rgb[i]>=0?rgb[i]:(i==0?0xb2051c:0x89132b);}
    private String hex(int i){return String.format(Locale.ROOT,"#%06X",value(i));}
    private final class Channel extends SliderWidget {
        private final int group,shift;
        private final String name;
        Channel(int x,int y,int group,int channel){
            super(x,y,140,20,Text.empty(),0);
            this.group=group;
            shift=16-8*channel;
            name=new String[]{"Red","Green","Blue"}[channel];
            sync();
        }
        void sync(){
            value=((ColourOptions.this.value(group)>>>shift)&255)/255.0;
            updateMessage();
        }
        @Override protected void updateMessage(){
            setMessage(Text.literal(name+"  "+Math.round(value*255)));
        }
        @Override protected void applyValue(){
            rgb[group]=(ColourOptions.this.value(group)&~(255<<shift)) | (int)Math.round(value*255)<<shift;
            setHex(group);
        }
    }
    private void setHex(int i){
        syncing=true;
        fields[i].setText(hex(i));
        syncing=false;
        validateFields();
    }
    private void validateFields(){
        boolean valid=true;
        for(var field:fields){
            if(field==null) continue;
            boolean ok=field.getText().matches("#?[0-9a-fA-F]{6}");
            field.setEditableColor(ok?0xffefefef:0xffff8888);
            valid&=ok;
        }
        if(done!=null) done.active=valid;
    }
    private void column(int i,int x,int y){
        for(int c=0;c<3;c++) channels[i][c]=addDrawableChild(new Channel(x,y+37+22*c,i,c));
        var field=new TextFieldWidget(textRenderer,x+1,y+105,80,18,Text.literal("Hex colour"));
        fields[i]=addDrawableChild(field);
        field.setMaxLength(7);
        field.setText(hex(i));
        field.setChangedListener(text->{
            if(syncing)return;
            if(text.matches("#?[0-9a-fA-F]{6}")){
                rgb[i]=Integer.parseInt(text.replace("#",""),16);
                for(Channel channel:channels[i])channel.sync();
            }
            validateFields();
        });
        addDrawableChild(ButtonWidget.builder(Text.literal("Reset"),b->{
            rgb[i]=-1;
            setHex(i);
            for(Channel channel:channels[i])channel.sync();
        }).dimensions(x+85,y+104,55,20).build());
    }
    @Override protected void init(){
        int x=width/2-145,y=height/2-69;
        column(0,x,y);column(1,x+150,y);
        addDrawableChild(ButtonWidget.builder(Text.literal("Cancel"),b->close()).dimensions(x,y+139,140,20).build());
        done=addDrawableChild(ButtonWidget.builder(Text.literal("Apply"),b->{
            HakiPalette.lightning=rgb[0];HakiPalette.slash=rgb[1];
            ImpactOptions.save();close();
        }).dimensions(x+150,y+139,140,20).build());
        validateFields();
    }
    @Override public void close(){client.setScreen(parent);}
    @Override public void render(DrawContext draw,int mx,int my,float dt){
        super.render(draw,mx,my,dt);
        int y=height/2-69;
        draw.drawCenteredTextWithShadow(textRenderer,title,width/2,y-19,0xffffcf72);
        for(int i=0;i<2;i++){
            int x=width/2-145+150*i,ink=0xff000000|value(i);
            String label=i==0?"Lightning":"Sword slash";
            draw.drawCenteredTextWithShadow(textRenderer,Text.literal(label),x+70,y,0xffffffff);
            draw.fill(x,y+12,x+140,y+33,0xff49454b);
            draw.fill(x+2,y+14,x+32,y+31,ink);
            for(int pass=0;pass<2;pass++)for(int k=0;k<46;k++){
                int col=x+39+2*k;
                int row=y+22+2*(i==0?(int)Math.round(1.6*Math.sin(k*.43)+.8*Math.sin(k*.92)):(k-23)/8);
                int pad=pass==0?2:0;
                draw.fill(col-pad,row-2-pad,col+2+pad,row+2+pad,pass==0?ink:0xff09030b);
            }
        }
    }
}
