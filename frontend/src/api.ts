import {validateReview} from './reviewEvidence';
export type EvidenceItem={text:string;quote:string;source:'REQUEST'|'CLARIFICATION';start:number;end:number};
export type Resolution={requestStart:number;clarificationStart:number};
export type ConflictChoice={keptStart:number;supersededStart:number;clarificationStart:number};
export type CriterionLink={deliverableSource:EvidenceItem['source'];deliverableStart:number;criterionSource:EvidenceItem['source'];criterionStart:number};
export type DecisionItem={id:string;title:string;status:'OPEN'|'CONFLICT'|'RECORDED';priority:'CRITICAL'|'HIGH';impact:string;question:string;evidence:EvidenceItem[]};
export type AcceptanceItem={deliverable:EvidenceItem;status:string;suggestedCheck:string;applicability:string;linkedCriterion:EvidenceItem|null};
export type BriefDraft={originalRequest:string;clarification:string;confirmedRequirements:EvidenceItem[];ambiguities:EvidenceItem[];missingDecisions:string[];deliverables:string[];deliverableEvidence:EvidenceItem[];clientQuestions:string[];conflicts:{question:string;first:EvidenceItem;second:EvidenceItem}[];decisionGate:{status:string;unresolved:number;explanation:string};generationNote:string;resolvedAmbiguities:{original:EvidenceItem;answer:EvidenceItem}[];decisionLedger:DecisionItem[];acceptanceChecks:AcceptanceItem[];resolvedConflicts:{kept:EvidenceItem;superseded:EvidenceItem;answer:EvidenceItem}[];resolutionIssues:string[];mode:'RULE_BASED_DRAFT'|'AI_ASSISTED'};
export async function generateBrief(request:string,clarification='',allowExternalAi=false,resolutions:Resolution[]=[],conflictChoices:ConflictChoice[]=[],criterionLinks:CriterionLink[]=[]):Promise<BriefDraft>{
  let response:Response;
  try{response=await fetch('/api/v1/briefs',{method:'POST',headers:{'Content-Type':'application/json',Accept:'application/json'},body:JSON.stringify({request,clarification,allowExternalAi,resolutions,conflictChoices,criterionLinks}),signal:AbortSignal.timeout(25000)});}catch(error){
    if(error instanceof DOMException&&(error.name==='TimeoutError'||error.name==='AbortError'))throw new Error('The review timed out. Please retry; your source text is still in the workspace.');
    throw new Error('Unable to connect to BriefReady. Check your connection and retry.');
  }
  if(response.status===503)throw new Error('The review service is busy. Please retry shortly; your source text is still in the workspace.');
  if(response.status===429)throw new Error('Too many reviews. Please retry in a minute.');
  if(response.status===413)throw new Error('The request is too large. Shorten the source text.');
  if(response.status===400){const error=await response.json().catch(()=>null);throw new Error(error?.code==='TOO_MANY_EXCERPTS'?'Use no more than 200 sentence or line excerpts per review.':'Enter a valid request (1–12,000 characters) and clarification (up to 6,000).');}
  if(!response.ok)throw new Error('The review service is unavailable. Please retry.');
  const draft=await response.json().catch(()=>null);
  return validateReview(draft as BriefDraft,request,clarification);
}
