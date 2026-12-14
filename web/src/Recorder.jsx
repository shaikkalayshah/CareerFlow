import React,{useEffect,useRef,useState} from 'react'

function release(stream){stream?.getTracks().forEach(track=>track.stop())}
export async function microphone(){
 if(!navigator.mediaDevices?.getUserMedia||!window.MediaRecorder)throw Error('This browser cannot record here. Use HTTPS or choose text practice.')
 try{return await navigator.mediaDevices.getUserMedia({audio:true})}
 catch{throw Error('Microphone unavailable. Allow access or choose text practice.')}
}
export async function checkMic(){release(await microphone())}

export default function Recorder(){
 const [state,set]=useState('idle'),[url,show]=useState(''),[error,warn]=useState('')
 const ref=useRef({})
 useEffect(()=>{
  const r=ref.current
  r.closed=false
  return ()=>{
   r.closed=true
   clearTimeout(r.timer)
   if(r.recorder?.state==='recording')r.recorder.stop()
   release(r.stream)
   if(r.url)URL.revokeObjectURL(r.url)
  }
 },[])
 function stop(){
  const r=ref.current
  clearTimeout(r.timer)
  if(r.recorder?.state==='recording')r.recorder.stop()
  release(r.stream)
  set('idle')
 }
 async function start(){
  const r=ref.current
  set('waiting');warn('')
  try{
   const stream=await microphone()
   if(r.closed){release(stream);return}
   r.stream=stream
   const recorder=r.recorder=new MediaRecorder(stream),chunks=[]
   recorder.ondataavailable=e=>{if(e.data.size)chunks.push(e.data)}
   recorder.onstop=()=>{
    release(stream)
    if(r.closed||recorder!==r.recorder)return
    clearTimeout(r.timer);set('idle')
    if(r.url)URL.revokeObjectURL(r.url)
    r.url=URL.createObjectURL(new Blob(chunks,{type:recorder.mimeType}))
    show(r.url)
   }
   recorder.onerror=()=>{if(!r.closed){stop();warn('Recording failed. You can still type your answer.')}}
   recorder.start();set('recording');r.timer=setTimeout(stop,120000)
  }catch(e){release(r.stream);warn(e.message);set('idle')}
 }
 return <div>
  <p>Record up to two minutes for private playback. Type your answer for feedback. Audio stays on this device and is discarded when you leave this question.</p>
  <button className="secondary" type="button" disabled={state==='waiting'} onClick={state==='recording'?stop:start}>{state==='recording'?'Stop recording':'Record answer'}</button>
  {url&&<audio controls src={url} aria-label="Your practice recording"/>}
  {error&&<p role="alert">{error}</p>}
 </div>
}
