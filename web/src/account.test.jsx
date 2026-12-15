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

test('hosted accounts can request verification, recover a password and continue with Google',async()=>{
 vi.stubGlobal('fetch',vi.fn(async path=>{
  if(path==='/api/v1/auth/providers')return Response.json(['google'])
  if(path==='/api/v1/auth/register')return Response.json({email:true,localMailbox:false})
  if(path==='/api/v1/csrf')return Response.json({headerName:'X-CSRF',token:'fixture'})
  if(path==='/api/v1/me')return new Response('',{status:401})
  return new Response(null,{status:204})
 }))
 render(<Workspace/>)
 const google=await screen.findByRole('link',{name:'Continue with Google'})
 expect(google.getAttribute('href')).toBe('/oauth2/authorization/google')
 const click=text=>fireEvent.click(screen.getByRole('button',{name:text}))
 const set=(name,value)=>fireEvent.change(screen.getByLabelText(name),{target:{value}})
 click('Register')
 set('Name','Fictional User')
 set('Email','user@example.test')
 set(/Password \(/,'example-password-123')
 click('Create account')
 await screen.findByText('Verify your email')
 expect(screen.queryByText(/local test mailbox/)).toBeNull()
 set('One-time code','a'.repeat(43))
 click('Verify code')
 await screen.findByText(/Email verified/)
 click('Forgot password?')
 set('Email','user@example.test')
 click('Request reset code')
 await screen.findByText('Choose a new password')
 set('One-time code','b'.repeat(43))
 set(/Password \(/,'another-example-password')
 click('Reset password')
 await screen.findByText(/Password updated/)
})
