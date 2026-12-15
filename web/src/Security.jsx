import React,{useState,useEffect} from 'react'

const names={google:'Google',github:'GitHub',linkedin:'LinkedIn'}

export function Providers({providers,signup=false}){
 if(!providers.length)return null
 const google=signup&&providers.includes('google')
 const linked=providers.filter(p=>!google||p!=='google')
 return <section className="provider-options">
  {google&&<>
   <a className="google-login" href="/oauth2/authorization/google">Continue with Google</a>
   <small>New Gmail and Google Workspace users can create an account here. Already registered by email? Sign in first, then link Google in Security.</small>
  </>}
  {!!linked.length&&<nav aria-label="Linked accounts">{linked.map(p=><a key={p} href={'/oauth2/authorization/'+p}>Sign in with linked {names[p]}</a>)}</nav>}
 </section>
}

export function CodeField(){
 return <label>Authenticator or recovery code<input name="code" required autoComplete="one-time-code" maxLength={24} pattern="[0-9]{6}|[a-f0-9]{24}" placeholder="6 digits or a single-use recovery code"/></label>
}
function Password(){
 return <label>Current CareerFlow password<input name="password" required type="password" autoComplete="current-password"/></label>
}

export default function Security({api,providers,back}){
 const [status,setStatus]=useState(null),[key,setKey]=useState(''),[codes,setCodes]=useState([])
 const [error,setError]=useState(''),[busy,setBusy]=useState(false)
 async function refresh(){setStatus(await api('/security'))}
 useEffect(()=>{refresh().catch(e=>setError(e.message))},[])
 function action(route){
  return async event=>{
   event.preventDefault()
   if(busy)return
   const form=event.currentTarget
   const data=Object.fromEntries(new FormData(form))
   setBusy(true);setError('')
   try{
    const result=await api('/security/'+route,'POST',data)
    form.reset()
    if(route.startsWith('link/')){location.assign('/oauth2/authorization/'+route.split('/')[1]);return}
    if(route==='enroll')setKey(result.key)
    if(route==='confirm'){setKey('');setCodes(result)}
    if(route==='disable'){setKey('');setCodes([])}
    await refresh()
   }catch(e){setError(e.message)}
   finally{setBusy(false)}
  }
 }
 return <>
 <h1>Account security</h1>
 <button onClick={back}>Back to workspace</button>
 {error&&<p role="alert">{error}</p>}
 {!status&&!error&&<p>Loading settings…</p>}
 {status&&<>
 <h2>Two-factor authentication</h2>
 {codes.length>0?<section><h2>Save your recovery codes now</h2><p>Store these privately. Each code works once. You won’t see the list again.</p>
 <ul>{codes.map(c=><li key={c}><code>{c}</code></li>)}</ul><button onClick={()=>setCodes([])}>I saved my codes</button></section>:
 status.enabled?<form onSubmit={action('disable')}><p>Enabled. To turn it off, enter your password and a fresh code. This signs out other sessions.</p><Password/><CodeField/><button disabled={busy}>Disable two-factor authentication</button></form>:
 !status.available?<p>Setup requires a server encryption key. See the project setup guide.</p>:
 key?<form onSubmit={action('confirm')}><p>In your authenticator app, add a time-based account named CareerFlow. Enter this private setup key manually within 10 minutes.</p><code>{key}</code>
 <label>Six-digit code<input name="code" autoComplete="one-time-code" inputMode="numeric" required pattern="[0-9]{6}"/></label>
 <button disabled={busy}>Confirm and sign out other sessions</button><button type="button" onClick={()=>setKey('')}>Cancel</button></form>:
 <form onSubmit={action('enroll')}><p>Use an authenticator app for an extra sign-in step. Keep the recovery codes in a safe place.</p><Password/><button disabled={busy}>Set up authenticator</button></form>}
 <h2>Connected accounts</h2>
 {!providers.length&&!status.linked.length&&<p>No sign-in providers are configured.</p>}
 {[...new Set([...providers,...status.linked])].map(provider=>{
  const linked=status.linked.includes(provider)
  return <form key={provider} onSubmit={action((linked?'unlink/':'link/')+provider)}>
   <h2>{names[provider]}</h2><p>{linked?'Connected. You can still sign in with your password.':'Continue to '+names[provider]+' to connect an account you control. You will sign in again after linking.'}</p>
   <Password/><button disabled={busy}>{linked?'Disconnect':'Connect'} {names[provider]}</button>
  </form>
 })}
 </>}
 </>
}
