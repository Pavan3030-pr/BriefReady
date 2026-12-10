import {chromium} from 'playwright';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
const browser=await chromium.launch({headless:true});
try{
 const page=await browser.newPage();
 const email=randomUUID()+'@example.test',password='live-test-password-123';
 const origin='http://localhost:8080';
 const register=await page.request.post(origin+'/api/v1/accounts/register',{data:{email,password}});
 assert.equal(register.status(),204);
 await page.goto(origin+'/#workspace');
 await page.getByLabel('Original client request').fill('Build a contact form.');
 const panel=page.locator('.project-workspace');
 await panel.locator('summary').click();
 await panel.getByLabel('Email',{exact:true}).fill(email);
 await panel.getByLabel('Password',{exact:true}).fill(password);
 await panel.getByRole('button',{name:'Sign in',exact:true}).click();
 await panel.getByLabel('New project name').fill('Live database project');
 await panel.getByRole('button',{name:'Create from current source'}).click();
 await panel.getByText('Selected: Live database project',{exact:true}).waitFor();
 await panel.getByRole('button',{name:'Account security',exact:true}).click();
 await panel.getByLabel('Password for account deletion',{exact:true}).fill(password);
 await panel.getByLabel('Type DELETE to confirm',{exact:true}).fill('DELETE');
 await panel.getByRole('button',{name:'Permanently delete account',exact:true}).click();
 await panel.getByText('Account deleted. Any unsaved editor content remains on this device.',{exact:true}).waitFor();
 const login=await page.request.post(origin+'/api/v1/accounts/login',{data:{email,password}});
 assert.equal(login.status(),401);
 console.log('LIVE WORKSPACE ACCEPTANCE PASSED');
}finally{await browser.close();}
