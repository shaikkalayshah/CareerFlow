import React from 'react'
export function Summit(){return <svg className="summit" aria-hidden="true" viewBox="0 0 400 150" preserveAspectRatio="none">
<defs><linearGradient id="hill" x2="1" y2=".3"><stop stopColor="#a6e9cb"/><stop offset="1" stopColor="#38af8f"/></linearGradient></defs>
<circle cx="305" cy="64" r="48" fill="#fff" opacity=".55"/>
<path fill="#c7efdf" d="M0 96Q60 50 130 85T285 78Q340 45 400 52V150H0"/>
<path fill="#8ddbc0" d="M0 120Q90 65 190 99T400 64V150H0"/>
<path fill="url(#hill)" d="M0 125C145 155 232 36 308 45Q340 48 400 85V150H0"/>
<path fill="#25997d" d="M0 110Q62 91 173 131T400 98V150H0"/>
<path fill="#077965" d="M120 150Q290 134 400 86V150"/>
<path d="M70 146C142 97 264 126 234 101S252 75 300 49" fill="none" stroke="#fff" strokeWidth="2.6" strokeDasharray="5 5"/>
<path d="M301 48V6" stroke="#135345" strokeWidth="3"/><path d="M302 7C315 0 325 16 341 7V28C326 38 317 20 302 29Z" fill="#008664"/>
{[24,51,360,380,392,100].map((x,i)=><path key={x} transform={'translate('+x+' '+[106,116,117,100,98,123][i]+') scale('+(i%2?1:.7)+')'} fill="#126956" d="M0 2V-13H-10L-4-24H-8L0-42L9-24H5L11-13H2V2Z"/>)}
</svg>}
export function Trend({color,index}){return <svg className="trend" viewBox="0 0 100 42" aria-hidden="true"><defs><linearGradient id={'c'+index} x2="0" y2="1"><stop stopColor={color} stopOpacity=".24"/><stop offset="1" stopColor={color} stopOpacity="0"/></linearGradient></defs>{[0,1].map(x=>{const path=['M1 33L13 26L22 29L37 17L49 22L63 12L73 16L86 6L98 3','M1 34L14 22L25 26L38 12L50 20L63 17L72 22L83 11L98 6','M1 32L13 28L23 29L37 16L50 20L65 9L78 16L89 12L98 4','M1 34L12 30L26 31L36 22L48 25L62 14L73 19L88 6L98 7'][index];return <path key={x} d={path+(x?'':'V42H1Z')} stroke={x?color:'none'} strokeWidth="2.4" strokeLinejoin="round" fill={x?'none':'url(#c'+index+')'}/>})}</svg>}
