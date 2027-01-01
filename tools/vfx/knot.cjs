// Alpha 60 reference artwork. The player-supplied knot and cinch sheet are separate assets.
const {ink,dark,red,ruby,lit,cream,make,p,diamond,path,stroke,shine}=require('./pixels.cjs');
// A repeating, diagonal twist. UV in the renderer always starts at the hand.
make(16,4,1,()=>{
 const rope=['#3e2a18','#64482e','#967453','#b8946c','#d6b286'];
 ['11211121','23432343','34323432','10001000'].forEach((s,y)=>[...s.repeat(2)].forEach((v,x)=>p(x-8,y-2,rope[v])));
},'cord');
// Each small fork grows from the gripping end toward the centre.
make(32,16,8,f=>{
 let a=path([[-15,0],[-12,-2],[-9,-2],[-8,-4],[-4,-1],[0,-1],[2,1],[5,-2],[8,-2],[11,-4],[14,-1],[15,0]]);
 let b=path([[-14,1],[-10,4],[-6,2],[-4,2],[-1,4],[1,4],[5,2],[8,3],[11,1],[14,1]]);
 for(let line of [a,b]){
   let s=line.filter(([x])=>x<=-11+f*4.6 && x>=-30+f*5.2);
   stroke(s,1,line==a?red:dark);stroke(s,0,ink);
 }
 let x=Math.min(14,-13+f*4);shine(x,-2,f==6?3:1,1,ruby);p(x,-2,cream)
},'haki_tension');
const bolts=[
 [[0,0],[-10,-4],[-15,-9],[-21,-8],[-28,-15],[-34,-16],[-39,-23],[-46,-24],[-54,-34]],
 [[0,0],[8,-5],[12,-10],[20,-12],[23,-17],[30,-15],[35,-20],[42,-19],[53,-27],[62,-29]],
 [[0,0],[-12,3],[-18,7],[-25,5],[-30,10],[-41,10],[-44,14],[-54,13],[-62,19]],
 [[0,0],[9,4],[15,9],[20,8],[25,15],[31,14],[35,21],[41,22],[48,31]],
 [[0,0],[-4,-8],[-2,-13],[-7,-18],[-7,-24],[-12,-29],[-10,-36]],
 [[0,0],[2,6],[-4,12],[-10,13],[-9,19],[-18,23],[-17,29],[-25,36]],
 [[0,0],[13,-1],[22,2],[32,-2],[36,1],[43,-2],[49,0],[57,-5],[63,-4]]
];
const forks=[
 [[-28,-15],[-27,-20],[-30,-25],[-29,-31]],
 [[23,-17],[26,-22],[25,-27],[33,-34]],
 [[-30,10],[-33,17],[-39,18],[-46,26]],
 [[25,15],[26,20],[23,25],[29,32]],
 [[-7,-18],[-14,-18],[-19,-22]],
 [[-9,19],[-5,26],[-7,32]],
 [[43,-2],[48,4],[55,6]]
];
make(128,80,10,f=>{
 let t=[.22,.53,.79,.96,1,1,1,1,1,1][f];
 let core=[4,8,6,4,2,0,0,0,0,0][f];
 // two broken pressure crescents open on the pull axis
 if(f>0 && f<=5){
  let r=[0,10,16,21,25,29][f];
  for(let i=0;i<400;i++){
   let a=i*Math.PI/200;
   if(Math.abs(Math.sin(a))>.88 || Math.cos(a*7+.6)<-1.35+f*.33)continue;
   let x=Math.cos(a)*r*1.28,y=Math.sin(a)*r;
   diamond(x,y,f<3?1:0,f<4?ink:dark);
   if(f<4)p(x*1.03,y*1.03,f===1?cream:ruby)
  }
 }
 const trace=[];
 bolts.forEach((b,k)=>{
   let end=Math.min(1,t*(k===4||k===5 ? .86 : 1.07)),from=[0,0,0,.03,.24,.42,.62,.78,.92,1][f];
   if(f===0 && k>3)return;
   let line=path(b).filter((_,i,arr)=>i>=from*arr.length&&i<end*arr.length);
   let weight=f>0&&f<4&&k<4?1:0;
   if(f>=5)line=line.filter((_,j)=>((j+k*3)%11)>=(f-4)*2);
   trace.push({line,weight});
   if(f>=2 && f<=6){
    let h=path(forks[k]).filter((_,i,arr)=>i>=(f-4)*.32*arr.length&&i<(f-1)*.35*arr.length);
    trace.push({line:h,weight:0})
   }
 });
 for(let {line,weight} of trace)stroke(line,weight+(f<7?1:0),f<=2?ruby:f<5?red:dark);
 for(let {line,weight} of trace)stroke(line,weight,ink);
 for(let {line} of trace)if(f===1||f===2)stroke(line.slice(0,6),0,lit);
 // directional tapered spikes and square fragments
 for(let i=0;i<26;i++){
  let a=i*2.4+.16, dx=Math.cos(a)*1.36,dy=Math.sin(a);
  let d=(5+i*13%22)*(1-Math.pow(1-f/10,3)) +f*1.38;
  if(f===0||f>5+i%5)continue;
  let n=Math.max(0,Math.round((4+i%7)*(1-f/5)));
  let c=i%6===0?cream:i%3===0?ruby:ink;
  stroke(path([[Math.round(dx*d),Math.round(dy*d)],[Math.round(dx*(d+n)),Math.round(dy*(d+n))]]),0,c);
  if(i%4===1 && f<=6)p(dx*d,dy*d,ruby,2)
 }
 if(core){
  diamond(0,0,core+1,f===1?cream:red);
  for(let j=-core;j<=core;j++){
   let w=core-Math.abs(j);
   p(-w,j,ink,2*w+1,1)
  }
  for(let dir of [-1,1]){
    for(let i=0;i<core*4;i++){
      let w=Math.floor(core*.55*Math.pow(1-i/(4*core),3));
      p(dir*i,-w,ink,1,1+2*w);
      if(i<core*2.2)p(-w,dir*i,ink,1+2*w,1)
    }
  }
  if(f===1||f===2)shine(0,0,f===1?14:6,5,cream);
  if(f===0)p(-1,-1,cream,2)
 }
},'haki_awakening');
