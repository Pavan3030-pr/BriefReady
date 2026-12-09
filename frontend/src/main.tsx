import {StrictMode,useEffect,useMemo,useRef,useState} from 'react';
import type {FormEvent,ReactNode} from 'react';
import {createRoot} from 'react-dom/client';
import {flushSync} from 'react-dom';
import {generateBrief,type BriefDraft,type EvidenceItem,type Resolution,type ConflictChoice,type CriterionLink} from './api';
import {encodeCheckpoint,decodeCheckpoint,MAX_CHECKPOINT_BYTES,type SourceCheckpoint} from './checkpoint';
import {makeRevision,compareRevisions,REVISION_LIMIT,type ReviewRevision} from './revisions';
import './styles.css';
import {validateReview} from './reviewEvidence';
import {ProjectWorkspace} from './ProjectWorkspace';

const EXAMPLE='We need a customer portal. The portal must include a contact form. The portal must allow customers to download invoices. The portal must include login. The portal must not include login. Make it modern and fast. Budget is flexible. Deadline soon.';
const GITHUB='https://github.com/Pavan3030-pr/BriefReady';
type IconName='arrow'|'check'|'quote'|'warning'|'layers'|'copy'|'download'|'chevron'|'spark'|'link'|'file'|'lock';
function Icon({name,size=18}:{name:IconName;size?:number}){
 const paths:Record<IconName,ReactNode>={
 arrow:<><path d="M4 12h15"/><path d="m13 6 6 6-6 6"/></>,
 check:<path d="m5 12 4 4L19 6"/>,
 quote:<><path d="M4 6h6v6H7l-2 5M14 6h6v6h-3l-2 5"/></>,
 warning:<><path d="M12 3 2.7 20h18.6L12 3Z"/><path d="M12 9v5m0 3h.01"/></>,
 layers:<><path d="m12 3 9 5-9 5-9-5 9-5Zm-9 9 9 5 9-5M3 16l9 5 9-5"/></>,
 copy:<><rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V4H4v12h4"/></>,
 download:<><path d="M12 3v12m-5-5 5 5 5-5M4 17v4h16v-4"/></>,
 chevron:<path d="m9 5 7 7-7 7"/>,
 spark:<><path d="m12 3 2.5 6.5L21 12l-6.5 2.5L12 21l-2.5-6.5L3 12l6.5-2.5L12 3Z"/></>,
 link:<><path d="m10 14 4-4m-6 6-1 1a4 4 0 0 1-6-6l4-4a4 4 0 0 1 6 0m2 10a4 4 0 0 0 6 0l4-4a4 4 0 0 0-6-6l-1 1" transform="translate(1 0) scale(.92)"/></>,
 file:<><path d="M5 3h9l5 5v13H5zM14 3v6h5M8 13h8m-8 4h8"/></>,
 lock:<><rect x="5" y="10" width="14" height="11" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/></>
 };
 return <svg aria-hidden="true" width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round">{paths[name]}</svg>;
}
function Brand(){return <a className="brand" href="#home" aria-label="BriefReady home"><svg width="30" height="30" viewBox="0 0 32 32" aria-hidden="true"><rect width="32" height="32" rx="7" fill="#312b38"/><path d="M8 8h11l5 5v11H8z" fill="none" stroke="#f9f7f1" strokeWidth="1.8" strokeLinejoin="round"/><path d="M19 8v6h5M12 16h8m-8 4h5" stroke="#f9f7f1" strokeWidth="1.6" strokeLinecap="round"/><circle cx="23.5" cy="23.5" r="4.5" fill="#b3a4d4" stroke="#312b38" strokeWidth="1.4"/></svg><span>BriefReady<span className="brand-period">.</span></span></a>}

function SkipLink({target}:{target:string}){return <a className="skip-link" href={'#'+target} onClick={e=>{e.preventDefault();const node=document.getElementById(target);node?.focus();node?.scrollIntoView({block:'start'});}}>Skip to main content</a>}
function Landing(){
 const sample='The app must include a contact form. Make it modern. The app must include login. The app must not include login.';
 return <div className="landing" id="home"><SkipLink target="landing-main"/>
  <header className="site-header"><div className="site-nav"><Brand/><nav aria-label="Main navigation"><a href="#product">Product</a><a href="#method">How it works</a><a href={GITHUB} target="_blank" rel="noreferrer">Source code <span aria-hidden="true">↗</span></a></nav><a className="button primary small" href="#workspace">Open workspace <Icon name="arrow" size={15}/></a></div></header>
  <main className="marketing-main" id="landing-main" tabIndex={-1}>
   <section className="hero product-hero">
    <div className="product-intro">
     <p className="product-kicker">Project intake / scope review</p>
     <h1>Review client requests.</h1>
     <p className="product-lead">Make the scope clear before work begins.</p>
     <p className="product-description">Turn an informal client request into a structured project brief. Trace every requirement to its source, resolve open decisions and share a draft for approval.</p>
     <div className="product-actions"><a href="#workspace" className="button primary">Start a review <Icon name="arrow" size={16}/></a><a href="#method" className="button secondary">How it works</a></div>
     <p className="product-privacy"><Icon name="lock" size={15}/> No account required. AI review is optional.</p>
    </div>
    <section className="review-specimen" aria-label="Illustrative example of a BriefReady review">
     <div className="specimen-head"><div><p className="specimen-kicker">Worked example</p><h2>Customer portal</h2></div><span className="specimen-mode">Rule-based example</span></div>
     <div className="specimen-source"><h3>Original request</h3><p>{sample.slice(0,sample.indexOf('Make it modern.'))}<mark>Make it modern.</mark>{sample.slice(sample.indexOf('Make it modern.')+'Make it modern.'.length)}</p></div>
     <div className="specimen-result"><h3>Review outcome</h3><div className="specimen-row"><span className="specimen-label"><Icon name="check" size={16}/> Requirement</span><div><strong>Contact form</strong><p>Source: “The app must include a contact form.”</p></div></div><div className="specimen-row"><span className="specimen-label caution"><Icon name="quote" size={16}/> Ambiguity</span><div><strong>“Modern”</strong><p>Agree on a concrete design criterion.</p></div></div><div className="specimen-row"><span className="specimen-label caution"><Icon name="warning" size={16}/> Conflict</span><div><strong>Login required and prohibited</strong><p>Ask the client which statement takes precedence.</p></div></div></div>
     <div className="specimen-footer"><div><span className="specimen-kicker">DecisionGate</span><strong>Needs clarification</strong></div><span>Human review required</span></div>
    </section>
   </section>
   <section className="product-section" id="product"><div className="section-intro"><h2>Built for scope review</h2><p>Three checks keep the brief grounded in the client's actual words.</p></div><div className="feature-list">
    {[{icon:'quote' as const,name:'EvidenceLock',title:'Trace every requirement',text:'Inspect exact source excerpts instead of accepting unsupported claims. Keep the original request intact.'},{icon:'layers' as const,name:'ScopeConflict',title:'Identify competing requirements',text:'Review contradictions and record explicit client-selected resolutions.'},{icon:'lock' as const,name:'DecisionGate',title:'Resolve open decisions',text:'Prioritize commercial decisions, clarify uncertainty and require human review before work begins.'}].map(f=><article className="feature-row" key={f.name}><div className="feature-icon"><Icon name={f.icon} size={23}/></div><div><span className="feature-name">{f.name}</span><h3>{f.title}</h3><p>{f.text}</p></div></article>)}
   </div></section>
   <section className="method-section" id="method"><div className="section-intro"><h2>How it works</h2><p>Review, clarify and share a brief without losing the source.</p></div><div className="method-grid">{[{n:'01',t:'Paste the request',d:'Start with the client’s original message.'},{n:'02',t:'Review the findings',d:'Inspect requirements, conflicts and missing decisions.'},{n:'03',t:'Clarify and export',d:'Add client answers, review the changes and export a draft.'}].map(s=><article key={s.n}><span>{s.n}</span><h3>{s.t}</h3><p>{s.d}</p></article>)}</div></section>
  </main>
  <footer className="site-footer"><Brand/><span>Team TechGaint · CodeElitePune</span><a href={GITHUB} target="_blank" rel="noreferrer">GitHub ↗</a></footer>
 </div>;
}
type EvidenceKey='confirmedRequirements'|'ambiguities';
type TextKey='missingDecisions'|'deliverables'|'clientQuestions';
type SectionKey='confirmed'|'ambiguities'|'conflicts'|'decisions'|'deliverables'|'questions'|'resolved';
const sections:{key:SectionKey;label:string}[]=[{key:'confirmed',label:'Requirements'},{key:'ambiguities',label:'Ambiguities'},{key:'conflicts',label:'Conflicts'},{key:'decisions',label:'Decisions'},{key:'deliverables',label:'Deliverables'},{key:'questions',label:'Client questions'},{key:'resolved',label:'Clarifications'}];
function counts(d:BriefDraft|null):Record<SectionKey,number>{return {confirmed:d?.confirmedRequirements.length??0,ambiguities:d?.ambiguities.length??0,conflicts:d?.conflicts.length??0,decisions:d?.missingDecisions.length??0,deliverables:d?.deliverables.length??0,questions:d?.clientQuestions.length??0,resolved:(d?.resolvedAmbiguities.length??0)+(d?.resolvedConflicts.length??0)}}
const evidenceText=(i:EvidenceItem)=>i.source+' ['+i.start+'–'+i.end+']: “'+i.quote+'”';
function formatDraft(d:BriefDraft,checked:number[],dirty:boolean){
 const list=(items:string[])=>items.length?items.map(i=>'- '+i).join('\n'):'None identified in this draft.';
 const evidence=(items:EvidenceItem[])=>list(items.map(i=>i.text+'\n  Source: '+evidenceText(i)));
 const confirmed=d.confirmedRequirements.filter(i=>i.text===i.quote);
 const proposed=d.confirmedRequirements.filter(i=>i.text!==i.quote);
 const originalDeliverables=d.deliverables.map((text,i)=>({text,i,source:d.deliverableEvidence[i]}));
 const grounded=originalDeliverables.filter(x=>x.source&&x.text===x.source.quote);
 const proposedDeliverables=originalDeliverables.filter(x=>!x.source||x.text!==x.source.quote);
 const deliverableLine=(x:typeof originalDeliverables[number])=>(checked.includes(x.i)?'[x] ':'[ ] ')+x.text+(x.source?'\n  Original source (not proof of edited claim): '+evidenceText(x.source):'');

 return ['BRIEFREADY — PROJECT BRIEF','Review status: '+(dirty?'REVIEW_REQUIRED — draft edited':d.decisionGate.status)+' (generated analysis; human review required)'+(dirty?'\nDraft edited by reviewer; analysis has not been recalculated.':''),
 'Original request\n'+d.originalRequest,...(d.clarification?['Client clarification\n'+d.clarification]:[]),
 'Confirmed requirement candidates\n'+evidence(confirmed),'Reviewer-proposed requirements (unverified)\n'+evidence(proposed),'Ambiguities\n'+evidence(d.ambiguities),
 'Potential conflicts\n'+list(d.conflicts.map(i=>i.question+'\n  '+evidenceText(i.first)+'\n  '+evidenceText(i.second))),
 'Missing decisions\n'+list(d.missingDecisions),'Decision ledger\n'+list(d.decisionLedger.map(x=>x.priority+' / '+x.status+' — '+x.title+'\n  '+decisionRiskText(x)+'\n  Impact: '+x.impact+'\n  Question: '+x.question+(x.evidence.length?'\n  Evidence: '+x.evidence.map(evidenceText).join('; '):''))),
 'Confirmed deliverables\n'+list(grounded.map(deliverableLine)),'Reviewer-proposed deliverables (unverified)\n'+list(proposedDeliverables.map(deliverableLine)),
 'Suggested acceptance checks (client approval required)\n'+list(d.acceptanceChecks.map(x=>x.deliverable.quote+'\n  '+x.suggestedCheck+'\n  '+x.applicability+(x.linkedCriterion?'\n  Client-stated criterion: '+evidenceText(x.linkedCriterion):''))),'Client questions\n'+list(d.clientQuestions),
 'Resolved ambiguities (human linked)\n'+list(d.resolvedAmbiguities.map(x=>evidenceText(x.original)+'\n  Answer: '+evidenceText(x.answer))),
 'Resolved conflicts (human selected; original retained)\n'+list(d.resolvedConflicts.map(x=>'Retained: '+evidenceText(x.kept)+'\n  Superseded: '+evidenceText(x.superseded)+'\n  Client restatement: '+evidenceText(x.answer))), 'Resolution issues\n'+list(d.resolutionIssues),
 'Generation note\n'+d.generationNote].join('\n\n');
}
// RTF uses signed UTF-16 code units. Escape all user-controlled RTF syntax and
// serialize line breaks explicitly; no HTML, executable fields or remote resources.
function decisionCsv(d:BriefDraft){
 const cell=(value:string)=>'"'+(/^[\s\uFEFF]*[=+@-]|^[\t\r\n]/.test(value)?"'"+value:value).replace(/"/g,'""')+'"';
 const rows=[['Priority','Status','Decision','Impact','Question','Evidence','Review status'],...d.decisionLedger.map(x=>[x.priority,x.status,x.title,x.impact,x.question,x.evidence.map(evidenceText).join('; '),'Human review required'])];
 return '\uFEFF'+rows.map(row=>row.map(cell).join(',')).join('\r\n')+'\r\n';
}
function editableRtf(text:string){
 const encoded=text.replace(/\r\n?/g,'\n').split('').map(ch=>{
  if(ch==='\\'||ch==='{'||ch==='}')return '\\'+ch;
  if(ch==='\n')return '\\par\n';
  if(ch==='\t')return '\\tab ';
  const n=ch.charCodeAt(0);
  if(n<32)return '\\u'+n+'?';
  return n>126?'\\u'+(n>32767?n-65536:n)+'?':ch;
 }).join('');
 return '{\\rtf1\\ansi\\uc1\\deff0{\\fonttbl{\\f0 Arial;}}\\paperw11907\\paperh16840\\margl1020\\margr1020\\margt1020\\margb1020\\fs22\\pard\\sa100 '+encoded+'\\par}';
}
function decisionRiskText(decision:BriefDraft['decisionLedger'][number]){
 const risk=decision as typeof decision & {riskScore?:number;riskExplanation?:string};
 const score=risk.riskScore;
 if(typeof score!=='number'||!Number.isInteger(score)||score<0||score>100)return 'Risk score unavailable for this review.';
 return 'Risk score: '+score+'/100 (heuristic triage score, not a probability)'+(risk.riskExplanation?'\n  Risk explanation: '+risk.riskExplanation:'');
}
function DecisionRisk({decision}:{decision:BriefDraft['decisionLedger'][number]}){
 const risk=decision as typeof decision & {riskScore?:number;riskExplanation?:string};
 const score=risk.riskScore;
 if(typeof score!=='number'||!Number.isInteger(score)||score<0||score>100)return <p className="tiny muted">Risk score unavailable for this review.</p>;
 return <div className="decision-risk"><p className="tiny"><strong>Risk score: {score}/100</strong></p><meter min={0} max={100} value={score} aria-label={'Risk score for '+decision.title} style={{width:'100%',maxWidth:'16rem'}}/><p className="tiny muted">{risk.riskExplanation||'Heuristic triage score, not a probability.'}</p></div>;
}
function SourceHighlight({text,item}:{text:string;item:EvidenceItem}){
 if(text.slice(item.start,item.end)!==item.quote)return <p role="alert">Source evidence could not be verified. Regenerate the review.</p>;
 return <p>{text.slice(0,item.start)}<mark>{text.slice(item.start,item.end)}</mark>{text.slice(item.end)}</p>;
}
// Read-first finding. Edits are explicit proposals; Cancel never changes the draft.
function FindingEditor({label,value,disabled,onSave}:{label:string;value:string;disabled:boolean;onSave:(value:string)=>void}){
 const [editing,setEditing]=useState(false);
 const [buffer,setBuffer]=useState(value);
 const button=useRef<HTMLButtonElement>(null);
 const input=useRef<HTMLTextAreaElement>(null);
 useEffect(()=>{if(editing)input.current?.focus()},[editing]);
 function finish(save:boolean){
  if(save&&buffer.trim()&&buffer!==value)onSave(buffer);
  setEditing(false);
  requestAnimationFrame(()=>button.current?.focus());
 }
 return <div className="finding-editor">
  {editing?<div className="finding-edit-mode"><label className="tiny" htmlFor={'edit-'+label.replace(/ /g,'-')}>Edit wording</label><textarea id={'edit-'+label.replace(/ /g,'-')} ref={input} aria-label={label} className="edit-text" rows={Math.max(2,Math.min(6,Math.ceil(buffer.length/70)))} value={buffer} disabled={disabled} maxLength={12000} onChange={e=>setBuffer(e.target.value)} onKeyDown={e=>{if(e.key==='Escape'){e.preventDefault();finish(false)}}}/><div className="finding-edit-actions"><span className="tiny muted">Applied edits require review.</span><button type="button" className="button secondary small" onClick={()=>finish(false)}>Cancel</button><button type="button" className="button primary small" disabled={disabled||!buffer.trim()} onClick={()=>finish(true)}>Apply wording</button></div></div>:
   <div className="finding-read"><p data-testid={'finding-'+label} className="finding-text">{value}</p><button ref={button} type="button" className="finding-edit-button" aria-label={'Edit '+label} disabled={disabled} onClick={()=>{setBuffer(value);setEditing(true)}}>Edit</button></div>}
 </div>;
}
function Workspace(){
 const [request,setRequest]=useState(''),[clarification,setClarification]=useState(''),[allowAi,setAllowAi]=useState(false);
 const [draft,setDraft]=useState<BriefDraft|null>(null),[busy,setBusy]=useState(false),[error,setError]=useState(''),[notice,setNotice]=useState(''),[dirty,setDirty]=useState(false);
 const [selected,setSelected]=useState<EvidenceItem|null>(null),[active,setActive]=useState<SectionKey>('confirmed'),[checked,setChecked]=useState<number[]>([]),[links,setLinks]=useState<Resolution[]>([]);
 const [conflictChoices,setConflictChoices]=useState<ConflictChoice[]>([]),[criterionLinks,setCriterionLinks]=useState<CriterionLink[]>([]);
 const [exportFormat,setExportFormat]=useState<'txt'|'rtf'|'md'|'json'|'csv'>('txt');
 const [printContent,setPrintContent]=useState<string|null>(null);
 const [pendingCheckpoint,setPendingCheckpoint]=useState<SourceCheckpoint|null>(null);
 const [sourceExpanded,setSourceExpanded]=useState(false);
 const importSequence=useRef(0);
 const [history,setHistory]=useState<ReviewRevision[]>([]);
 const [baselineId,setBaselineId]=useState<number|null>(null);
 const revisionSequence=useRef(0);
 const latestRevision=history.at(-1);
 const baseline=history.find(r=>r.id===baselineId&&r.id!==latestRevision?.id)??history.at(-2);
 const revisionChanges=useMemo(()=>baseline&&latestRevision?compareRevisions(baseline,latestRevision):[],[baseline,latestRevision]);
 const savedReviewState=useMemo(()=>JSON.stringify({draft,dirty,checked,links,conflictChoices,criterionLinks}),[draft,dirty,checked,links,conflictChoices,criterionLinks]);
 const current=!!draft&&draft.originalRequest===request&&draft.clarification===clarification;
 const compactSource=current&&!sourceExpanded&&!busy;
 useEffect(()=>{const clear=()=>setPrintContent(null);window.addEventListener('afterprint',clear);return()=>window.removeEventListener('afterprint',clear)},[]);
 const c=useMemo(()=>counts(draft),[draft]);
 const requestInFlight=useRef(false);
 const inspector=useRef<HTMLDivElement>(null);
 const evidenceTrigger=useRef<HTMLButtonElement|null>(null);
 useEffect(()=>{if(selected){const panel=inspector.current;panel?.scrollIntoView({block:'nearest'});panel?.focus({preventScroll:true});const mark=panel?.querySelector('mark'),reading=mark?.parentElement;if(mark&&reading){const bounds=reading.getBoundingClientRect(),highlight=mark.getBoundingClientRect();if(highlight.top<bounds.top||highlight.bottom>bounds.bottom)reading.scrollTop+=highlight.top-bounds.top-18;}}},[selected]);
 const sourceChanged=(kind:'request'|'clarification',value:string)=>{
  kind==='request'?setRequest(value):setClarification(value);
  // Carry forward only previously validated links on exact, newline-separated append.
  // Edits to prior text invalidate offsets and require an explicit new selection.
  const unchangedOrAppend=(base:string,next:string)=>next===base||(next.startsWith(base)&&[10,13].includes(next.charCodeAt(base.length)));
  const nextRequest=kind==='request'?value:request,nextAnswer=kind==='clarification'?value:clarification;
  const safe=!!draft&&unchangedOrAppend(draft.originalRequest,nextRequest)&&unchangedOrAppend(draft.clarification,nextAnswer);
  // Derive retained links from the last server-validated draft, not intermediate
  // textarea events (paste/fill may clear the field before inserting the new value).
  setLinks(safe&&draft?draft.resolvedAmbiguities.map(r=>({requestStart:r.original.start,clarificationStart:r.answer.start})):[]);
  setConflictChoices([]);setCriterionLinks([]);
 };
 function clearHistory(){setHistory([]);setBaselineId(null);revisionSequence.current=0;}
 function clearCheckpoint(){importSequence.current++;setPendingCheckpoint(null);}
 function saveCheckpoint(){
  if(busy||!request.trim())return;
  const url=URL.createObjectURL(new Blob([encodeCheckpoint(request,clarification)],{type:'application/json;charset=utf-8'}));
  const a=document.createElement('a');a.href=url;a.download='briefready-source.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
  setNotice('Source checkpoint downloaded. Keep it private; it contains original client text.');setError('');
 }
 async function previewCheckpoint(file:File|undefined){
  clearCheckpoint();const sequence=importSequence.current;
  if(!file||busy)return;
  setError('');setNotice('');
  try{
   if(file.size>MAX_CHECKPOINT_BYTES)throw new Error('Source checkpoint exceeds 128 KiB.');
   const parsed=decodeCheckpoint(await file.text());
   if(sequence===importSequence.current)setPendingCheckpoint(parsed);
  }catch(err){if(sequence===importSequence.current)setError(err instanceof Error?err.message:'Unable to read source checkpoint.')}
 }
 const [editorEpoch,setEditorEpoch]=useState(0);
 function restoreCheckpoint(){
  if(!pendingCheckpoint||busy||requestInFlight.current)return;
  if((request||draft)&&!window.confirm('Replace the workspace with this checkpoint? Generated findings, reviewer edits, selections and AI consent will be cleared.'))return;
  setEditorEpoch(n=>n+1);clearHistory();setRequest(pendingCheckpoint.request);setClarification(pendingCheckpoint.clarification);setAllowAi(false);
  setDraft(null);setDirty(false);setSelected(null);setChecked([]);setLinks([]);setConflictChoices([]);setCriterionLinks([]);
  setActive('confirmed');setPrintContent(null);clearCheckpoint();setError('');
  setNotice('Source restored. Generate a fresh review when ready. External AI remains off.');
 }
 function loadExample(){if((request||draft)&&!window.confirm('Replace the current request and draft with the example?'))return;setEditorEpoch(n=>n+1);clearCheckpoint();clearHistory();setRequest(EXAMPLE);setClarification('');setDraft(null);setSelected(null);setLinks([]);setConflictChoices([]);setCriterionLinks([]);setChecked([]);setDirty(false);setError('');setNotice('Example loaded. Select Generate review to analyze it.');}
 function reset(){if((request||draft)&&!window.confirm('Clear this session and start a new brief?'))return;setEditorEpoch(n=>n+1);clearCheckpoint();clearHistory();setRequest('');setClarification('');setAllowAi(false);setDraft(null);setLinks([]);setConflictChoices([]);setCriterionLinks([]);setChecked([]);setSelected(null);setDirty(false);setError('');setNotice('');setActive('confirmed');}
 async function review(e?:FormEvent,choices=conflictChoices,criteria=criterionLinks){e?.preventDefault();if(!request.trim()||busy||requestInFlight.current)return;if((dirty||checked.length>0)&&!window.confirm('Regenerating replaces draft edits and checklist selections. Continue?'))return;
  requestInFlight.current=true;setBusy(true);setError('');setNotice('');
  try{const next=await generateBrief(request,clarification,allowAi,links,choices,criteria);const revision=makeRevision(++revisionSequence.current,next);setHistory(previous=>[...previous,revision].slice(-REVISION_LIMIT));setDraft(next);setSourceExpanded(false);setFocusResults(true);setDirty(false);setSelected(null);setChecked([]);setNotice(next.generationNote);setActive(next.confirmedRequirements.length?'confirmed':next.ambiguities.length?'ambiguities':'decisions');
   setLinks(next.resolvedAmbiguities.map(r=>({requestStart:r.original.start,clarificationStart:r.answer.start})));
   setConflictChoices(next.resolvedConflicts.map(r=>({keptStart:r.kept.start,supersededStart:r.superseded.start,clarificationStart:r.answer.start})));
   setCriterionLinks(next.acceptanceChecks.flatMap(x=>x.linkedCriterion?[{deliverableSource:x.deliverable.source,deliverableStart:x.deliverable.start,criterionSource:x.linkedCriterion.source,criterionStart:x.linkedCriterion.start}]:[]));
  }catch(err){setError(err instanceof Error?err.message:'Unable to generate draft.');}finally{requestInFlight.current=false;setBusy(false);}
 }
 function editEvidence(key:EvidenceKey,index:number,value:string){setDraft(d=>d?{...d,[key]:d[key].map((item,i)=>i===index?{...item,text:value}:item)}:d);setDirty(true)}
 function editText(key:TextKey,index:number,value:string){setDraft(d=>d?{...d,[key]:d[key].map((item,i)=>i===index?value:item)}:d);setDirty(true)}
 function chooseLink(start:number,value:string){setLinks(old=>[...old.filter(x=>x.requestStart!==start),...(value===''?[]:[{requestStart:start,clarificationStart:Number(value)}])])}
 async function copy(text?:string){if(!draft||!current||busy)return;const content=text??formatDraft(draft,checked,dirty);try{await navigator.clipboard.writeText(content);setNotice('Copied to clipboard.');setError('')}catch{setError('Clipboard permission unavailable. Use Download brief to save the full text.')}}
 function download(){
  if(!draft||!current||busy)return;
  const text=formatDraft(draft,checked,dirty);
  const content=exportFormat==='rtf'?editableRtf(text):exportFormat==='json'?JSON.stringify({schemaVersion:1,reviewStatus:'HUMAN_REVIEW_REQUIRED',edited:dirty,brief:text},null,2):exportFormat==='csv'?decisionCsv(draft):exportFormat==='md'?'# BriefReady — Project brief\n\n```text\n'+text.replace(/`/g,'\\u0060')+'\n```\n':text;
  const url=URL.createObjectURL(new Blob([content],{type:exportFormat==='rtf'?'application/rtf':exportFormat==='json'?'application/json':exportFormat==='csv'?'text/csv;charset=utf-8':exportFormat==='md'?'text/markdown;charset=utf-8':'text/plain;charset=utf-8'}));
  const a=document.createElement('a');a.href=url;a.download='briefready-project-brief.'+exportFormat;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
  setNotice('Brief download requested.');
 }
 function printBrief(){
  if(!draft||!current||busy)return;
  // The document is mounted synchronously before opening the native print dialog.
  flushSync(()=>setPrintContent(formatDraft(draft,checked,dirty)));
  try{window.print()}catch{setPrintContent(null);setError('Printing is unavailable. Download the editable brief instead.')}
 }
 function evidenceButton(item:EvidenceItem){return <button type="button" className="source-link" aria-pressed={selected?.source===item.source&&selected?.start===item.start&&selected?.end===item.end} onClick={e=>{evidenceTrigger.current=e.currentTarget;setSelected(item)}}><Icon name="link" size={14}/> {item.source==='REQUEST'?'Original request':'Client answer'} <Icon name="chevron" size={12}/></button>}
 function resolveConflict(kept:EvidenceItem,superseded:EvidenceItem,answer:EvidenceItem){
  if(!draft)return;
  const identity=(a:EvidenceItem)=>a.source+':'+a.start;
  const members=new Map<string,EvidenceItem>([[identity(kept),kept],[identity(superseded),superseded],[identity(answer),answer]]);
  let changed=true;
  while(changed){changed=false;for(const edge of draft.conflicts){
   const a=identity(edge.first),b=identity(edge.second);
   if(members.has(a)||members.has(b)){if(!members.has(a)){members.set(a,edge.first);changed=true}if(!members.has(b)){members.set(b,edge.second);changed=true}}
  }}
  const candidates=[...members.values()].filter(a=>a.source==='REQUEST'&&a.start!==kept.start);
  if(!window.confirm('Retain the exact client-selected wording: '+kept.quote+'\n\nExplicitly supersede these original statements?\n'+candidates.map(a=>a.quote).join('\n')+'\n\nAll original evidence stays in the audit trail. The server will reject incomplete or unsupported choices.'))return;
  void review(undefined,[...conflictChoices,...candidates.map(a=>({keptStart:kept.start,supersededStart:a.start,clarificationStart:answer.start}))]);
 }
 function setCriterion(output:EvidenceItem,value:string){const next=criterionLinks.filter(l=>l.deliverableSource!==output.source||l.deliverableStart!==output.start);if(value){const [source,start]=value.split(':');next.push({deliverableSource:output.source,deliverableStart:output.start,criterionSource:source as EvidenceItem['source'],criterionStart:Number(start)})}void review(undefined,conflictChoices,next);}
 function evidenceRows(key:EvidenceKey){const items=draft?.[key]??[];return items.length?items.map((item,i)=><article className="finding" key={item.source+'-'+item.start+'-'+i}><span className={'finding-index '+(key==='ambiguities'?'is-warning':'')}>{String(i+1).padStart(2,'0')}</span><div className="finding-body"><FindingEditor key={(latestRevision?.id??0)+'-'+key+'-'+i} label={(key==='confirmedRequirements'?'Requirement ':'Ambiguity ')+(i+1)} value={item.text} disabled={busy} onSave={value=>editEvidence(key,i,value)}/>{key==='confirmedRequirements'&&item.text!==item.quote&&<p className="tiny muted">Reviewer-proposed wording — not confirmed by source.</p>}{item.text!==item.quote&&<blockquote>{item.quote}</blockquote>}{evidenceButton(item)}
  {key==='ambiguities'&&item.source==='REQUEST'&&current&&draft!.confirmedRequirements.some(a=>a.source==='CLARIFICATION')&&<div className="resolution-control"><label htmlFor={'resolve-'+item.start}>Link a confirmed client answer</label><select id={'resolve-'+item.start} value={links.find(r=>r.requestStart===item.start)?.clarificationStart??''} disabled={busy} onChange={e=>chooseLink(item.start,e.target.value)}><option value="">Keep unresolved</option>{draft!.confirmedRequirements.filter(a=>a.source==='CLARIFICATION').map(a=><option key={a.start} value={a.start}>{a.quote}</option>)}</select></div>}
 </div></article>):<Empty message={key==='confirmedRequirements'?'No confirmed requirement candidates were identified.':'No ambiguities identified in this draft.'}/>}
 function textRows(key:TextKey){const items=draft?.[key]??[];return items.length?items.map((item,i)=><article className="finding" key={key+i}>{key==='deliverables'?<input className="check-input" type="checkbox" aria-label={'Mark deliverable '+(i+1)+' complete'} checked={checked.includes(i)} disabled={busy} onChange={e=>setChecked(old=>e.target.checked?[...old,i]:old.filter(n=>n!==i))}/>:<span className="finding-index">{String(i+1).padStart(2,'0')}</span>}<div className="finding-body"><FindingEditor key={(latestRevision?.id??0)+'-'+key+'-'+i} label={key+' '+(i+1)} value={item} disabled={busy} onSave={value=>editText(key,i,value)}/>{key==='deliverables'&&draft?.deliverableEvidence[i]&&<>{item!==draft.deliverableEvidence[i].quote&&<p className="tiny muted">Reviewer-proposed deliverable — excluded from confirmed export.</p>}{item!==draft.deliverableEvidence[i].quote&&<blockquote>{draft.deliverableEvidence[i].quote}</blockquote>}{evidenceButton(draft.deliverableEvidence[i])}</>}</div></article>):<Empty message="Nothing identified in this section."/>}
 const criterionOptions=draft?.confirmedRequirements.filter(i=>i.text===i.quote&&/^acceptance criteria\s*(?:is|are|:)/i.test(i.quote))??[];
 const conflictAnswers=draft?[...draft.confirmedRequirements,...draft.ambiguities].filter(i=>i.source==='CLARIFICATION'):[];
 const sectionTitle=sections.find(s=>s.key===active)?.label;
 const sectionDescriptions:Record<SectionKey,string>={confirmed:'Review explicit client requirements against their original wording.',ambiguities:'Identify unclear wording and connect explicit client answers.',conflicts:'Compare incompatible statements before committing to scope.',decisions:'Prioritize open decisions and inspect their business impact.',deliverables:'Track requested outputs and review proposed acceptance checks.',questions:'Edit and copy questions for your next client conversation.',resolved:'Inspect original ambiguities and the answers linked by the reviewer.'};
 const sectionIcons:Record<SectionKey,IconName>={confirmed:'file',ambiguities:'quote',conflicts:'layers',decisions:'lock',deliverables:'check',questions:'quote',resolved:'link'};
 const resultRef=useRef<HTMLDivElement>(null);
 const [focusResults,setFocusResults]=useState(false);
 useEffect(()=>{if(focusResults&&draft&&!busy){resultRef.current?.focus({preventScroll:true});resultRef.current?.scrollIntoView({block:'start'});setFocusResults(false)}},[focusResults,draft,busy]);
 return <div className="app-shell"><SkipLink target="workspace-main"/>
  <header className="app-header"><Brand/><span className="workspace-divider"/><span className="workspace-label">Review workspace</span><div className="app-header-end"><span className="private-label"><Icon name="lock" size={14}/> Session only</span><button className="button secondary small" type="button" disabled={busy} onClick={reset}>New brief</button><a className="text-link home-link" href="#home">Home</a></div></header>
  <main className="workspace-main" id="workspace-main" tabIndex={-1}>
   <div className="workspace-heading"><div><div className="workspace-breadcrumb"><span>Client request / review</span></div><h1>Project brief</h1><p>Review source material, resolve open findings and export the project brief.</p></div><div className="actions"><details className="export-options" onKeyDown={e=>{if(e.key==='Escape'&&e.currentTarget.open){e.currentTarget.open=false;e.currentTarget.querySelector('summary')?.focus();}}}><summary className="button secondary small"><Icon name="download" size={15}/> Export options <Icon name="chevron" size={13}/></summary><div className="export-panel"><p className="tiny muted">{current?'Download or print this reviewed draft.':'Generate a current review to enable exports.'}</p><label className="export-format">Format <select aria-label="Export format" value={exportFormat} disabled={!current||busy} onChange={e=>setExportFormat(e.target.value as typeof exportFormat)}><option value="txt">Text (.txt)</option><option value="rtf">Editable (.rtf)</option><option value="md">Markdown (.md)</option><option value="json">Structured brief (.json)</option><option value="csv">Decision register (.csv)</option></select></label><button className="button secondary small" type="button" disabled={!current||busy} onClick={download}><Icon name="download" size={15}/> Download</button><button className="button secondary small" type="button" disabled={!current||busy} onClick={printBrief}><Icon name="file" size={15}/> Print / PDF</button></div></details><button className="button primary small" type="button" disabled={!current||busy} onClick={()=>copy()}><Icon name="copy" size={15}/> Copy brief</button></div></div>
   <div className={"workspace-layout "+(draft?"has-review":"awaiting-review")}>
    <aside className={"source-panel "+(compactSource?"source-compact":"")}>
     {selected&&draft&&<div ref={inspector} tabIndex={-1} className="evidence-inspector" role="region" aria-label="Source evidence"><div className="panel-heading"><div><Icon name="link" size={16}/><h2>Source evidence</h2></div><button type="button" className="text-link" onClick={()=>{setSelected(null);evidenceTrigger.current?.focus();}}>Close</button></div><p className="evidence-location tiny muted">{selected.source==='REQUEST'?'Original request':'Client clarification'} · Characters {selected.start}–{selected.end}</p><SourceHighlight text={selected.source==='REQUEST'?draft.originalRequest:draft.clarification} item={selected}/></div>}
     {current&&<div className="source-summary"><div><strong>Source material</strong><p className="tiny muted">{request.length.toLocaleString()} characters{clarification?' · Client answers included':''}</p></div><button type="button" className="button secondary small" aria-expanded={!compactSource} aria-controls="source-editor" disabled={busy} onClick={()=>setSourceExpanded(v=>!v)}>{compactSource?'Edit source':'Collapse source'}</button></div>}
     {compactSource&&draft&&<div className="source-preview">
      {selected?.source!=='REQUEST'&&<section aria-label="Original request preview"><h3>Original request</h3><p className="source-reading-text" tabIndex={0}>{draft.originalRequest}</p></section>}
      {selected?.source!=='CLARIFICATION'&&(draft.clarification?<section aria-label="Client answers preview"><h3>Client answers</h3><p className="source-reading-text" tabIndex={0}>{draft.clarification}</p></section>:<p className="source-unanswered">No client answers recorded.</p>)}
      <p className="source-reading-note"><Icon name="lock" size={15}/> Source is preserved verbatim. Edit source to add client answers or regenerate.</p>
     </div>}
     <div id="source-editor" className="source-editor">
     <div className="panel-heading"><div><Icon name="quote" size={18}/> <h2>Source material</h2></div><button type="button" className="text-link" disabled={busy} onClick={loadExample}>Load example</button></div>
     <p className="panel-description">Original wording and client answers are kept intact.</p><form onSubmit={review} aria-label="Source material review">
      <label htmlFor="request">Original client request</label><textarea aria-describedby="request-limit" id="request" className="source-input" value={request} onChange={e=>sourceChanged('request',e.target.value)} maxLength={12000} disabled={busy} required placeholder="Paste a client email, message or project request…"/><div className="field-meta" id="request-limit"><span>Preserved verbatim</span><span>{request.length.toLocaleString()} / 12,000</span></div>
      <label htmlFor="clarification">Client answers <span className="muted">(optional)</span></label><textarea aria-describedby="clarification-limit" id="clarification" className="source-input answer-input" value={clarification} onChange={e=>sourceChanged('clarification',e.target.value)} maxLength={6000} disabled={busy} placeholder="Add explicit answers from the client. Reanalyze, then link confirmed answers to ambiguities."/><div className="field-meta" id="clarification-limit"><span>{clarification.length.toLocaleString()} / 6,000</span></div>
      <label className="consent"><input type="checkbox" checked={allowAi} disabled={busy} onChange={e=>setAllowAi(e.target.checked)}/><span><strong>Enable AI-assisted review</strong><small>Send source text to Groq. Avoid confidential information. Rule-based review works without this.</small></span></label>
      <button className="button primary full" type="submit" disabled={!request.trim()||busy}>{busy?<><span className="spinner"/> Reviewing request…</>:<><Icon name="file"/> {draft?'Regenerate review':'Generate review'} <Icon name="arrow" size={16}/></>}</button>
     </form>
     <ProjectWorkspace editorEpoch={editorEpoch} request={request} clarification={clarification} reviewState={savedReviewState} disabled={busy} onOpen={p=>{clearCheckpoint();clearHistory();setRequest(p.request);setClarification(p.clarification);setAllowAi(false);setDraft(null);setDirty(false);setSelected(null);setChecked([]);setLinks([]);setConflictChoices([]);setCriterionLinks([]);setActive('confirmed');setPrintContent(null);setError('');try{const state=JSON.parse(p.reviewState||'null');if(state?.draft){const d=state.draft as BriefDraft;const original={...d,confirmedRequirements:d.confirmedRequirements.map(i=>({...i,text:i.quote})),deliverables:d.deliverableEvidence.map(i=>i.quote)};validateReview(original,d.originalRequest,d.clarification);setDraft(d);setDirty(true);setLinks(d.resolvedAmbiguities.map(r=>({requestStart:r.original.start,clarificationStart:r.answer.start})));setConflictChoices(d.resolvedConflicts.map(r=>({keptStart:r.kept.start,supersededStart:r.superseded.start,clarificationStart:r.answer.start})));setCriterionLinks(d.acceptanceChecks.flatMap(x=>x.linkedCriterion?[{deliverableSource:x.deliverable.source,deliverableStart:x.deliverable.start,criterionSource:x.linkedCriterion.source,criterionStart:x.linkedCriterion.start}]:[]));setChecked(Array.isArray(state.checked)?state.checked.filter((n:unknown)=>typeof n==='number'&&Number.isInteger(n)&&n>=0&&n<d.deliverables.length):[]);setNotice('Saved review restored as reviewer-edited. Verify before exporting.');}else setNotice('Saved project source opened. Generate a fresh review.');}catch{setNotice('Source restored; saved review failed validation. Generate a fresh review.');}}}/>
     <details className="checkpoint-panel"><summary>Project source checkpoint</summary>
      <p className="tiny muted">Save or restore original client text as a private JSON file. No automatic storage or upload. Generated findings and reviewer edits are not included.</p>
      <button className="button secondary small" type="button" disabled={busy||!request.trim()} onClick={saveCheckpoint}><Icon name="download" size={15}/> Save source checkpoint</button>
      <label htmlFor="checkpoint-file">Choose checkpoint to preview</label>
      <input id="checkpoint-file" type="file" accept=".json,application/json" disabled={busy} onChange={e=>{const file=e.target.files?.[0];e.target.value='';void previewCheckpoint(file)}}/>
      {pendingCheckpoint&&<div className="checkpoint-preview" role="region" aria-label="Checkpoint preview"><strong>Source preview · not yet restored</strong>
       <p className="tiny">Original request · {pendingCheckpoint.request.length.toLocaleString()} characters</p><pre>{pendingCheckpoint.request}</pre>
       <p className="tiny">Client answers · {pendingCheckpoint.clarification.length.toLocaleString()} characters</p><pre>{pendingCheckpoint.clarification||'No client answers.'}</pre>
       <div className="checkpoint-actions"><button className="button secondary small" type="button" disabled={busy} onClick={clearCheckpoint}>Cancel preview</button><button className="button primary small" type="button" disabled={busy} onClick={restoreCheckpoint}>Restore source</button></div>
      </div>}
     </details>
     </div>
    </aside>
    <section className="review-panel" aria-label="Review results" aria-busy={busy}><div className="result-anchor" ref={resultRef} tabIndex={-1} role="region" aria-label="Review results summary"/>
     <div className="panel-heading review-heading"><div><Icon name="file" size={18}/><h2>Review findings</h2></div><span className="mini-tag">{draft?(draft.mode==='AI_ASSISTED'?'AI assisted':'Rule-based'):'Not generated'}</span></div>
     {draft?<><div className={"gate-summary "+(draft.decisionGate.status==="HUMAN_REVIEW"&&current&&!dirty?"gate-clear":"")}><div><span className="eyebrow">Review status</span><h3>{!current?'Source changes need review':dirty?'Reviewer edits need review':draft.decisionGate.status==='HUMAN_REVIEW'?'Ready for human review':'Needs clarification'}</h3><p>{draft.decisionGate.explanation}</p></div><div className="gate-count"><strong>{draft.decisionGate.unresolved}</strong><span>{current&&!dirty?'Open findings':'Previous review'}</span></div></div>
      {draft.resolutionIssues.length>0&&<div className="inline-note" role="status"><Icon name="warning" size={17}/>{draft.resolutionIssues.join(' ')}</div>}
      {(!current||dirty)&&<div className="inline-note" role="status"><Icon name="warning" size={17}/>{!current?'Source text changed. Regenerate to update the analysis.':'Draft edited by reviewer. Modified claims are exported separately as unverified proposals.'}</div>}
      <div className="review-body"><nav className="review-tabs" aria-label="Review sections"><span className="review-nav-title">Review sections</span>{sections.map(s=><button type="button" key={s.key} aria-pressed={active===s.key} className={active===s.key?'selected':''} onClick={()=>{setSelected(null);setActive(s.key)}}><Icon name={sectionIcons[s.key]} size={16}/><span className="review-nav-label">{s.label}</span><span className="review-nav-count">{c[s.key]}</span></button>)}</nav><div className="review-content">
      <div className="section-heading"><div><h3>{sectionTitle}</h3><p className="section-description">{sectionDescriptions[active]}</p></div>{active==='questions'&&<button className="text-link" type="button" disabled={!current||busy} onClick={()=>copy(draft.clientQuestions.join('\n'))}>Copy questions</button>}{active==='deliverables'&&<span className="muted tiny">{checked.length} / {c.deliverables} checked</span>}</div>
      <div className="findings">
       {active==='confirmed'&&evidenceRows('confirmedRequirements')}
       {active==='ambiguities'&&<>{evidenceRows('ambiguities')}{current&&links.some(l=>draft.ambiguities.some(a=>a.source==='REQUEST'&&a.start===l.requestStart))&&<button type="button" className="button primary small apply-link" disabled={busy} onClick={()=>review()}>Apply linked answers <Icon name="arrow" size={15}/></button>}</>}
       {active==='decisions'&&<><div className="ledger-list" role="group" aria-label="Decision ledger">{draft.decisionLedger.map(x=><article className="finding" key={x.id}><span className={'finding-index '+(x.status==='RECORDED'?'':'is-warning')}><Icon name={x.status==='RECORDED'?'check':'warning'} size={14}/></span><div className="finding-body"><strong>{x.title}</strong><div className="decision-meta"><span className="decision-priority">{x.priority.toLowerCase()} priority</span><span className={x.status==="RECORDED"?"decision-state recorded":"decision-state"}>{x.status==="RECORDED"?"Recorded":x.status==="CONFLICT"?"Conflict":"Open"}</span></div><p className="tiny">{x.impact}</p><DecisionRisk decision={x}/>{x.status!=='RECORDED'&&<p className="tiny"><strong>{x.question}</strong></p>}{x.evidence.map((item,i)=><div key={i}><blockquote>{item.quote}</blockquote>{evidenceButton(item)}</div>)}</div></article>)}</div><h3 className="subsection-heading">Editable decision prompts</h3>{textRows('missingDecisions')}</>}{active==='deliverables'&&<>{textRows('deliverables')}<h3 className="subsection-heading">Acceptance checks <span>Proposed</span></h3>{draft.acceptanceChecks.map((x,i)=><article className="finding" key={i}><span className="finding-index">{i+1}</span><div className="finding-body"><strong>{x.deliverable.quote}</strong><p className="tiny">{x.suggestedCheck}</p><p className="tiny muted">{x.applicability}</p>{evidenceButton(x.deliverable)}{x.linkedCriterion&&<><strong className="tiny">Client-stated criterion (human linked)</strong><blockquote>{x.linkedCriterion.quote}</blockquote>{evidenceButton(x.linkedCriterion)}</>}{current&&criterionOptions.length>0&&<div className="resolution-control"><label htmlFor={'criterion-'+i}>Link acceptance evidence {i+1}</label><select id={'criterion-'+i} value={x.linkedCriterion?x.linkedCriterion.source+':'+x.linkedCriterion.start:''} disabled={busy||dirty} onChange={ev=>setCriterion(x.deliverable,ev.target.value)}><option value="">Keep proposed check</option>{criterionOptions.map(y=><option key={y.source+':'+y.start} value={y.source+':'+y.start}>{y.quote}</option>)}</select></div>}</div></article>)}</>}{active==='questions'&&textRows('clientQuestions')}
       {active==='conflicts'&&(draft.conflicts.length?draft.conflicts.map((f,i)=><article className="finding" key={i}><span className="finding-index is-warning">{String(i+1).padStart(2,'0')}</span><div className="finding-body"><strong>{f.question}</strong><blockquote>{f.first.quote}</blockquote>{evidenceButton(f.first)}<blockquote>{f.second.quote}</blockquote>{evidenceButton(f.second)}{current&&f.first.source==='REQUEST'&&f.second.source==='REQUEST'&&<div className="resolution-control"><p className="tiny muted">Paste the exact selected statement into Client answers, regenerate, then select it here. Review every competing statement before confirming.</p>{[[f.first,f.second],[f.second,f.first]].map(([kept,removed])=>{const answer=conflictAnswers.find(a=>a.quote===kept.quote);return answer?<button type="button" className="button secondary small full" key={kept.start} disabled={busy||dirty} onClick={()=>resolveConflict(kept,removed,answer)}>Retain: {kept.quote}</button>:null})}</div>}</div></article>):<Empty message="No potential conflicts identified. Review the source for contradictions the engine may have missed."/>)}
       {active==='resolved'&&<>{draft.resolvedConflicts.map((r,i)=><article className="finding" key={'conflict-'+i}><span className="finding-index"><Icon name="check" size={14}/></span><div className="finding-body"><strong>Client-selected conflict resolution</strong><p className="tiny">Retained requirement</p><blockquote>{r.kept.quote}</blockquote>{evidenceButton(r.kept)}<p className="tiny">Superseded statement (original preserved)</p><blockquote>{r.superseded.quote}</blockquote>{evidenceButton(r.superseded)}<p className="tiny">Exact client restatement</p><blockquote>{r.answer.quote}</blockquote>{evidenceButton(r.answer)}</div></article>)}{(draft.resolvedAmbiguities.length?draft.resolvedAmbiguities.map((r,i)=><article className="finding" key={i}><span className="finding-index"><Icon name="check" size={14}/></span><div className="finding-body"><strong>Human-linked clarification</strong><blockquote>{r.original.quote}</blockquote>{evidenceButton(r.original)}<blockquote>{r.answer.quote}</blockquote>{evidenceButton(r.answer)}</div></article>):<Empty message="Add client answers, regenerate, and link clear answers to original ambiguities to record a resolution."/>)}</>}
      </div></div></div><div className="review-foot"><Icon name="lock" size={14}/> Draft analysis, not automatic approval. Review every finding with the client.</div>
     </>:<div className="empty-workspace" aria-live="polite"><div className="empty-icon"><Icon name="file" size={30}/></div><h2>{busy?'Reviewing your request':'No review generated'}</h2><p>{busy?'Analyzing the source material.':'Paste the original client request and generate a review. Your requirements, ambiguities and decisions will appear here.'}</p>{!busy&&<button className="button secondary small" type="button" onClick={loadExample}>Try the example <Icon name="arrow" size={15}/></button>}<ol className="empty-steps"><li>Enter the original request.</li><li>Review findings and source evidence.</li><li>Clarify open decisions and export.</li></ol></div>}
    </section>
   </div>
   {latestRevision&&<details className="revision-panel"><summary>Review history <span>{history.length} of {REVISION_LIMIT} retained</span></summary>
    <div className="revision-body" role="region" aria-label="Review revision history">
     <p className="tiny muted">Compare successful generated reviews in this session. Exact source wording is compared, not semantic equivalence. A wording change appears as a removal and addition. AI modes can differ; a removed finding is not necessarily resolved.</p>
     <p className="tiny muted">History excludes reviewer edits and checklist selections. It is cleared on reload, New brief, example replacement or checkpoint restoration.</p>
     {baseline&&latestRevision?<><div className="revision-toolbar">
      <label htmlFor="revision-baseline">Compare against <select id="revision-baseline" value={baseline.id} onChange={e=>setBaselineId(Number(e.target.value))}>{history.slice(0,-1).map(r=><option key={r.id} value={r.id}>Review {r.id}</option>)}</select></label>
      <strong>Latest: Review {latestRevision.id}</strong></div>
      <div className="revision-status"><div><span>Earlier review {baseline.id}</span><strong>{baseline.status==='HUMAN_REVIEW'?'Human review':'Needs clarification'}</strong><p>{baseline.unresolved} open findings · {baseline.mode==='AI_ASSISTED'?'AI assisted':'Rule-based'}</p></div><div><span>Latest review {latestRevision.id}</span><strong>{latestRevision.status==='HUMAN_REVIEW'?'Human review':'Needs clarification'}</strong><p>{latestRevision.unresolved} open findings · {latestRevision.mode==='AI_ASSISTED'?'AI assisted':'Rule-based'}</p></div></div>
      <p className="tiny">Original request: {baseline.originalRequest===latestRevision.originalRequest?'unchanged':'changed'} · Client answers: {baseline.clarification===latestRevision.clarification?'unchanged':'changed'}</p>
      {(!current||dirty)&&<p className="revision-warning">Comparison reflects generated reviews, not current unreviewed source changes or edits.</p>}
      {revisionChanges.map(category=><section className="revision-category" key={category.title} aria-label={category.title+' changes'}><h3>{category.title}</h3><p className="tiny muted">{category.added.length} added · {category.removed.length} removed</p>
        {category.added.map((f,i)=><p className="revision-added" key={'add-'+i}><strong>Added:</strong> {f.label}</p>)}
        {category.removed.map((f,i)=><p className="revision-removed" key={'remove-'+i}><strong>Removed:</strong> {f.label}</p>)}
        {!category.added.length&&!category.removed.length&&<p className="tiny muted">No exact finding changes.</p>}
      </section>)}
     </>:<p className="tiny">Generate another review to compare it with the first.</p>}
    </div></details>}
   {error&&<div role="alert" className="message error"><Icon name="warning" size={18}/>{error}</div>}
   <div role="status" aria-live="polite" className={notice?'message notice':'visually-hidden'}>{notice}</div>
   <footer className="workspace-footer"><span>BriefReady · Team TechGaint</span><span>Source-grounded draft · Human review required</span></footer>
  </main>
  {printContent!==null&&<section className="print-brief" aria-label="Printable project brief"><p className="print-kicker">BriefReady · Project scope review</p><h1>Project brief</h1><p className="print-subtitle">Draft analysis · Human review required · Source evidence retained</p><pre>{printContent}</pre></section>}
 </div>;
}
function Empty({message}:{message:string}){return <div className="empty-section"><Icon name="file" size={19}/><p>{message}</p></div>}
function App(){
 const [workspace,setWorkspace]=useState(window.location.hash==='#workspace');
 const previousRoute=useRef(workspace);
 useEffect(()=>{const onHash=()=>{const next=window.location.hash==='#workspace';setWorkspace(next);if(next||window.location.hash==='#home')window.scrollTo(0,0)};window.addEventListener('hashchange',onHash);return()=>window.removeEventListener('hashchange',onHash)},[]);
 useEffect(()=>{document.title=workspace?'BriefReady — Review workspace':'BriefReady — Project scope review';if(previousRoute.current!==workspace){previousRoute.current=workspace;document.getElementById(workspace?'workspace-main':'landing-main')?.focus({preventScroll:true});window.scrollTo(0,0)}},[workspace]);
 return <><div hidden={workspace}><Landing/></div><div hidden={!workspace}><Workspace/></div></>;
}
createRoot(document.getElementById('root')!).render(<StrictMode><App/></StrictMode>);
