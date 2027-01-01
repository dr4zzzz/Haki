// Originals built from the same pixel primitives and swatches as the Alpha 60 knot.
// Each path lives for the whole animation. Reveal and tear it, never reroll it.
const {ink,dark,red,ruby,lit,cream,make,p,diamond,path,stroke,shine}=require('./pixels.cjs');
const clamp=n=>Math.max(0,Math.min(1,n));
const part=(line,a,b)=>line.slice(Math.floor(line.length*clamp(a)),Math.ceil(line.length*clamp(b)));
const ray=(x,y,u,v)=>path([[x,y],[u,v]].map(pt=>pt.map(Math.round)));
function branches(lines,f){
  // Draw every edge before its spine to keep the intersections black.
  for(const [line,w] of lines)stroke(line,w+(f<6?1:0),f<2?ruby:f<5?red:dark);
  for(const [line,w] of lines)stroke(line,w,ink);
}
function crack(nodes,f,delay=0,thick=false){
  const a=f-delay;
  if(a<0||a>=7)return [[],0];
  let l=part(path(nodes),[0,0,.04,.22,.48,.7,.86][a],[.3,.68,.94,1,1,1,1][a]);
  if(a>=4)l=l.filter((_,i)=>i%8>=a-3);
  return [l,thick&&a>0&&a<3?1:0];
}
function flecks(f,count,rx,ry,angle,drift=0,gravity=0){
  if(f<1)return;
  for(let i=0;i<count;i++){
    if(f>4+i%4)continue;
    let a=angle+i*2.39996,d=(.38+(i*7%13)*.046)*(1-(1-f/8)**3);
    let x=Math.cos(a)*rx,y=Math.sin(a)*ry;
    let tail=Math.max(0,.18-.045*f);
    stroke(ray(x*d+drift*f,y*d+gravity*f*f,x*(d-tail)+drift*f,y*(d-tail)+gravity*f*f),
           0,i%7===0&&f<4?cream:i%3===0?red:ink);
  }
}
function contact(x,y,r,bright){
  if(!r)return;
  diamond(x,y,r+1,bright?ruby:red);
  for(let i=-r*3;i<=r*3;i++){
    let w=Math.floor(r*.83*(1-Math.abs(i)/(3*r))**3);
    p(x+i,y-w,ink,1,w*2+1);
    if(Math.abs(i)<=r*2)p(x-w,y+i,ink,w*2+1,1);
  }
  if(bright)shine(x,y,r+2,r-1,cream);
  else p(x,y,lit);
}

// The sweep has a low, long trailing edge and back-hooks. The chop drops
// through the target and throws sparks back up the cutting edge.
function blade(horizontal){
  const spine=path(horizontal?
    [[-46,3],[-37,1],[-30,1],[-24,-2],[-16,-2],[-11,0],[0,0],[6,-3],[18,-3],[23,0],[32,0],[40,2],[46,2]]:
    [[-45,-26],[-39,-21],[-31,-19],[-22,-12],[-16,-12],[-11,-6],[-5,-6],[0,0],[8,2],[14,9],[23,10],[29,16],[34,16],[45,26]]);
  const forks=horizontal?[
    [[-30,1],[-25,6],[-15,6],[-11,10],[-4,10]],
    [[-16,-2],[-12,-7],[-6,-7],[0,-13],[6,-13]],
    [[0,0],[7,6],[12,6],[18,11],[26,11]],
    [[18,-3],[22,-7],[31,-7],[37,-12],[42,-12]],
    [[23,0],[28,5],[38,5],[42,8]]
  ]:[
    [[-31,-19],[-30,-12],[-24,-8],[-24,-4],[-17,1]],
    [[-16,-12],[-10,-16],[-2,-15],[4,-18]],
    [[0,0],[8,-5],[16,-5],[20,-1],[25,-2]],
    [[8,2],[5,10],[11,15],[9,21],[15,26]],
    [[23,10],[30,6],[36,9],[41,8]]
  ];
  make(96,horizontal?40:64,8,f=>{
    const tip=[.25,.55,.84,1,1,1,1,1][f],tail=[0,0,.05,.24,.49,.68,.83,.95][f];
    let lines=forks.map((b,i)=>crack(b,f,[0,1,1,2,3][i]));
    let edge=part(spine,tail,tip);
    if(f>=5)edge=edge.filter((_,i)=>i%9>f-5);
    lines.push([edge,0],[part(spine,Math.max(.14,tail+.04),Math.min(.87,tip-.03)),1]);
    if(f===1||f===2)lines.push([part(spine,.32,Math.min(.7,tip-.05)),2]);
    branches(lines,f);
    if(f<4){
      let [x,y]=edge.at(-1);
      shine(x,y,2,1,f===3?ruby:cream);
      if(f===1||f===2)stroke(part(spine,.37,Math.min(.66,tip-.08)),0,red);
    }
    if(f>=1&&f<=3)contact(0,0,[0,4,3,2][f],f===1);
    // Disconnected after-strokes follow the blade, never encircle the hand.
    for(let j=0;j<20;j++){
      let u=(j+.5)/20;
      if(u>tip||u<tail-.21)continue;
      let [x,y]=spine[Math.floor(u*spine.length)];
      let s=j%2?1:-1, d=(4+j*7%6)+f;
      let len=Math.max(0,5-f);
      stroke(ray(x-len,y+d*s-(horizontal?0:len*.57),x,y+d*s),0,j%5===0&&f<3?cream:j%3?ink:red);
    }
  },horizontal?'haki_sweep':'haki_chop');
}
blade(false);blade(true);

const punch=[
  [[0,0],[-7,-4],[-11,-9],[-16,-8],[-22,-14],[-25,-13],[-34,-20]],
  [[0,0],[6,-6],[12,-5],[16,-12],[23,-13],[29,-19]],
  [[0,0],[8,2],[15,-1],[22,2],[31,-3],[37,-2]],
  [[0,0],[3,7],[10,9],[12,15],[19,17],[25,23]],
  [[0,0],[-7,6],[-11,5],[-15,11],[-21,11],[-26,16],[-35,15]],
  [[-11,-9],[-11,-14],[-16,-19],[-16,-24]],
  [[15,-1],[20,6],[23,6],[28,10]]
];
make(80,56,8,f=>{
  let lines=punch.map((b,i)=>crack(b,f,i>4?2:0,i<2));
  branches(lines,f);
  flecks(f,23,37,25,.26);
  // Short pressure ticks at the knuckles, opening away from the white centre.
  if(f<=3)for(let h of [-1,1]){
    let r=6+f*4;
    stroke(path([[h*(r-3),-6],[h*r,-2],[h*r,2],[h*(r-3),6]]),0,f===1?cream:red);
  }
  contact(0,0,[4,6,4,2,0,0,0,0][f],f===0||f===1);
},'haki_punch');

make(72,56,8,f=>{
  // Deflections run along a guard, with one small hot chip at the contact.
  const guard=[
    [[0,0],[-4,-8],[-2,-12],[-8,-19],[-8,-25]],
    [[0,0],[3,6],[2,12],[7,15],[8,23]],
    [[0,0],[9,-4],[15,-4],[21,-11],[29,-10]],
    [[0,0],[9,4],[12,9],[20,9],[24,14]],
    [[0,0],[-8,1],[-13,-2],[-19,1],[-25,-2]]
  ];
  branches(guard.map((b,i)=>crack(b,f,i===3?1:0,i<2)),f);
  flecks(f,19,25,23,.41,1.1);
  contact(0,0,[3,4,2,0,0,0,0,0][f],f<2);
  if(f>0&&f<5)shine(5*f,-3*f,2,2,f<3?cream:ruby);
},'haki_guard');

make(96,64,8,f=>{
  const arcs=[];
  for(let h of [-1,1]){
    for(const nodes of [
       [[0,0],[9,-2],[14,-9],[20,-8],[27,-15],[34,-16],[39,-23]],
       [[0,0],[10,2],[14,7],[21,5],[26,10],[35,9],[44,14]],
       [[14,-9],[12,-14],[16,-18],[15,-24]]
    ])arcs.push(crack(nodes.map(([x,y])=>[x*h,y]),f,0));
  }
  branches(arcs,f);
  flecks(f,16,43,26,.77);
  contact(0,0,[2,4,3,0,0,0,0,0][f],f===1);
},'haki_temper');

make(80,64,8,f=>{
  for(let i=0;i<26;i++){
    const age=f-(i%3);
    if(age<0||age>5)continue;
    const h=i%2?1:-1,x=h*(6+(i*7%13)+2*age),y=-(i*17%22)+age*age;
    let r=age<3?1:0;
    p(x,y,ink,r+1,r+2);
    if(age<3)p(x+h,y-1,i%4===1?ruby:red);
    if(age===0&&i%4===0)shine(x,y,2,1,cream);
  }
  branches([[-1,1],[1,-1]].map(([h,v])=>crack([[5*h,0],[13*h,-4*v],[19*h,-2*v],[24*h,-6*v],[33*h,-8*v]],f)),f);
},'haki_shed');

make(96,96,8,f=>{
  const rays=[];
  // Stagger roots on the XZ plane, with an empty centre under the feet.
  for(let i=0;i<8;i++){
    let a=i*Math.PI/4+.13,cos=Math.cos(a),sin=Math.sin(a),s=i%2===0?1:-1;
    const rot=([x,y])=>[Math.round(x*cos-s*y*sin),Math.round(x*sin+s*y*cos)];
    const b=[[4,0],[11,0],[16,4],[22,1],[25,-4],[33,-3],[39,-8],[i%3===0?45:41,-7]];
    rays.push(crack(b.map(rot),f,i%3===1?1:0,i%3===0));
    if(i%2===0)rays.push(crack([[22,1],[25,6],[31,7],[37,13]].map(rot),f,2));
  }
  branches(rays,f);
  flecks(f,24,43,43,.3);
},'haki_fault_crit');
