import {StrictMode,useState} from 'react';
import type {FormEvent} from 'react';
import {createRoot} from 'react-dom/client';
import {generateBrief,type BriefDraft} from './api';
import './styles.css';
function formatDraft(d:BriefDraft) {
  const lines=(items:string[])=>items.length?items.map(i=>'- '+i).join('\n'):'None identified in this draft.';
  return ['Original request\n'+d.originalRequest,
    'Confirmed requirement candidates\n'+lines(d.confirmedRequirements.map(i=>i.text+'\n  Source: '+i.quote)),
    'Ambiguities\n'+lines(d.ambiguities.map(i=>i.text+'\n  Source: '+i.quote)),
    'Decisions to review\n'+lines(d.missingDecisions),
    'Deliverables\n'+lines(d.deliverables),
    'Client questions\n'+lines(d.clientQuestions)].join('\n\n');
}
function App(){
  const [request,setRequest]=useState(''),[result,setResult]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState(''),[notice,setNotice]=useState('');
  async function review(e:FormEvent){
    e.preventDefault();if(!request.trim()||busy)return;
    setBusy(true);setError('');setNotice('');
    try{setResult(formatDraft(await generateBrief(request)));setNotice('Rule-based draft generated. Verify all requirements with the client.');}
    catch(err){setError(err instanceof Error?err.message:'Unable to generate draft.');}
    finally{setBusy(false);}
  }
  async function copy(){try{await navigator.clipboard.writeText(result);setNotice('Brief copied.');setError('');}catch{setError('Clipboard unavailable. Select the draft and copy manually.');}}
  return <><header><strong>BriefReady</strong><span>Review workspace</span></header><main>
    <h1>Project brief review</h1><p className="subtle">Turn client requests into a draft you can review and clarify.</p>
    <div className="panes"><form className="pane" onSubmit={review}><label htmlFor="request">Client request</label>
    <textarea id="request" value={request} onChange={e=>setRequest(e.target.value)} disabled={busy} maxLength={12000} required placeholder="Paste the original project request..."/>
    <div className="toolbar"><small>{request.length.toLocaleString()} / 12,000</small><button disabled={!request.trim()||busy}>{busy?'Reviewing…':'Generate draft'}</button></div></form>
    <section className="pane"><label htmlFor="draft">Editable draft</label>
    <textarea id="draft" value={result} onChange={e=>setResult(e.target.value)} placeholder="Your generated draft appears here." readOnly={busy}/>
    <div className="toolbar"><small>Session only · rule-based foundation</small><button type="button" disabled={!result.trim()||busy} onClick={copy}>Copy brief</button></div></section></div>
    {error&&<p role="alert" className="error">{error}</p>}<p role="status" className="subtle">{notice}</p>
  </main></>;
}
createRoot(document.getElementById('root')!).render(<StrictMode><App/></StrictMode>);
