import React from 'react'
import {afterEach,expect,test,vi} from 'vitest'
import {cleanup,fireEvent,render,screen,waitFor} from '@testing-library/react'
import {OfferEditor,Salary,Weights,Comparison} from './OfferDialogs'
import {annual,amountInput,criteria,mark} from './offerMath'
import Analytics from './Analytics'
HTMLDialogElement.prototype.showModal=function(){this.open=true}
HTMLDialogElement.prototype.close=function(){this.open=false}
afterEach(cleanup)
const fill=(name,value)=>fireEvent.change(document.querySelector('[name="'+name+'"]'),{target:{value}})
const click=text=>fireEvent.click(screen.getByText(text))
test('LPA and rupees preserve fractional units, unknowns and zero',()=>{
 expect(annual('6.75',true)).toBe(675000)
 expect(annual(amountInput(564321.49,true),true)).toBe(564321.49)
 expect(annual('',true)).toBeNull()
 expect(annual('0',false)).toBe(0)
 expect(mark(null)).toBe('Unrated')
})
test('editor sends annual amounts and only explicit ratings',async()=>{
 const api=vi.fn().mockResolvedValue({}),done=vi.fn()
 render(<OfferEditor record={{}} api={api} done={done} currency="INR"/>)
 fill('company','Cedar');fill('title','Analyst');fill('units','LPA')
 fill('base','6');fill('ctc','5')
 click('Save offer')
 expect(screen.getByRole('alert').textContent).toContain('CTC')
 expect(api).not.toHaveBeenCalled()
 fill('ctc','7.5');fill('growth','4');click('Save offer')
 await waitFor(()=>expect(done).toHaveBeenCalled())
 const data=api.mock.calls[0][2]
 expect(data).toMatchObject({base:600000,ctc:750000,deductions:null,bonus:null})
 expect(data.ratings).toEqual({growth:4})
})
test('calculator rejects excessive deductions and clears stale estimates',async()=>{
 const api=vi.fn().mockResolvedValue({currency:'USD',annual:54000,monthly:4500})
 render(<Salary api={api} currency="USD"/>)
 fill('base','60000');fill('deductions','70000');click('Estimate take-home')
 expect(api).not.toHaveBeenCalled()
 fill('deductions','6000');click('Estimate take-home')
 await screen.findByText(/estimated per month/)
 fill('base','50000')
 expect(screen.queryByText(/estimated per month/)).toBeNull()
})
test('weights cannot all be zero',()=>{
 render(<Weights weights={Object.fromEntries(Object.keys(criteria).map(k=>[k,0]))}/>)
 expect(screen.getByText('Save weights').disabled).toBe(true)
 fill('growth','50')
 expect(screen.getByText('Save weights').disabled).toBe(false)
})
test('comparison keeps currency codes and handles missing scores',()=>{
 const items=['EUR','GBP'].map(currency=>({currency,id:currency,company:'Test',title:'Role',ctc:50000,base:43000,ratings:{}}))
 render(<Comparison data={{items,weights:{}}}/>)
 expect(screen.getByText(/EUR.*50,000/)).toBeTruthy()
 expect(screen.getByText(/GBP.*50,000/)).toBeTruthy()
 expect(screen.getAllByText('Unrated')).toHaveLength(2)
})
test('analytics blocks an inverted submission range',async()=>{
 const api=vi.fn()
 render(<Analytics api={api} refresh={0}/>)
 fireEvent.change(screen.getByLabelText('Submitted from'),{target:{value:'2026-02-15'}})
 fireEvent.change(screen.getByLabelText('Submitted through'),{target:{value:'2026-02-14'}})
 expect(screen.getByRole('alert').textContent).toContain('end date')
 expect(api).not.toHaveBeenCalled()
})
