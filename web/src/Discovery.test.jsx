import React from 'react'
import {afterEach,expect,test,vi} from 'vitest'
import {render,screen,cleanup,fireEvent} from '@testing-library/react'
import {Breakdown,draft,DailyJobs} from './Discovery'
afterEach(cleanup)
const row={id:'jobicy-120',company:'Test Studio',title:'Developer',type:'Full-Time',location:'India',level:'Junior',skills:'Java',source:'Jobicy',
 currency:'INR',salaryMax:750000,url:'https://jobicy.com/jobs/120-test',description:'Example',available:true,
 match:{score:45,coverage:60,points:{Skills:45,Role:0},matched:['java'],missing:[]}}
test('draft preserves provider attribution and starts unsubmitted',()=>{
 expect(draft(row)).toMatchObject({reference:row.id,companyName:row.company,status:'Saved',postingUrl:row.url,source:'Jobicy',salaryMax:750000})
 expect(draft({...row,currency:'CAD'})).not.toHaveProperty('salaryMax')
})
test('match breakdown distinguishes missing data from zero points',()=>{
 render(<Breakdown match={row.match}/>)
 expect(screen.getByText('0 / 15')).toBeTruthy()
 expect(screen.getByText('Unknown / 20')).toBeTruthy()
 expect(screen.getByText(/60 of 100/)).toBeTruthy()
})
test('dashboard keeps the original Jobicy link and dismisses the daily alert',async()=>{
 const api=vi.fn().mockResolvedValueOnce({items:[row],count:1}).mockResolvedValueOnce(null)
 const visit=vi.fn()
 render(<DailyJobs api={api} refresh={0} visit={visit}/>)
 expect((await screen.findByRole('link')).href).toBe(row.url)
 fireEvent.click(screen.getByText('Developer · Test Studio'))
 expect(visit).toHaveBeenCalledWith(row.id)
 fireEvent.click(screen.getByText('Dismiss job alert'))
 await vi.waitFor(()=>expect(screen.queryByText('Dismiss job alert')).toBeNull())
 expect(api).toHaveBeenCalledWith('/jobs/daily/read','POST')
})
