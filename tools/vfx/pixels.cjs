// Integer coordinates relative to the centre of a cell. No antialiasing.
const {createCanvas}=require('@napi-rs/canvas'), fs=require('fs');
const ink='#100a19',dark='#330d20',red='#96112d',ruby='#c61938',lit='#ec5649',cream='#fff3cc';
const files=require('node:path');
const out=process.argv[2];
if(!out) throw new Error('Pass a staging directory for PNG output.');
fs.mkdirSync(out,{recursive:true});
let g,ox,oy;
function make(w,h,count,run,name){
 let c=createCanvas(w,h*count); g=c.getContext('2d');
 for(let f=0;f<count;f++){
   g.save();g.translate(0,h*f);g.beginPath();g.rect(0,0,w,h);g.clip();ox=w/2;oy=h/2;run(f);g.restore()
 }
 fs.writeFileSync(files.join(out,name+'.png'),c.toBuffer('image/png'));
}
function p(x,y,c,w=1,h=w){g.fillStyle=c;g.fillRect(ox+Math.round(x),oy+Math.round(y),w,h)}
function diamond(x,y,r,c){
 for(let j=-r;j<=r;j++)p(x-r+Math.abs(j),y+j,c,1+2*(r-Math.abs(j)),1)
}
function path(points){
 let pts=[];
 for(let j=1;j<points.length;j++){
  let [x,y]=points[j-1],[u,v]=points[j],n=Math.max(1,Math.abs(x-u),Math.abs(y-v));
  for(let i=0;i<n;i++)pts.push([Math.round(x+(u-x)*i/n),Math.round(y+(v-y)*i/n)]);
 }
 pts.push(points.at(-1));return pts
}
function stroke(pts,r,c){for(let [x,y] of pts)diamond(x,y,r,c)}
function shine(x,y,h,v,c){
 p(x-h,y,c,2*h+1,1);p(x,y-v,c,1,2*v+1);if(h>3)diamond(x,y,2,c);
}

module.exports={ink,dark,red,ruby,lit,cream,make,p,diamond,path,stroke,shine};
