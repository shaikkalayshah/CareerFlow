import test from 'node:test'
import assert from 'node:assert/strict'
import {seed,metrics,weekly,statuses,date} from './model.mjs'
test('fixture totals',()=>assert.deepEqual(metrics(seed()),[48,29,6,2]))
test('empty',()=>assert.deepEqual(metrics([]),[0,0,0,0]))
test('unsubmitted save',()=>assert.equal(weekly([{day:date(),status:'Saved'}]),0))
test('unique statuses',()=>assert.equal(new Set(statuses).size,15))
test('past offer counted once',()=>assert.equal(metrics([{status:'Joined',day:date(),history:['Offer Received','Offer Received']}])[3],1))
