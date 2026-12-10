export type Project={id:string;name:string;request:string;clarification:string;archived:boolean;version:number;updatedAt:string;reviewState:string};
export type ProjectUpdate=Pick<Project,'name'|'request'|'clarification'|'archived'|'version'|'reviewState'>;
export async function projectApi<T>(key:string,path='',method='GET',body?:unknown):Promise<T>{
 const response=await fetch('/api/v1/projects'+path,{method,headers:{Authorization:'Bearer '+key,'Content-Type':'application/json',Accept:'application/json'},body:body===undefined?undefined:JSON.stringify(body),cache:'no-store',signal:AbortSignal.timeout(35000)});
 if(response.status===401)throw new Error('Your session has expired or is invalid. Sign out and sign in again.');
 if(response.status===404)throw new Error('Project storage is unavailable or the project no longer exists.');
 if(response.status===409)throw new Error('Project changed elsewhere. Reopen it before saving.');
 if(!response.ok)throw new Error('Project operation failed. Your current source remains in the editor.');
 return (response.status===204?undefined:await response.json()) as T;
}

export async function accountApi(action:'register'|'login'|'logout',email:string,password:string,token=''):Promise<{token:string}|undefined>{
 const r=await fetch('/api/v1/accounts/'+action,{method:'POST',headers:{'Content-Type':'application/json',Authorization:'Bearer '+token},body:action==='logout'?undefined:JSON.stringify({email,password}),cache:'no-store',signal:AbortSignal.timeout(35000)});
 if(!r.ok)throw new Error(r.status===429?'Authentication busy. Try again later.':r.status===403?'Registration is disabled.':'Account operation failed. Check credentials or availability.');
 return r.status===204?undefined:await r.json();
}

export async function rotatePassword(token:string,currentPassword:string,newPassword:string):Promise<void>{
 const r=await fetch('/api/v1/accounts/password',{method:'POST',headers:{'Content-Type':'application/json',Authorization:'Bearer '+token},body:JSON.stringify({currentPassword,newPassword}),cache:'no-store',signal:AbortSignal.timeout(35000)});
 if(!r.ok)throw new Error(r.status===429?'Authentication busy. Try again later.':'Password change failed. Check your current password and session.');
}

export async function deleteAccount(token:string,currentPassword:string):Promise<void>{
 const r=await fetch('/api/v1/accounts/delete',{method:'POST',headers:{'Content-Type':'application/json',Authorization:'Bearer '+token},body:JSON.stringify({currentPassword,confirmation:'DELETE'}),cache:'no-store',signal:AbortSignal.timeout(35000)});
 if(!r.ok)throw new Error('Account deletion failed. Check your password and session.');
}
