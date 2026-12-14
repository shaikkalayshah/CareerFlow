import React from 'react'
import {afterEach,expect,test,vi} from 'vitest'
import {cleanup,fireEvent,render,screen,waitFor} from '@testing-library/react'
import {Aptitude,PracticeCard,Result} from './PracticeDialogs'
import Preparation from './Preparation'
HTMLDialogElement.prototype.showModal=function(){this.open=true}
HTMLDialogElement.prototype.close=function(){this.open=false}
afterEach(cleanup)
const items=[{number:1,prompt:'First prompt',choices:['Alpha','Beta','Gamma','Delta']},
 {number:2,prompt:'Second prompt',choices:['Red','Blue','Green','Yellow']}]
const exam={title:'Colours',id:'colors'}
const click=text=>fireEvent.click(screen.getByText(text))

test('private reviews require a response and an explicit self-rating',async()=>{
 const api=vi.fn().mockResolvedValue(null),done=vi.fn()
 render(<PracticeCard item={{topic:'React',id:5,category:'Technical',state:'New',guidance:'Example'}} api={api} done={done}/>)
 expect(screen.getByText('Save answer').disabled).toBe(true)
 fireEvent.change(screen.getByLabelText('Your answer'),{target:{value:' My answer '}})
 click('Ready');click('Save answer')
 await waitFor(()=>expect(done).toHaveBeenCalled())
 expect(api).toHaveBeenCalledWith('/prep/questions/5','PUT',{answer:'My answer',state:'Ready'})
})
test('zero is a valid option and retries reuse the same submission key',async()=>{
 const api=vi.fn().mockRejectedValueOnce(Error('Offline')).mockResolvedValueOnce({score:50}),finished=vi.fn()
 render(<Aptitude test={exam} items={items} api={api} finished={finished}/>)
 expect(screen.getByText('Next question').disabled).toBe(true)
 click('Alpha');click('Next question');click('Blue');click('Previous')
 expect(screen.getByLabelText('Alpha').checked).toBe(true)
 click('Next question');click('Submit test')
 await screen.findByText('Offline')
 click('Submit test')
 await waitFor(()=>expect(finished).toHaveBeenCalledWith({score:50}))
 expect(api.mock.calls[0][2]).toEqual({answers:{1:0,2:1}})
 expect(api.mock.calls[0][4]['Idempotency-Key']).toBeTruthy()
 expect(api.mock.calls[0][4]).toEqual(api.mock.calls[1][4])
})
test('review isolates mistakes and shows an explanation',()=>{
 const result={...exam,submittedAt:'2026-01-01T00:00Z',score:50,earned:1,possible:2,answers:{1:0,2:3},
  items:items.map(item=>({...item,solution:0,explanation:'Review the pattern.'}))}
 render(<Result result={result} zone="Asia/Kolkata"/>)
 click('Only missed questions')
 expect(screen.queryByText(/First prompt/)).toBeNull()
 expect(screen.getByText('Correct answer · Red')).toBeTruthy()
 expect(screen.getByText('Review the pattern.')).toBeTruthy()
})
test('active tab and clear filters preserve the visible question bank',async()=>{
 const api=vi.fn(async url=>url.endsWith('summary')?{total:1,ready:0,practiced:0,topics:[],tracks:[],tests:[]}:
  {total:1,items:[{id:1,prompt:'Why use stable keys?',state:'New',category:'Technical',topic:'React'}]})
 render(<Preparation api={api} me={{}} refresh={1}/>)
 await screen.findByText('Why use stable keys?')
 click('Technical');click('Clear filters')
 expect(screen.getByText('Why use stable keys?')).toBeTruthy()
})
