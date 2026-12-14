// Allowlist a single public, self-contained page. No API or signed-in HTML cache.
const version='careerflow-practice-v1'
const fallback='/offline.html'
self.addEventListener('install',event=>event.waitUntil((async()=>{
 const response=await fetch(fallback,{credentials:'omit',cache:'no-store',redirect:'error'})
 if(!response.ok||!response.headers.get('content-type')?.startsWith('text/html'))throw Error('Offline page unavailable')
 await (await caches.open(version)).put(fallback,response)
})()))
self.addEventListener('activate',event=>event.waitUntil((async()=>{
 for(const key of await caches.keys()){
  if(key.startsWith('careerflow-practice-')&&key!==version)await caches.delete(key)
 }
 await self.clients.claim()
})()))
self.addEventListener('fetch',event=>{
 const {request}=event,url=new URL(request.url)
 if(request.mode!=='navigate'||request.method!=='GET'||url.origin!==self.location.origin||
   !['/',fallback].includes(url.pathname)||url.search)return
 event.respondWith((async()=>{
  // Never serve a stale workspace shell from the HTTP cache on a disconnected visit.
  const practice=async()=> (await caches.open(version)).match(fallback)
  if(url.pathname===fallback){
   const sheet=await practice()
   if(sheet)return sheet
  }
  try{return await fetch(request,{cache:'no-store'})}
  catch(error){
   const sheet=await practice()
   if(sheet)return sheet
   throw error
  }
 })())
})
