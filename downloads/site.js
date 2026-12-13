const $ = selector => document.querySelector(selector);
for(const [name,value,percent,color] of [
 ['Outdoor','14.2 °C',49,'#ffb56f'],['Humidity','76 %',76,'#72ccff'],
 ['Wind','13.4 km/h',14,'#6dead0'],['Pressure','1014 hPa',64,'#b8afff'],
 ['Rain today','2.8 mm',6,'#7bb6ff'],['Solar','384 W/m²',32,'#ffd466']
]){
 const meter=document.createElement('div');
 meter.style.setProperty('--tone',color);
 meter.innerHTML=`${name}<svg viewBox="0 0 100 55" aria-hidden="true"><path d="M6 49A44 44 0 0 1 94 49" fill="none" stroke="#415470" stroke-width="8"/><path d="M6 49A44 44 0 0 1 94 49" fill="none" stroke="currentColor" stroke-width="8" stroke-linecap="round" pathLength="100" stroke-dasharray="${percent} 100"/></svg><strong>${value}</strong>`;
 $('#meters').append(meter);
}
fetch('latest.json',{cache:'no-store'}).then(r=>r.json()).then(m=>{
 if(!/^\d+\.\d+\.\d+$/.test(m.version))return;
 $('#download').href='Ecowitt-'+m.version+'.apk';
 $('#meta').textContent='Version '+m.version+' · '+(m.bytes/1e6).toFixed(2)+' MB · Android 7.0+';
 $('#hash').textContent=m.sha256;
}).catch(()=>{});
async function submit(body,button,result){
 button.disabled=true;
 result.textContent='Please wait…';
 try{
  const r=await fetch('/api/weather-beta',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
  if(!r.ok){result.textContent=r.status===429?'Please try again in 10 minutes.':r.status===422?'Check your email address.':'Please try again later.';return;}
  const data=await r.json();
  if(!data.ok)throw Error();
  if(body.request){
   result.textContent='Your request has been recorded for the site operator.';
   $('#rights').reset();
  }else if(body.withdraw){
   result.textContent='Any registration linked to this code has been removed.';
   button.hidden=true;
  }else{
   $('#join').reset();
   result.textContent='Request received. Invitations will be emailed when the test is available. For a new signup, bookmark the private link below. If you signed up before, your original link still applies.';
   $('#removal').href='#withdraw='+data.key;
   $('#removal').hidden=false;
  }
 }catch{result.textContent='Unable to reach the server. Please try again.'}
 finally{button.disabled=false;}
}
$('#join').onsubmit=e=>{
 e.preventDefault();
 submit({email:$('#email').value,consent:$('.check input').checked,website:$('[name=website]').value},$('#join button'),$('output'));
};
function route(){
 const match=location.hash.match(/^#withdraw=([\w-]{43})$/);
 $('#leave').hidden=!match;
 $('#join').hidden=!!match;
 if(match){
  $('#leave').scrollIntoView();
  $('#leave button').onclick=()=>submit({withdraw:match[1]},$('#leave button'),$('#leave p'));
 }
}
window.addEventListener('hashchange',route);
route();

$('#rights').onsubmit=e=>{
 e.preventDefault();
 submit({email:$('#rights input').value,request:$('#rights select').value},$('#rights button'),$('#rights output'));
};
