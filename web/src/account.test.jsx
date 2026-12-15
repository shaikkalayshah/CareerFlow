import React from 'react'
import {afterEach,expect,test,vi} from 'vitest'
import {cleanup,fireEvent,render,screen} from '@testing-library/react'
import {Workspace} from './account'
function openLogin(localMailbox){
 vi.stubGlobal('fetch',vi.fn(async path=>{
  if(path==='/api/v1/auth/register'){
   if(localMailbox===null)throw Error('network')
   return Response.json({localMailbox})
  }
  return path==='/api/v1/auth/providers'?Response.json([]):new Response('',{status:401})
 }))
 render(<Workspace/>)
}
afterEach(()=>{cleanup();vi.unstubAllGlobals()})
test('staging explains access and offers a demo without collecting registration details',async()=>{
 openLogin(false)
 await screen.findByText(/Only existing test accounts/)
 for(const name of ['Register','Forgot password?','Verify email'])expect(screen.queryByText(name)).toBeNull()
 expect(screen.getByRole('link',{name:/Try the demo/}).href).toMatch(/^https:/)
 expect(screen.getByRole('button',{name:'Sign in'})).toBeTruthy()
})
test('local test mailbox keeps registration available',async()=>{
 openLogin(true)
 fireEvent.click(await screen.findByText('Register'))
 expect(screen.getByText('Create an account')).toBeTruthy()
})
test('failed availability request does not expose a broken form',async()=>{
 openLogin(null)
 await screen.findByText(/Could not check registration/)
 expect(screen.queryByText('Register')).toBeNull()
})
