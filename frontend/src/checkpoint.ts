/**
 * Portable source checkpoints, never trusted generated findings.
 * No browser persistence or network request is needed.
 */
export type SourceCheckpoint={format:'briefready-source';version:1;request:string;clarification:string};
export const MAX_CHECKPOINT_BYTES=128*1024;
export function encodeCheckpoint(request:string,clarification:string):string{
 return JSON.stringify({format:'briefready-source',version:1,request,clarification} satisfies SourceCheckpoint,null,2);
}
export function decodeCheckpoint(text:string):SourceCheckpoint{
 if(new TextEncoder().encode(text).length>MAX_CHECKPOINT_BYTES)throw new Error('Source checkpoint exceeds 128 KiB.');
 let parsed:unknown;
 try{parsed=JSON.parse(text)}catch{throw new Error('This file is not valid checkpoint JSON.')}
 if(typeof parsed!=='object'||parsed===null||Array.isArray(parsed))throw new Error('Invalid BriefReady source checkpoint.');
 const value=parsed as Record<string,unknown>;
 if(Object.keys(value).length!==4||value.format!=='briefready-source'||value.version!==1||
    typeof value.request!=='string'||!value.request.trim()||value.request.length>12000||
    typeof value.clarification!=='string'||value.clarification.length>6000)
    throw new Error('Invalid or unsupported source checkpoint. Use a version 1 BriefReady checkpoint with valid source lengths.');
 // Select only the supported source fields. Never accept saved consent, findings or approval.
 return {format:'briefready-source',version:1,request:value.request,clarification:value.clarification};
}
