import type {BriefDraft,EvidenceItem} from './api';

// Never publish a response that changes the submitted source or contains
// inconsistent evidence. This is a structural check, not a semantic classifier.
export function validateReview(d:BriefDraft,request:string,clarification:string):BriefDraft{
 const invalid=()=>{throw new Error('The review did not pass evidence validation. Your source is unchanged; generate a fresh review.');};
 if(!d||d.originalRequest!==request||d.clarification!==clarification)invalid();
 const key=(i:EvidenceItem)=>JSON.stringify([i.source,i.start,i.end]);
 const check=(i:EvidenceItem)=>{
  if(!i||typeof i.quote!=='string'||typeof i.text!=='string')invalid();
  const source=i.source==='REQUEST'?request:i.source==='CLARIFICATION'?clarification:null;
  if(source===null||!Number.isInteger(i.start)||!Number.isInteger(i.end)||i.start<0||i.end<=i.start||i.end>source.length||source.slice(i.start,i.end)!==i.quote)invalid();
 };
 try{
  const confirmed=new Set<string>();
  for(const i of d.confirmedRequirements){check(i);if(i.text!==i.quote||confirmed.has(key(i)))invalid();confirmed.add(key(i));}
  for(const i of d.ambiguities){check(i);if(confirmed.has(key(i)))invalid();}
  for(const c of d.conflicts){check(c.first);check(c.second);if(confirmed.has(key(c.first))||confirmed.has(key(c.second))||key(c.first)===key(c.second))invalid();}
  if(d.deliverables.length!==d.deliverableEvidence.length||d.deliverables.length!==d.acceptanceChecks.length)invalid();
  d.deliverableEvidence.forEach((i,n)=>{
   check(i);if(!confirmed.has(key(i))||i.text!==i.quote||d.deliverables[n]!==i.quote)invalid();
   const a=d.acceptanceChecks[n];check(a.deliverable);if(key(a.deliverable)!==key(i))invalid();
   if(a.linkedCriterion){check(a.linkedCriterion);if(!confirmed.has(key(a.linkedCriterion)))invalid();}
  });
  for(const entry of d.decisionLedger)for(const i of entry.evidence)check(i);
  for(const r of d.resolvedAmbiguities){check(r.original);check(r.answer);}
  for(const r of d.resolvedConflicts){check(r.kept);check(r.superseded);check(r.answer);if(confirmed.has(key(r.superseded)))invalid();}
 }catch{invalid();}
 return d;
}
