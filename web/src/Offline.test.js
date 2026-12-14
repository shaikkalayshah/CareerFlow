// @vitest-environment node
import {expect,test,vi} from 'vitest'
import {readFileSync} from 'node:fs'
import {runInNewContext} from 'node:vm'

async function worker(){
 const events={},store=new Map(),origin='https://example.test'
 const cache={put:(key,value)=>store.set(key,value),match:key=>store.get(key)}
 const fetch=vi.fn().mockResolvedValueOnce(new Response('practice',{headers:{'content-type':'text/html'}}))
 const self={location:{origin},addEventListener:(k,v)=>events[k]=v}
 runInNewContext(readFileSync(new URL('../public/sw.js',import.meta.url),'utf8'),{self,caches:{open:()=>cache},fetch,URL})
 let ready
 events.install({waitUntil:p=>{ready=p}})
 await ready
 function visit(path,mode='navigate',method='GET'){
  let result
  events.fetch({request:{url:new URL(path,origin).href,mode,method},respondWith:p=>{result=p}})
  return result
 }
 return {visit,store,fetch}
}
test('disconnected navigation falls back to public practice only',async()=>{
 const {store,fetch,visit}=await worker()
 expect([...store.keys()]).toEqual(['/offline.html'])
 fetch.mockRejectedValueOnce(Error('Offline'))
 expect(await (await visit('/')).text()).toBe('practice')
 expect(fetch.mock.calls[1][1].cache).toBe('no-store')
})
test('private routes and credentials stay out of offline storage',async()=>{
 const {store,fetch,visit}=await worker()
 for(const path of ['/api/v1/me','/api/v1/resumes/example/file','/?code=sample','https://other.test/'])
  expect(visit(path)).toBeUndefined()
 expect(visit('/','cors')).toBeUndefined()
 expect(visit('/','navigate','POST')).toBeUndefined()
 expect(fetch.mock.calls[0][1].credentials).toBe('omit')
 fetch.mockResolvedValueOnce(new Response('online'))
 expect(await (await visit('/')).text()).toBe('online')
 expect([...store.keys()]).toEqual(['/offline.html'])
})
