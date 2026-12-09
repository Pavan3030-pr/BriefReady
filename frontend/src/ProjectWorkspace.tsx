import {useState,useRef,useEffect,useMemo} from 'react';
import {projectApi,accountApi,type Project} from './projects';

function ReviewSummary({project}:{project:Pick<Project,'request'|'clarification'|'reviewState'>}){
 try {
  const state=JSON.parse(project.reviewState||'null'),d=state?.draft;
  if(!d||state.dirty||d.originalRequest!==project.request||d.clarification!==project.clarification)return <p className="tiny muted">No current generated review. Inspect the source before recording a decision.</p>;
  const quotes=(items:unknown):string[]=>Array.isArray(items)?items.slice(0,100).map(item=>typeof item?.quote==='string'?item.quote:'').filter(Boolean):[];
  const strings=(items:unknown):string[]=>Array.isArray(items)?items.slice(0,100).filter((item):item is string=>typeof item==='string'):[];
  const groups:[string,string[]][]=[['Confirmed requirements',quotes(d.confirmedRequirements)],['Unclear requirements',quotes(d.ambiguities)],['Deliverables',strings(d.deliverables)],['Client questions',strings(d.clientQuestions)]];
  return <section aria-label="Generated review snapshot"><p className="tiny">Generated review · human verification required</p>{groups.map(([label,items])=><div key={label}><strong>{label}</strong>{items.length?<ul>{items.map((item,i)=><li key={i}>{item}</li>)}</ul>:<p className="tiny muted">None recorded</p>}</div>)}<p>Open conflicts: {Array.isArray(d.conflicts)?d.conflicts.length:'Unknown'}</p></section>;
 }catch{return <p>Review snapshot unavailable.</p>}
}
function readiness(p:Project):string {
 try {const state=JSON.parse(p.reviewState||'null');const d=state?.draft;if(!d)return 'Review not generated';if(d.originalRequest!==p.request||d.clarification!==p.clarification||state.dirty)return 'Review needs updating';const count=d.decisionGate?.unresolved;if(!Number.isInteger(count)||count<0)return 'Review status unavailable';return count+' open findings · '+(count===0?'Human review required':'Clarification required');}catch{return 'Review status unavailable';}
}
export function ProjectWorkspace({request,clarification,reviewState,onOpen,disabled,editorEpoch}:{editorEpoch:number;request:string;clarification:string;reviewState:string;onOpen:(p:Project)=>void;disabled:boolean}){
 const [key,setKey]=useState(''),[connected,setConnected]=useState(false),[items,setItems]=useState<Project[]>([]);
 const [archived,setArchived]=useState(false),[query,setQuery]=useState(''),[sort,setSort]=useState('recent'),[name,setName]=useState('');
 const [active,setActive]=useState<Project|null>(null),[busy,setBusy]=useState(false),[message,setMessage]=useState('');
 const [page,setPage]=useState(0),[more,setMore]=useState(false);
 const [history,setHistory]=useState<Project[]>([]),[historyId,setHistoryId]=useState('');
 const [inbox,setInbox]=useState<{projectId:string;version:number;name:string;request:string;clarification:string;reviewState:string}[]>([]);
 const [members,setMembers]=useState<{id:string;email:string}[]>([]),[votes,setVotes]=useState<{version:number;reviewerId:string;decision:string;comment:string;decidedAt:string}[]>([]),[sharing,setSharing]=useState('');
 const lock=useRef(false);
 const [email,setEmail]=useState(''),[password,setPassword]=useState('');
 async function run(action:()=>Promise<void>){if(lock.current)return;lock.current=true;setBusy(true);setMessage('');try{await action()}catch(e){setMessage(e instanceof Error?e.message:'Project operation failed.')}finally{lock.current=false;setBusy(false)}}
 async function refresh(a=archived,p=page){const result=await projectApi<Project[]>(key,'?archived='+a+'&limit=50&offset='+(p*50));setItems(result);setMore(result.length===50);setPage(p)}
 async function update(p:Project,changes:Partial<Pick<Project,'name'|'request'|'clarification'|'archived'|'reviewState'>>){return projectApi<Project>(key,'/'+p.id,'PUT',{name:p.name,request:p.request,clarification:p.clarification,archived:p.archived,version:p.version,reviewState:p.reviewState,...changes})}
 const blocked=busy||disabled;
 const [autosave,setAutosave]=useState(false);
 const [selectionEpoch,setSelectionEpoch]=useState(editorEpoch);
 const currentEpoch=useRef(editorEpoch);
 useEffect(()=>{currentEpoch.current=editorEpoch;},[editorEpoch]);
 useEffect(()=>{setAutosave(false);setActive(null);},[editorEpoch]);
 useEffect(()=>{if(selectionEpoch!==editorEpoch||!autosave||!connected||!active||active.archived||blocked|| (active.request===request&&active.clarification===clarification&&active.reviewState===reviewState))return;const timer=setTimeout(()=>{void run(async()=>{try{const next=await update(active,{request,clarification,reviewState});if(currentEpoch.current===editorEpoch)setActive(next);setItems(old=>old.map(p=>p.id===next.id?next:p));setMessage('Autosaved.')}catch(e){setAutosave(false);throw e}})},1800);return()=>clearTimeout(timer)},[selectionEpoch,editorEpoch,autosave,connected,active,blocked,request,clarification,reviewState]);
 const visible=useMemo(()=>items.filter(p=>p.name.toLowerCase().includes(query.toLowerCase())).sort((a,b)=>sort==='name'?a.name.localeCompare(b.name):b.updatedAt.localeCompare(a.updatedAt)),[items,query,sort]);
 const readinessById=useMemo(()=>new Map(items.map(p=>[p.id,readiness(p)])),[items]);
 return <details className="checkpoint-panel project-workspace"><summary>Saved projects</summary>
 <p className="tiny muted">Private workspace. Saving stores your source and review state. Only explicitly added reviewers can access shared revisions.</p>
 {!connected?<form onSubmit={e=>{e.preventDefault();void run(async()=>{const session=await accountApi('login',email,password);if(!session?.token)throw new Error('Login failed');const result=await projectApi<Project[]>(session.token,'?archived=false&limit=50&offset=0');setKey(session.token);setPassword('');setItems(result);setMore(result.length===50);setConnected(true)})}}>
 <label htmlFor="project-email">Email</label><input id="project-email" type="email" autoComplete="username" value={email} onChange={e=>setEmail(e.target.value)} required/><label htmlFor="project-key">Password</label><input id="project-key" type="password" autoComplete="current-password" value={password} onChange={e=>setPassword(e.target.value)} minLength={12} maxLength={128} required/><button type="button" className="button secondary small" disabled={blocked||!email||password.length<12} onClick={()=>void run(async()=>{await accountApi("register",email,password);setMessage("Registration request completed. Sign in to continue.")})}>Register</button>
 <button className="button secondary small" disabled={blocked||!email||password.length<12}>Sign in</button></form>:<>
 <button className="button secondary small" disabled={blocked} onClick={()=>void run(async()=>{await accountApi('logout','','',key);setAutosave(false);setConnected(false);setKey('');setItems([]);setInbox([]);setMembers([]);setVotes([]);setSharing('');setHistory([]);setHistoryId('');setActive(null);setName('');setQuery('');setArchived(false);setPage(0);setMessage('')})}>Sign out</button>
 <button className="button secondary small" disabled={blocked} onClick={()=>void run(async()=>{setInbox(await projectApi<typeof inbox>(key,'/review-inbox'))})}>Review inbox</button>
 {inbox.map(r=><article key={r.projectId} className="finding project-card"><div className="finding-body"><strong>{r.name} · revision {r.version}</strong><p>{r.request}</p><p>{r.clarification}</p><ReviewSummary project={r}/>{(['APPROVED','REJECTED'] as const).map(decision=><button key={decision} className="button secondary small" disabled={blocked} onClick={()=>{const comment=window.prompt('Review comment (optional)');if(comment===null)return;void run(async()=>{await projectApi<void>(key,'/'+r.projectId+'/decisions','POST',{version:r.version,decision,comment});setMessage('Decision recorded for revision '+r.version)})}}>{decision==='APPROVED'?'Approve revision':'Reject revision'}</button>)}</div></article>)}
 <form onSubmit={e=>{e.preventDefault();void run(async()=>{const saved=await projectApi<Project>(key,'','POST',{name:name.trim(),request,clarification,reviewState});setAutosave(false);if(currentEpoch.current===editorEpoch){setSelectionEpoch(editorEpoch);setActive(saved);}setName('');setArchived(false);await refresh(false,0);setMessage('Project source saved.')})}}>
 <label htmlFor="project-name">New project name</label><input id="project-name" value={name} maxLength={120} onChange={e=>setName(e.target.value)} required/>
 <button className="button primary small" disabled={blocked||!name.trim()}>Create from current source</button></form>
 {active&&selectionEpoch===editorEpoch&&<div className="project-selection"><strong>Selected: {active.name}</strong><label><input type="checkbox" checked={autosave} disabled={blocked||active.archived} onChange={e=>setAutosave(e.target.checked)}/> Autosave selected project</label><button className="button secondary small" disabled={blocked||active.archived} onClick={()=>void run(async()=>{const p=await update(active,{request,clarification,reviewState});setActive(p);await refresh();setMessage('Project source saved.')})}>Save current source</button></div>}
 <label><input type="checkbox" checked={archived} disabled={blocked} onChange={e=>{const a=e.target.checked;void run(async()=>{await refresh(a,0);setArchived(a)})}}/> Show archived</label>
 <label htmlFor="project-search">Search current page</label><input id="project-search" value={query} onChange={e=>setQuery(e.target.value)}/>
 <label htmlFor="project-sort">Sort current page</label><select id="project-sort" value={sort} onChange={e=>setSort(e.target.value)}><option value="recent">Recently updated</option><option value="name">Name</option></select>
 {visible.length===0&&<p>No matching projects.</p>}
 {visible.map(p=><article className="finding project-card" key={p.id}><div className="finding-body"><strong>{p.name}</strong><p className="tiny muted">Revision {p.version} · {p.request.trim()?'Source saved':'Empty source'}</p><p className="tiny">{readinessById.get(p.id)}</p>
 <button className="button secondary small" disabled={blocked} onClick={()=>void run(async()=>{const fresh=await projectApi<Project>(key,'/'+p.id);if(currentEpoch.current!==editorEpoch)return;if(!window.confirm('Replace current editor source? Unsaved changes will be replaced by the saved project.'))return;setAutosave(false);onOpen(fresh);setSelectionEpoch(editorEpoch);setActive(fresh)})}>Open</button>
 <button className="button secondary small" disabled={blocked} onClick={()=>void run(async()=>{setMembers(await projectApi<typeof members>(key,'/'+p.id+'/members'));setVotes(await projectApi<typeof votes>(key,'/'+p.id+'/decisions'));setSharing(p.id)})}>Reviewers and decisions</button>
 {sharing===p.id&&<div className="project-subpanel"><button className="button secondary small" disabled={blocked} onClick={()=>{const email=window.prompt('Registered reviewer email');if(email)void run(async()=>{await projectApi<void>(key,'/'+p.id+'/members','POST',{email});setMembers(await projectApi<typeof members>(key,'/'+p.id+'/members'))})}}>Add reviewer</button>{members.map(m=><p key={m.id}>{m.email} <button className="button secondary small" disabled={blocked} onClick={()=>void run(async()=>{await projectApi<void>(key,'/'+p.id+'/members/'+m.id,'DELETE');setMembers(await projectApi<typeof members>(key,'/'+p.id+'/members'))})}>Revoke</button></p>)}{votes.map(v=><p key={v.version+v.reviewerId}>Revision {v.version}: {v.decision} ({v.version===p.version?'current revision':'historical'}) — {v.comment}</p>)}</div>}
 <button className="button secondary small" disabled={blocked} onClick={()=>void run(async()=>{setHistory(await projectApi<Project[]>(key,'/'+p.id+'/history?limit=10'));setHistoryId(p.id)})}>History</button>
 {historyId===p.id&&<div className="project-subpanel">{history.map(v=><div key={v.version}><span>Revision {v.version} · {new Date(v.updatedAt).toLocaleString()}</span> <button className="button secondary small" disabled={blocked||p.archived} onClick={()=>void run(async()=>{if(!window.confirm('Restore this revision as a new saved revision?'))return;const next=await update(p,{name:v.name,request:v.request,clarification:v.clarification,reviewState:v.reviewState});setAutosave(false);onOpen(next);setSelectionEpoch(editorEpoch);setActive(next);setHistory([]);setHistoryId('');await refresh()})}>Restore revision</button></div>)}</div>}
 <button className="button secondary small" disabled={blocked} onClick={()=>{const n=window.prompt('Project name',p.name);if(n?.trim())void run(async()=>{const next=await update(p,{name:n.trim()});if(active?.id===p.id)setActive(next);await refresh()})}}>Rename</button>
 <button className="button secondary small" disabled={blocked} onClick={()=>void run(async()=>{const next=await update(p,{archived:!p.archived});if(active?.id===p.id)setActive(next);await refresh()})}>{p.archived?'Restore':'Archive'}</button>
 <button className="button secondary small" disabled={blocked} onClick={()=>{if(window.confirm('Permanently delete this saved project?'))void run(async()=>{await projectApi<void>(key,'/'+p.id+'?version='+p.version,'DELETE');if(active?.id===p.id)setActive(null);await refresh()})}}>Delete</button></div></article>)}
 <button className="button secondary small" disabled={blocked||page===0} onClick={()=>void run(()=>refresh(archived,page-1))}>Previous page</button>
 <button className="button secondary small" disabled={blocked||!more} onClick={()=>void run(()=>refresh(archived,page+1))}>Next page</button>
 </>}
 <p role="status" className="tiny">{busy?'Working…':message}</p>
 </details>
}
