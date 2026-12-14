import React from 'react'
import {afterEach,expect,test,vi} from 'vitest'
import {cleanup,render,screen,fireEvent} from '@testing-library/react'
import {localTime,shiftMonth,monthDays,countdown,calendarUrl} from './interviewDates'
import RoundEditor from './RoundEditor'
afterEach(cleanup)
test('midnight, leap day and year boundaries follow profile time',()=>{
 expect(localTime('2028-02-28T18:30:00Z','Asia/Kolkata')).toBe('2028-02-29T00:00')
 expect(monthDays('2028-02').at(-1)).toBe('2028-02-29')
 expect(monthDays('2026-12')[1]).toBe('2026-12-01')
 expect(shiftMonth('2026-12',1)).toBe('2027-01')
 expect(countdown('2026-12-15T00:00Z',Date.parse('2026-12-13T22:59Z'))).toBe('In 1d 1h 1m')
})
test('calendar draft omits notes and feedback and preserves UTC dates',()=>{
 const url=new URL(calendarUrl({company:'Cedar & Co',title:'Dev',kind:'HR interview',startsAt:'2031-01-01T02:30+05:30',duration:45,notes:'private',feedback:'private'}))
 expect(url.searchParams.get('dates')).toBe('20301231T210000Z/20301231T214500Z')
 expect(url.searchParams.get('text')).toContain('Cedar & Co')
 expect(url.href).not.toContain('private')
})
test('editor validates reminder leads before scheduling',async()=>{
 HTMLDialogElement.prototype.showModal=function(){this.open=true}
 HTMLDialogElement.prototype.close=function(){this.open=false}
 const api=vi.fn().mockResolvedValue({id:'round'}),done=vi.fn()
 render(<RoundEditor api={api} zone="Asia/Kolkata" date="2030-09-02" row={{applicationId:'job',company:'Cedar',title:'Dev'}} done={done}/>)
 const input=screen.getByLabelText(/In-app alerts/)
 fireEvent.change(input,{target:{value:'60,60'}})
 fireEvent.submit(input.form)
 expect(api).not.toHaveBeenCalled()
 fireEvent.change(input,{target:{value:'1440,60'}})
 fireEvent.submit(input.form)
 await vi.waitFor(()=>expect(done).toHaveBeenCalled())
 expect(api.mock.calls[0][2]).toMatchObject({applicationId:'job',leads:[1440,60],zone:'Asia/Kolkata',startsAt:'2030-09-02T10:00'})
})
