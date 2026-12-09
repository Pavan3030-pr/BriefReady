import {useState,useRef} from 'react';
import {projectApi,type Project} from './projects';

export function ProjectWorkspace({request,clarification,onOpen,disabled}:{request:string;clarification:string;onOpen:(p:Project)=>void;disabled:boolean}){
 const [key,setKey]=useState(''),[connected,setConnected]=useState(false),[items,setItems]=useState<Project[]>([]);
 const [archived,setArchived]=useState(false),[query,setQuery]=useState(''),[sort,setSort]=useState('recent'),[name,setName]=useState('');
 const [active,setActive]=useState<Project|null>(null),[busy,setBusy]=useState(false),[message,setMessage]=useState('');
 const [page,setPage]=useState(0),[more,setMore]=useState(false);
 const lock=useRef(false);
 async function run(action:()=>Promise<void>){if(lock.current)return;lock.current=true;setBusy(true);setMessage('');try{await action()}catch(e){setMessage(e instanceof Error?e.message:'Project operation failed.')}finally{lock.current=false;setBusy(false)}}
 async function refresh(a=archived,p=page){const result=await projectApi<Project[]>(key,'?archived='+a+'&limit=50&offset='+(p*50));setItems(result);setMore(result.length===50);setPage(p)}
 async function update(p:Project,changes:Partial<Pick<Project,'name'|'request'|'clarification'|'archived'>>){return projectApi<Project>(key,'/'+p.id,'PUT',{name:p.name,request:p.request,clarification:p.clarification,archived:p.archived,version:p.version,...changes})}
 const blocked=busy||disabled;
 const visible=items.filter(p=>p.name.toLowerCase().includes(query.toLowerCase())).sort((a,b)=>sort==='name'?a.name.localeCompare(b.name):b.updatedAt.localeCompare(a.updatedAt));
 return <details className="checkpoint-panel"><summary>Saved projects</summary>
 <p className="tiny muted">Optional private server workspace. Source text is stored only when you explicitly save. Generated findings are not stored yet.</p>
 {!connected?<form onSubmit={e=>{e.preventDefault();void run(async()=>{await refresh(false,0);setConnected(true)})}}>
 <label htmlFor="project-key">Workspace access key</label><input id="project-key" type="password" autoComplete="off" value={key} onChange={e=>setKey(e.target.value)} required/>
 <button className="button secondary small" disabled={blocked||!key}>Connect workspace</button></form>:<>
 <button className="button secondary small" disabled={blocked} onClick={()=>{setConnected(false);setKey('');setItems([]);setActive(null);setName('');setQuery('');setArchived(false);setPage(0);setMessage('')}}>Disconnect</button>
 <form onSubmit={e=>{e.preventDefault();void run(async()=>{const p=await projectApi<Project>(key,'','POST',{name:name.trim()});const saved=await update(p,{request,clarification});setActive(saved);setName('');setArchived(false);await refresh(false,0);setMessage('Project source saved.')})}}>
 <label htmlFor="project-name">New project name</label><input id="project-name" value={name} maxLength={120} onChange={e=>setName(e.target.value)} required/>
 <button className="button primary small" disabled={blocked||!name.trim()}>Create from current source</button></form>
 {active&&<div><strong>Selected: {active.name}</strong><button className="button secondary small" disabled={blocked||active.archived} onClick={()=>void run(async()=>{const p=await update(active,{request,clarification});setActive(p);await refresh();setMessage('Project source saved.')})}>Save current source</button></div>}
 <label><input type="checkbox" checked={archived} disabled={blocked} onChange={e=>{const a=e.target.checked;void run(async()=>{await refresh(a,0);setArchived(a)})}}/> Show archived</label>
 <label htmlFor="project-search">Search current page</label><input id="project-search" value={query} onChange={e=>setQuery(e.target.value)}/>
 <label htmlFor="project-sort">Sort current page</label><select id="project-sort" value={sort} onChange={e=>setSort(e.target.value)}><option value="recent">Recently updated</option><option value="name">Name</option></select>
 {visible.length===0&&<p>No matching projects.</p>}
 {visible.map(p=><article className="finding" key={p.id}><div className="finding-body"><strong>{p.name}</strong><p className="tiny muted">Revision {p.version} · {p.request.trim()?'Source saved':'Empty source'}</p>
 <button className="button secondary small" disabled={blocked} onClick={()=>void run(async()=>{const fresh=await projectApi<Project>(key,'/'+p.id);if(!window.confirm('Replace current editor source? Unsaved changes and generated findings will be cleared.'))return;onOpen(fresh);setActive(fresh)})}>Open</button>
 <button className="button secondary small" disabled={blocked} onClick={()=>{const n=window.prompt('Project name',p.name);if(n?.trim())void run(async()=>{const next=await update(p,{name:n.trim()});if(active?.id===p.id)setActive(next);await refresh()})}}>Rename</button>
 <button className="button secondary small" disabled={blocked} onClick={()=>void run(async()=>{const next=await update(p,{archived:!p.archived});if(active?.id===p.id)setActive(next);await refresh()})}>{p.archived?'Restore':'Archive'}</button>
 <button className="button secondary small" disabled={blocked} onClick={()=>{if(window.confirm('Permanently delete this saved project?'))void run(async()=>{await projectApi<void>(key,'/'+p.id+'?version='+p.version,'DELETE');if(active?.id===p.id)setActive(null);await refresh()})}}>Delete</button></div></article>)}
 <button className="button secondary small" disabled={blocked||page===0} onClick={()=>void run(()=>refresh(archived,page-1))}>Previous page</button>
 <button className="button secondary small" disabled={blocked||!more} onClick={()=>void run(()=>refresh(archived,page+1))}>Next page</button>
 </>}
 <p role="status" className="tiny">{busy?'Working…':message}</p>
 </details>
}
