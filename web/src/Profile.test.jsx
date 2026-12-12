import React from 'react'
import {test,afterEach,expect,vi} from 'vitest'
import {render,screen,cleanup,waitFor} from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import Profile from './Profile'
import Privacy,{Alerts,Tour} from './Privacy'

const me={email:'test@example.test',name:'Test',timezone:'Asia/Kolkata',currency:'INR',theme:'system',weeklyGoal:5}
const button=name=>screen.getByRole('button',{name})
afterEach(()=>{cleanup();vi.restoreAllMocks()})
test('wizard carries skills and preferred roles across steps and previews the theme',async()=>{
 vi.spyOn(window,'scrollTo').mockImplementation(()=>{})
 const user=userEvent.setup(),save=vi.fn()
 render(<Profile me={me} save={save}/>)
 await user.click(button('Continue'))
 await user.click(button('Java'))
 await user.click(button('Continue'))
 await user.click(button('Java Developer'))
 await user.click(button('Continue'))
 await user.selectOptions(screen.getByLabelText('Theme'),'dark')
 expect(document.documentElement.dataset.theme).toBe('dark')
 await user.click(screen.getByRole('checkbox'))
 await user.click(button('Save profile'))
 expect(save).toHaveBeenCalledWith(expect.objectContaining({preferredRole:'Java Developer',skills:'Java',theme:'dark',weeklyGoal:5}),true)
})
test('profile keeps the verified email read-only and preserves the selected currency',async()=>{
 const user=userEvent.setup(),save=vi.fn()
 render(<Profile me={{...me,onboarded:true,preferredRole:'SDE'}} save={save}/>)
 expect(screen.getByLabelText('Verified email').readOnly).toBe(true)
 await user.selectOptions(screen.getByLabelText('Currency'),'EUR')
 await user.click(button('Save profile'))
 expect(save).toHaveBeenCalledWith(expect.objectContaining({currency:'EUR'}),false)
})
test('tour navigation and dismissal',async()=>{
 const finish=vi.fn(), user=userEvent.setup()
 render(<Tour finish={finish}/>)
 await user.click(button('Next tip'))
 expect(screen.getByText('Find your records')).toBeTruthy()
 await user.click(button('Skip tour'))
 expect(finish).toHaveBeenCalledOnce()
})
test('only dismisses the requested alert',async()=>{
 const dismiss=vi.fn()
 render(<Alerts alerts={[{id:'unique',createdAt:'2026-12-13T02:00:00Z'}]} dismiss={dismiss} timezone="Asia/Kolkata"/>)
 await userEvent.click(button('Dismiss'))
 expect(dismiss).toHaveBeenCalledWith('unique')
})
test('cancelled deletion sends no destructive request even with a valid confirmation',async()=>{
 const api=vi.fn().mockResolvedValue({enabled:true}),user=userEvent.setup()
 const confirm=vi.spyOn(window,'confirm').mockReturnValue(false)
 render(<Privacy api={api}/>)
 await user.click(button('Delete account'))
 await user.type(screen.getByLabelText('Current password'),'test password')
 await user.type(screen.getByLabelText('Authenticator or recovery code'),'123456')
 await user.type(screen.getByLabelText('Type DELETE to confirm'),'DELETE')
 await user.click(button('Permanently delete account'))
 await waitFor(()=>expect(confirm).toHaveBeenCalledOnce())
 expect(api).toHaveBeenCalledTimes(1)
})
