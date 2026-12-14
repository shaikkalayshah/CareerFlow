import React from 'react'
import {afterEach,expect,test,vi} from 'vitest'
import {cleanup,fireEvent,render,screen} from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import {Board} from './Tracker'
import {CsvImport} from './ApplicationEditor'
import {payload} from './pipeline'

afterEach(cleanup)
const row={id:'a',companyName:'Aster',jobTitle:'Developer',status:'Applied',priority:'High',revision:2}
test('board drop and keyboard selector request the same transition',async()=>{
 const move=vi.fn()
 const {container}=render(<Board rows={[row]} move={move}/>)
 const dataTransfer={getData:()=>row.id}
 fireEvent.drop(container.querySelectorAll('.lane')[5],{dataTransfer})
 await userEvent.selectOptions(screen.getByRole('combobox'),'Interview')
 expect(move.mock.calls).toEqual([[row,'Interview'],[row,'Interview']])
})
test('replacement bodies include editable fields and omit server metadata',()=>{
 const body=payload({...row,notes:' note ',sample:true,rating:'4'})
 expect(Object.keys(body)).toHaveLength(28)
 expect(body).toMatchObject({rating:4,notes:'note',resumeVersion:null,priority:'High'})
 for(const k of ['id','sample','revision'])expect(body).not.toHaveProperty(k)
})
test('CSV checks warnings before explicit confirmation and reuses the request key',async()=>{
 const proto=HTMLDialogElement.prototype
 proto.showModal=function(){this.open=true}
 proto.close=function(){this.open=false}
 const api=vi.fn().mockResolvedValueOnce({rows:1,errors:[],warnings:['Similar role']}).mockResolvedValueOnce({imported:1})
 const done=vi.fn()
 render(<CsvImport api={api} done={done}/>)
 await userEvent.upload(screen.getByLabelText('CSV file'),new File(['header'],'jobs.csv',{type:'text/csv'}))
 fireEvent.submit(screen.getByText('Check file').form)
 expect(done).not.toHaveBeenCalled()
 fireEvent.submit((await screen.findByText('Import including similar roles')).form)
 await vi.waitFor(()=>expect(done).toHaveBeenCalled())
 expect(done).toHaveBeenCalledWith(1)
 expect(api.mock.calls[0][0]).toContain('dryRun=true')
 expect(api.mock.calls[1][0]).toContain('dryRun=false&confirmDuplicate=true')
 expect(api.mock.calls[0][4]).toEqual(api.mock.calls[1][4])
})
