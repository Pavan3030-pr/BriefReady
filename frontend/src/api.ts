export type EvidenceItem = {text:string;quote:string};
export type BriefDraft = {originalRequest:string;confirmedRequirements:EvidenceItem[];ambiguities:EvidenceItem[];missingDecisions:string[];deliverables:string[];clientQuestions:string[];mode:'RULE_BASED_DRAFT'};
export async function generateBrief(request:string):Promise<BriefDraft> {
  const response=await fetch('/api/v1/briefs',{method:'POST',headers:{'Content-Type':'application/json',Accept:'application/json'},body:JSON.stringify({request}),signal:AbortSignal.timeout(15000)});
  if(!response.ok) throw new Error(response.status===400?'Enter a valid request of 1–12,000 characters.':'The review service is unavailable. Please retry.');
  return response.json() as Promise<BriefDraft>;
}
