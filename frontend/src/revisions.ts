import type {BriefDraft,EvidenceItem} from './api';

// Keep only original server-generated findings; never retain mutable draft edits.
// History is bounded and lives solely in the current browser session.
export const REVISION_LIMIT=8;
type Finding={key:string;label:string};
export type ReviewRevision={
 id:number;mode:BriefDraft['mode'];status:string;unresolved:number;
 originalRequest:string;clarification:string;
 confirmed:Finding[];ambiguities:Finding[];deliverables:Finding[];conflicts:Finding[];
};
const evidenceKey=(item:EvidenceItem)=>JSON.stringify([item.source,item.quote]);
const evidenceFinding=(item:EvidenceItem):Finding=>({key:evidenceKey(item),label:(item.source==='REQUEST'?'Request: ':'Client answer: ')+item.quote});
export function makeRevision(id:number,draft:BriefDraft):ReviewRevision{
 return {id,mode:draft.mode,status:draft.decisionGate.status,unresolved:draft.decisionGate.unresolved,
  originalRequest:draft.originalRequest,clarification:draft.clarification,
  confirmed:draft.confirmedRequirements.map(evidenceFinding),ambiguities:draft.ambiguities.map(evidenceFinding),
  deliverables:draft.deliverableEvidence.map(evidenceFinding),
  conflicts:draft.conflicts.map(c=>({key:JSON.stringify([evidenceKey(c.first),evidenceKey(c.second)].sort()),label:evidenceFinding(c.first).label+' ↔ '+evidenceFinding(c.second).label}))};
}
function difference(from:Finding[],to:Finding[]){
 const counts=new Map<string,number>();
 for(const f of from)counts.set(f.key,(counts.get(f.key)??0)+1);
 return to.filter(f=>{const n=counts.get(f.key)??0;if(!n)return true;counts.set(f.key,n-1);return false;});
}
export function compareRevisions(before:ReviewRevision,after:ReviewRevision){
 const categories=[['confirmed','Confirmed requirements'],['ambiguities','Ambiguities'],['deliverables','Deliverables'],['conflicts','Conflict witnesses']] as const;
 return categories.map(([key,title])=>({title,added:difference(before[key],after[key]),removed:difference(after[key],before[key])}));
}
