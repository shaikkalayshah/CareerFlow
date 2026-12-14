import React from 'react'
import {afterEach,expect,test,vi} from 'vitest'
import {render,screen,cleanup,fireEvent} from '@testing-library/react'
import {Matcher,CreateResume} from './Resumes'

HTMLDialogElement.prototype.showModal=function(){this.open=true}
HTMLDialogElement.prototype.close=function(){this.open=false}
afterEach(cleanup)

test('alignment displays missing terms and clears outdated results',async()=>{
 const api=vi.fn().mockResolvedValue({score:50,matched:['SQL'],missing:['Java'],readable:true})
 const report=vi.fn()
 render(<Matcher api={api} row={{label:'Trial',id:'abc'}} report={report} initial="SQL,Java"/>)
 fireEvent.click(screen.getByText('Check alignment'))
 await screen.findByText('50% alignment')
 expect(api).toHaveBeenCalledWith('/resumes/abc/match','POST',{keywords:'SQL,Java'})
 expect(screen.getByText('Java')).toBeTruthy()
 fireEvent.change(screen.getByLabelText('Required keywords'),{target:{value:'Golang'}})
 expect(screen.queryByText('50% alignment')).toBeNull()
})
test('no extracted text does not imply missing skills',async()=>{
 const api=vi.fn().mockResolvedValue({score:null,readable:false,missing:[],matched:[]})
 render(<Matcher api={api} row={{label:'Scan',id:'abc'}} report={vi.fn()}/>)
 fireEvent.click(screen.getByText('Check alignment'))
 await screen.findByText('Score unavailable')
 expect(screen.queryByText('Missing keywords')).toBeNull()
})
test('builder keeps entered data when a label already exists',async()=>{
 const api=vi.fn().mockRejectedValue({status:409})
 render(<CreateResume build api={api} collection="Backend" collections={[]}/>)
 fireEvent.change(screen.getByLabelText('Version label'),{target:{value:'Backend v1'}})
 fireEvent.change(screen.getByLabelText('Full name'),{target:{value:'Fictional test'}})
 fireEvent.change(screen.getByLabelText('Contact line'),{target:{value:'test@example.test'}})
 fireEvent.click(screen.getByText('Create PDF'))
 await screen.findByText(/That version label already/)
 expect(screen.getByLabelText('Full name').value).toBe('Fictional test')
})
