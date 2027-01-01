// Run on the output directory for both generators.
const {loadImage,createCanvas}=require('@napi-rs/canvas');
const assert=require('node:assert/strict');
const {join}=require('node:path');
const dir=process.argv[2];
const sheets={
  awakening:[128,80,10],tension:[32,16,8],chop:[96,64,8],sweep:[96,40,8],
  punch:[80,56,8],guard:[72,56,8],temper:[96,64,8],shed:[80,64,8],fault_crit:[96,96,8]
};
const palette=new Set([0x100a19,0x330d20,0x96112d,0xc61938,0xec5649,0xfff3cc]);
(async()=>{
  for(const [name,[w,h,frames]] of Object.entries(sheets)){
    const image=await loadImage(join(dir,'haki_'+name+'.png'));
    assert.deepEqual([image.width,image.height],[w,h*frames],name);
    const g=createCanvas(w,h*frames).getContext('2d');
    g.drawImage(image,0,0);
    const coverage=[],glints=[];
    for(let f=0;f<frames;f++){
      const data=g.getImageData(0,f*h,w,h).data;
      let opaque=0,bright=0;
      for(let i=0;i<data.length;i+=4){
        if(!data[i+3])continue;
        assert.equal(data[i+3],255,name+' contains a soft edge');
        const rgb=(data[i]<<16)|(data[i+1]<<8)|data[i+2];
        assert(palette.has(rgb),name+' outside palette');
        opaque++;
        if(rgb===0xfff3cc)bright++;
      }
      assert(opaque>0,name+' empty cell '+f);
      coverage.push(opaque);
      glints.push(bright);
    }
    if(name!=='tension'){
      assert(coverage.at(-1)<Math.max(...coverage)*.2,name+' tail ends too abruptly');
      assert(Math.max(...glints)<w*h*.025,name+' glint occupies too much space');
    }
    console.log(name,coverage.join(' '));
  }
})().catch(e=>{ console.error(e); process.exitCode=1; });
