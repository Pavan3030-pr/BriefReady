export type Project={id:string;name:string;request:string;clarification:string;archived:boolean;version:number;updatedAt:string;reviewState:string};
export type ProjectUpdate=Pick<Project,'name'|'request'|'clarification'|'archived'|'version'|'reviewState'>;
export async function projectApi<T>(key:string,path='',method='GET',body?:unknown):Promise<T>{
 const response=await fetch('/api/v1/projects'+path,{method,headers:{'X-Workspace-Key':key,'Content-Type':'application/json',Accept:'application/json'},body:body===undefined?undefined:JSON.stringify(body),cache:'no-store',signal:AbortSignal.timeout(15000)});
 if(response.status===401)throw new Error('Workspace access key is invalid.');
 if(response.status===404)throw new Error('Project storage is unavailable or the project no longer exists.');
 if(response.status===409)throw new Error('Project changed elsewhere. Reopen it before saving.');
 if(!response.ok)throw new Error('Project operation failed. Your current source remains in the editor.');
 return (response.status===204?undefined:await response.json()) as T;
}
