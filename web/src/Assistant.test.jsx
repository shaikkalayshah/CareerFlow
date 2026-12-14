import React from 'react'
import {afterEach,test,expect,vi} from 'vitest'
import {cleanup,fireEvent,render,screen,waitFor} from '@testing-library/react'
import Assistant from './Assistant'
import Recorder from './Recorder'

afterEach(()=>{cleanup();vi.unstubAllGlobals()})
const history={items:[],textLeft:20,voiceLeft:3}
const click=text=>fireEvent.click(screen.getByText(text))
const pick=async value=>fireEvent.change(await screen.findByLabelText('Coaching task'),{target:{value}})
test('private requests need consent and retries keep one key',async()=>{
 const api=vi.fn().mockResolvedValue(history)
 render(<Assistant api={api}/>)
 await pick('roadmap')
 click('Use profile role and skills')
 expect(screen.getByText('Get guidance').disabled).toBe(true)
 click('Allow CareerFlow to use these records for this request')
 api.mockRejectedValueOnce(Error('Offline'))
 click('Get guidance')
 await screen.findByText('Offline')
 api.mockResolvedValueOnce({id:'1',task:'roadmap',prompt:'',reply:'Four weeks'})
 click('Get guidance')
 await screen.findByText('Four weeks')
 const calls=api.mock.calls.filter(r=>r[1]==='POST')
 expect(calls).toHaveLength(2)
 expect(calls[0][2]).toMatchObject({useProfile:true,consent:true})
 expect(calls[0][4]['Idempotency-Key']).toBeTruthy()
 expect(calls[1][4]).toEqual(calls[0][4])
 click('New request')
 expect(screen.getByLabelText('Use profile role and skills').checked).toBe(false)
})
test('denied microphone does not consume a voice request',async()=>{
 const api=vi.fn().mockResolvedValue(history)
 vi.stubGlobal('MediaRecorder',class {})
 const getUserMedia=vi.fn().mockRejectedValue(Error())
 vi.stubGlobal('navigator',{mediaDevices:{getUserMedia}})
 render(<Assistant api={api}/>)
 await pick('voice')
 expect(getUserMedia).not.toHaveBeenCalled()
 click('Allow microphone and start')
 await screen.findByText(/Microphone unavailable/)
 expect(api).toHaveBeenCalledTimes(1)
})
test('leaving a question releases active audio tracks',async()=>{
 const stop=vi.fn()
 vi.stubGlobal('navigator',{mediaDevices:{getUserMedia:async()=>({getTracks:()=>[{stop}]})}})
 vi.stubGlobal('MediaRecorder',class {start(){this.state='recording'} stop(){this.state='inactive'}})
 const view=render(<Recorder/>)
 click('Record answer')
 await screen.findByText('Stop recording')
 view.unmount()
 expect(stop).toHaveBeenCalled()
})
