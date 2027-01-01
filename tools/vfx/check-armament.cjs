// Validate both skin layouts, their shared cutout masks and the two blade contacts.
const {loadImage,createCanvas}=require('@napi-rs/canvas');
const assert=require('node:assert/strict');
const {join}=require('node:path');
const palette=new Set([0x100a19,0x330d20,0x96112d,0xc61938,0xec5649,0xfff3cc]);
async function load(name,n){
  const im=await loadImage(join(process.argv[2],'haki_'+name+'.png'));
  assert.deepEqual([im.width,im.height],[n,32*n],name);
  const g=createCanvas(n,32*n).getContext('2d');
  g.drawImage(im,0,0);
  const {data}=g.getImageData(0,0,n,32*n);
  const frames=[];
  for(let f=0;f<32;f++){
    const pixels=[];
    for(let p=0;p<n*n;p++){
      const i=(f*n*n+p)*4;
      const a=data[i+3],rgb=data[i]<<16|data[i+1]<<8|data[i+2];
      assert(a===0||a===255,name+' soft edge');
      if(a&&name.endsWith('_arc'))assert(palette.has(rgb),name+' unknown tint');
      pixels.push(a?rgb:0);
    }
    frames.push(pixels);
  }
  return frames;
}
async function arm(name,w){
  const ink=await load(name+'_ink',64),fx=await load(name+'_arc',64);
  const area=(w*2+32)*48+w*32;
  const coverage=[],glints=[];
  for(let f=0;f<32;f++){
    let n=0;
    for(let i=0;i<4096;i++){
      const x=i%64,y=i>>6,hit=ink[f][i]||fx[f][i];
      const onArm=y<48?x<2*w+32:x<w||(x>=16&&x<16+w);
      assert(!(ink[f][i]&&fx[f][i]),name+' overlapping faces at '+f);
      if(hit){
        assert(onArm,name+' unused area painted at '+f);
        n++;
      }
    }
    if(f>=18)assert.equal(n,area,name+' hole in coating at '+f);
    if(fx[f].includes(0xfff3cc))glints.push(f);
    coverage.push(n);
  }
  assert(coverage[0]<area*.03);
  assert(!fx[31].some(Boolean));
  assert.deepEqual(glints,[1,3,4,17,18]);
  console.log(name,'all 32 cells valid, surface coverage',coverage.slice(0,19).join(' '));
}
(async()=>{
  await arm('arm',16);
  await arm('slim',12);
  const blade=await load('blade_arc',80);
  assert.deepEqual(blade.flatMap((p,f)=>p.includes(0xfff3cc)?[f]:[]),[2,3,19,20]);
  assert(blade.every(p=>p.some(Boolean)));
  assert(blade[25].filter(Boolean).length<blade[19].filter(Boolean).length*.1);
  console.log('blade contacts, hard alpha, palette, all 32 cells and final fragments valid');
})().catch(e=>{console.error(e);process.exitCode=1});
