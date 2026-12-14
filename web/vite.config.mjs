import {crc32, deflateSync} from 'node:zlib'

// Emit the same rising steps mark at both launcher sizes without a native build dependency.
function word(n){
 const b=Buffer.alloc(4)
 b.writeUInt32BE(n)
 return b
}
function chunk(name,bytes){
 const payload=Buffer.concat([Buffer.from(name),bytes])
 return Buffer.concat([word(bytes.length),payload,word(crc32(payload))])
}
function icon(size){
 const header=Buffer.concat([word(size),word(size),Buffer.from([8,2,0,0,0])])
 const image=Buffer.alloc((size*3+1)*size)
 for(let y=0;y<size;y++)for(let x=0;x<size;x++){
  const column=Math.floor(x*6/size)
  const step=column>=1&&column<=4&&x*6/size-column<0.76&&y/size>0.72-column*0.128&&y/size<0.79
  image.writeUIntBE(step?0xbafedb:0x00684e,y*(size*3+1)+1+x*3,3)
 }
 return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),chunk('IDAT',deflateSync(image)),chunk('IEND',Buffer.alloc(0))])
}
export default {plugins:[{
 name:'workspace-icons',apply:'build',
 generateBundle(){
  for(const size of [192,512])this.emitFile({type:'asset',fileName:'assets/flow-'+size+'.png',source:icon(size)})
 }
}]}
