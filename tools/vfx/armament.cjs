// One strip wraps the four faces of an arm. The last sixteen rows contain
// the hand and shoulder caps. Material and light have disjoint coverage.
const {createCanvas}=require('@napi-rs/canvas');
const {join}=require('node:path');
const fs=require('node:fs');
const {ink,dark,red,ruby,lit,cream,path}=require('./pixels.cjs');
const out=process.argv[2];
const clamp=x=>Math.min(1,Math.max(0,x));
const make=(size,n)=>createCanvas(size,size*n).getContext('2d');
function save(ctx,name){fs.writeFileSync(join(out,'haki_'+name+'.png'),ctx.canvas.toBuffer('image/png'))}
function pixel(g,x,y,color){g.fillStyle=color;g.fillRect(x,y,1,1)}
function diamond(plot,x,y,r,c){
  for(let j=-r;j<=r;j++)for(let i=-r+Math.abs(j);i<=r-Math.abs(j);i++)plot(x+i,y+j,c);
}
function flash(plot,x,y,r){
  diamond(plot,x,y,2,ruby);
  for(let i=-r;i<=r;i++)plot(x+i,y,cream);
  for(let i=1-r;i<r;i++)plot(x,y+i,cream);
}
// Each fork grows once. Only the tips remain as the wave passes.
function trace(plot,points,t,hold=1){
  if(t<0||t>=hold+3)return;
  const line=path(points),a=Math.floor(line.length*clamp((t-hold)/3));
  const b=Math.ceil(line.length*clamp((t+1)/2));
  const cells=line.slice(a,b).filter((_,i)=>t<hold+1.8||i%4!==0);
  for(const [x,y] of cells)diamond(plot,x,y,1,t<hold?ruby:red);
  for(const [x,y] of cells)plot(x,y,ink);
}
const front=[48,48,47,46,44,41,37,34,32,31,29,25,20,15,10,6,3,1,0,0];
// Unrolled from the front of the right arm. X wraps at the last edge.
function arm(w,name){
  const span=2*w+32,base=make(64,32),fx=make(64,32);
  const starts=[0,w,w+16,2*w+16],widths=[w,16,w,16];
  const grain=[0,0,-1,-2,-2,-1,-1,0,1,1,2,1,0,0,-1,0];
  for(let f=0;f<32;f++){
    const line=front[Math.min(f,19)],hot=new Map();
    function mark(x,y,c){
      if(y>=0&&y<48)hot.set((x+span)%span+y*64,c);
    }
    function cap(x,y,c){
      if(x>=0&&x<w&&y>=0&&y<16)hot.set(x+64*(48+y),c);
    }
    // Contact starts under the knuckles and races toward the shoulder.
    for(let j=0;j<4;j++){
      const x=starts[j],n=widths[j],mid=x+n/2;
      const border=i=>line+grain[(i+j*3)%16];
      for(let i=0;i<n;i++){
        const u=x+i,y=border(i),edge=i<2||i===n-1;
        for(let v=0;v<48;v++){
          if(f===0||(f<18&&v<y))continue;
          let color=edge?'#0c0812':(j%2?'#17121e':'#120e19');
          if(i>=2&&i<=3&&((v>5&&v<17)||(v>33&&v<40)))color='#241b2a';
          if((v===38&&i>=4&&i<8)||(v===37&&i>=8&&i<11))color=dark;
          pixel(base,u,f*64+v,color);
        }
        if(f<18&&f>=1){
          mark(u,y-1,f>12?ruby:red);mark(u,y,ink);
          if(i%6<4)mark(u,y+1,dark);
        }
      }
      const h=j%2?-1:1;
      if(f>0&&f<5)trace(mark,[[mid,47],[mid+h,44],[mid-h*2,42],[mid+h,38]],f-1);
      if(f>=3&&f<=20){
        const y=line;
        let branch=path([[mid-6*h,y],[mid-3*h,y-4],[mid+h,y-4],[mid+3*h,y-9],[mid+7*h,y-11]]);
        branch=branch.slice(0,Math.min(branch.length,(f-2)*3,Math.max(0,(19-f)*4)));
        for(const [u,v] of branch)diamond(mark,u,v,1,red);
        for(const [u,v] of branch)mark(u,v,ink);
      }
      // Secondary forks stay put as the front passes them.
      trace(mark,[[mid,40],[mid+4*h,36],[mid+4*h,32],[mid+8*h,29]],f-5);
      trace(mark,[[mid,29],[mid-3*h,26],[mid-h,22],[mid-6*h,17],[mid-5*h,13]],f-10,2);
      trace(mark,[[mid+4*h,16],[mid+h,13],[mid+h,9],[mid-4*h,5],[mid-3*h,0]],f-13,2);
      trace(mark,[[mid,4],[mid+h*4,7],[mid+h*4,11],[mid+h*8,13]],f-17);
      if((f===3||f===4)&&j%2===0)flash(mark,mid,44,6-f);
      if(f===17&&j%2===1)flash(mark,mid,3,2);
      if(f===18&&j%2===0)flash(mark,mid-3,2,3);
      if(f>=18&&f<24){
        const t=f-18;
        for(let i=0;i<5;i++){
          if(t>2+i%4)continue;
          mark(mid+((i*5+3*j)%13-6),1+((i*3)%8)+t*(1+i%3),i%2?red:dark);
        }
      }
      // Idle pulse. Keep it close to the fist, without an idle flash.
      if(f>=24&&f<31){
        const t=f-24;
        trace(mark,[[mid-4*h,46],[mid,43],[mid-h,39],[mid+3*h,36],[mid+2*h,32]],t,2);
        trace(mark,[[mid,42],[mid+3*h,41],[mid+6*h,38]],t-2);
        if(t>=4)mark(mid-h,35-t,red);
      }
    }
    for(let i=0;i<w;i++)for(let v=0;v<16;v++){
      if(f>=3||Math.abs(i-w/2)+Math.abs(v-8)<=f*5)pixel(base,i,f*64+48+v,ink);
      if(f>=18)pixel(base,16+i,f*64+48+v,'#120e19');
    }
    if(f<5){
      trace(cap,[[0,11],[w/2,8],[w/2+1,5],[w-1,2]],f);
      if(f===1)flash(cap,w/2,8,3);
    }
    for(const [k,c] of hot){
      const u=k%64,v=Math.floor(k/64);
      base.clearRect(u,f*64+v,1,1);
      pixel(fx,u,f*64+v,c);
    }
  }
  save(base,name+'_ink');save(fx,name+'_arc');
}
arm(16,'arm');arm(12,'slim');

// The sword cell is 80 px wide. Its centre 64 px map onto the whole item,
// leaving eight pixels on each side for short forks past the silhouette.
// Halfway along the blade, hold tension for two cells, then hit the guard.
const steps=[0,0,0,.025,.065,.12,.19,.27,.34,.4,.44,.46,.48,.52,.59,.68,.79,.88,.95,1,1,1];
const blade=make(80,32);
for(let f=0;f<32;f++){
  const dot=(x,y,c)=>{if(x>=0&&x<80&&y>=0&&y<80)pixel(blade,x,80*f+y,c)};
  const edge=[[69,10],[61,10],[57,16],[53,16],[51,22],[46,23],[42,30],[38,30],[34,36],[29,37],[26,42],[22,46]];
  if(f<6){
    trace(dot,[[52,4],[59,7],[59,11],[67,12]],f);
    trace(dot,[[75,25],[72,19],[74,15],[68,11]],f);
    if(f===2||f===3)flash(dot,68,11,f===2?4:2);
  }
  if(f>=3&&f<=20){
    const spine=path(edge),travel=steps[f];
    const line=spine.slice(Math.floor(spine.length*Math.max(0,travel-.24)),Math.ceil(spine.length*travel));
    for(const [x,y] of line)diamond(dot,x,y,1,f<14?red:ruby);
    for(const [x,y] of line)dot(x,y,ink);
    if(line.length&&f<19)dot(...line.at(-1),lit);
  }
  trace(dot,[[59,13],[54,9],[48,10],[43,6]],f-5);
  trace(dot,[[48,23],[42,22],[39,16],[33,17],[28,13]],f-9,2);
  trace(dot,[[39,17],[41,12],[38,8]],f-11);
  trace(dot,[[41,31],[35,31],[31,26],[24,26],[19,20]],f-13,2);
  trace(dot,[[33,36],[27,34],[24,30],[16,31]],f-16);
  // Two asymmetric guard hooks and a last filament into the grip.
  trace(dot,[[27,45],[20,43],[18,38],[13,36],[13,31],[7,29]],f-18,2);
  trace(dot,[[28,47],[34,53],[34,58],[41,63],[46,63],[51,68]],f-19);
  trace(dot,[[28,47],[26,54],[20,56],[19,62],[14,65]],f-20);
  if(f===19||f===20)flash(dot,28,47,f===19?5:2);
  if(f>=20&&f<26){
    const t=f-20;
    for(let i=0;i<14;i++){
      if(t>2+i%4)continue;
      const h=i%2?1:-1;
      dot(28+h*(4+i%6+t*2),47+h*(2+i%9)+t*(i%3-1),i%3?red:ink);
    }
  }
  // Faint return stroke along the sharpened side during sustained use.
  if(f>=26){
    const t=f-26,spine=path(edge).reverse();
    const wave=spine.slice(Math.floor(spine.length*t/6),Math.ceil(spine.length*(t+1.25)/6));
    for(const [x,y] of wave)diamond(dot,x,y,1,dark);
    for(const [x,y] of wave)dot(x,y,t===5?dark:red);
  }
}
save(blade,'blade_arc');
