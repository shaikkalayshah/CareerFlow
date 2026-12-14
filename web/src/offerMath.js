export const criteria={pay:'Pay and compensation',growth:'Career growth',balance:'Work-life balance',location:'Location and relocation',reputation:'Company reputation',benefits:'Benefits and bonuses',security:'Job security',role:'Technology and role fit'}
export function money(value,currency){
 if(value==null)return '—'
 return new Intl.NumberFormat(currency==='INR'?'en-IN':'en-GB',{style:'currency',currency,currencyDisplay:currency==='INR'?'symbol':'code',minimumFractionDigits:0,maximumFractionDigits:2}).format(value)
}
export function annual(value,lpa){
 if(value==null||value==='')return null
 return Math.round(Number(value)*(lpa?10000000:100))/100
}
export function amountInput(value,lpa){
 return value==null?'':lpa?Number((value/100000).toFixed(7)):value
}
export function mark(score){return score==null?'Unrated':score+' / 100'}
