import React from 'react'
import {afterEach,expect,test,vi} from 'vitest'
import {cleanup,fireEvent,render,screen,waitFor} from '@testing-library/react'
import {Inbox} from './Inbox'
import Admin from './Admin'

afterEach(()=>{cleanup();vi.restoreAllMocks()})
const preferences={enabled:true,email:false,daily:true,weekly:true,hour:9,early:3,late:1,follow:7}
const props={me:{timezone:'Asia/Kolkata'},inbox:{preferences,items:[{id:'fake',body:'Reminder',mail_state:'off'}],unread:1,admin:false},reload:vi.fn()}
const click=text=>fireEvent.click(screen.getByText(text))
test('regular inbox hides administration and local-only preview when unavailable',async()=>{
 const api=vi.fn().mockResolvedValue(null)
 render(<Inbox {...props} api={api}/>)
 expect(screen.queryByText('Administration')).toBeNull()
 expect(screen.queryByText(/Save reminder previews/)).toBeNull()
 click('Mark read')
 await waitFor(()=>expect(api).toHaveBeenCalledWith('/notifications/fake/read','POST'))
})
test('reminder validation preserves schedule until the user saves',async()=>{
 const api=vi.fn().mockResolvedValue(null)
 render(<Inbox {...props} api={api}/>)
 const field=screen.getByLabelText(/First alert/)
 fireEvent.change(field,{target:{value:'1'}})
 click('Save preferences')
 expect(screen.getByRole('alert').textContent).toContain('first reminder')
 expect(api).not.toHaveBeenCalled()
 fireEvent.change(field,{target:{value:'5'}})
 click('Save preferences')
 await screen.findByText('Preferences saved.')
 expect(api).toHaveBeenCalledWith('/notifications/preferences','PUT',{...preferences,early:5})
})
test('suspension confirms before sending and administrators are protected',async()=>{
 const confirm=vi.spyOn(window,'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
 const api=vi.fn().mockResolvedValueOnce({api:{},limits:{},assistant:[]}).mockResolvedValue({items:[
  {id:'test',state:'ACTIVE',email:'member@example.test'},{id:'admin',state:'ACTIVE',email:'admin@example.test',protected_account:true}
 ]})
 render(<Admin api={api}/>)
 await screen.findByText('Service health')
 click('Users')
 await screen.findByText('member@example.test')
 expect(screen.getAllByText('Suspend')).toHaveLength(1)
 click('Suspend')
 expect(api).toHaveBeenCalledTimes(2)
 click('Suspend')
 await screen.findByText('Changes saved.')
 expect(confirm).toHaveBeenCalledTimes(2)
 expect(api).toHaveBeenCalledWith('/admin/suspend','POST',{id:'test'})
})
