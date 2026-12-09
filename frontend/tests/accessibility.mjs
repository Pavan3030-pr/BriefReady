import assert from 'node:assert/strict';
import {mkdir,writeFile} from 'node:fs/promises';
import {chromium,firefox,webkit} from 'playwright';
import axe from 'axe-core';

const origin=process.env.BRIEFREADY_URL||'http://localhost:8080';
const source='The app must include a contact form. Make it modern. The app must include login. The app must not include login.';
const output=[];
await mkdir('test-results',{recursive:true});
const wait=async loc=>loc.waitFor({state:'visible',timeout:15000});
async function assertReflow(page,label){
  const detail=await page.evaluate(()=>{
    const viewport=document.documentElement.clientWidth;
    const overflow=[...document.querySelectorAll('body *')].filter(el=>{
      const r=el.getBoundingClientRect();
      return r.width>0&&r.height>0&&r.right>viewport+1&&getComputedStyle(el).position!=='fixed';
    }).slice(0,15).map(el=>({tag:el.tagName,className:typeof el.className==='string'?el.className:'svg',right:Math.round(el.getBoundingClientRect().right)}));
    return {viewport,scrollWidth:document.documentElement.scrollWidth,overflow};
  });
  assert.ok(detail.scrollWidth<=detail.viewport+1,label+' '+JSON.stringify(detail));
}
async function audit(page,browser,state){
  // Inject the pinned, test-only auditor as script text, not a network resource.
  const result=await page.evaluate(async source=>{
    const old=window.axe;
    if(!old){const execute=new Function(source);execute();}
    const results=await window.axe.run(document,{runOnly:{type:'tag',values:['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa']}});
    return {passes:results.passes.length,violations:results.violations.map(v=>({id:v.id,impact:v.impact,description:v.description,nodes:v.nodes.map(n=>({target:n.target,summary:n.failureSummary}))}))};
  },axe.source);
  output.push({browser,state,...result});
  console.log(browser+' / '+state+': '+result.passes+' automated rules passed; '+result.violations.length+' violations');
}
for(const [name,engine] of Object.entries({chromium,firefox,webkit})){
  const browser=await engine.launch({headless:true});
  try{
    const ctx=await browser.newContext({viewport:{width:1440,height:900},reducedMotion:'reduce',bypassCSP:true});
    const page=await ctx.newPage();
    const errors=[];page.on('pageerror',e=>errors.push(e.message));
    await page.goto(origin);
    await wait(page.getByRole('heading',{name:'Review client requests.'}));
    await page.keyboard.press('Tab');
    assert.equal(await page.evaluate(()=>document.activeElement?.textContent?.trim()),'Skip to main content',name+' skip link');
    await page.keyboard.press('Enter');
    assert.equal(await page.evaluate(()=>document.activeElement?.id),'landing-main');
    await audit(page,name,'landing');
    await page.getByRole('link',{name:'Open workspace',exact:true}).click();
    await wait(page.getByRole('heading',{name:'Project brief',exact:true}));
    await page.waitForFunction(()=>document.activeElement?.id==='workspace-main');
    await audit(page,name,'empty workspace');
    const field=page.getByLabel('Original client request');
    await field.fill(source);
    const btn=page.getByRole('button',{name:'Generate review',exact:true});
    await btn.focus();await page.keyboard.press('Enter');
    await wait(page.getByRole('navigation',{name:'Review sections'}));
    await page.waitForFunction(()=>document.activeElement?.getAttribute('aria-label')==='Review results summary');
    assert.equal(await page.getByTestId('finding-Requirement 1').textContent(),'The app must include a contact form.');
    // The review must have settled before auditing the generated state.
    await wait(page.getByRole('button',{name:'Edit source',exact:true}));
    assert.equal(await field.isVisible(),false);
    await audit(page,name,'generated requirements');
    const exportOptions=page.getByText('Export options',{exact:true});
    await exportOptions.focus();await page.keyboard.press('Enter');
    await wait(page.getByRole('button',{name:'Download',exact:true}));
    await audit(page,name,'export disclosure');
    await page.keyboard.press('Escape');
    assert.equal(await page.getByRole('button',{name:'Download',exact:true}).isVisible(),false);
    await page.getByRole('button',{name:'Edit source',exact:true}).click();
    await wait(field);
    await audit(page,name,'expanded source');
    await page.getByRole('button',{name:'Collapse source',exact:true}).click();
    const editButton=page.getByRole('button',{name:'Edit Requirement 1',exact:true});
    await editButton.focus();await page.keyboard.press('Enter');
    const editor=page.getByLabel('Requirement 1',{exact:true});
    await wait(editor);
    await page.waitForFunction(()=>document.activeElement?.getAttribute('aria-label')==='Requirement 1');
    await editor.fill('Temporary draft wording');
    await audit(page,name,'finding edit mode');
    await page.keyboard.press('Escape');
    await page.waitForFunction(()=>document.activeElement?.getAttribute('aria-label')==='Edit Requirement 1');
    assert.equal(await page.getByTestId('finding-Requirement 1').textContent(),'The app must include a contact form.');
    const trigger=page.getByRole('button',{name:'Original request',exact:true}).first();
    await trigger.focus();await page.keyboard.press('Enter');
    const inspector=page.getByRole('region',{name:'Source evidence'});
    await wait(inspector);
    await page.waitForFunction(()=>document.activeElement?.getAttribute('aria-label')==='Source evidence');
    assert.equal(await inspector.locator('mark').textContent(),'The app must include a contact form.');
    await inspector.getByRole('button',{name:'Close',exact:true}).focus();
    await page.keyboard.press('Enter');
    assert.ok(await trigger.evaluate(el=>document.activeElement===el),name+' return focus');
    const nav=page.getByRole('navigation',{name:'Review sections'});
    for(const section of ['Conflicts','Decisions','Deliverables','Client questions','Clarifications']){
      await nav.getByRole('button',{name:new RegExp('^'+section)}).click();
      await wait(page.getByRole('heading',{name:section,exact:true}));
      await audit(page,name,section);
    }
    await page.getByRole('button',{name:'Edit source',exact:true}).click();
    await field.fill(source+' Build a dashboard.');
    await exportOptions.click();
    assert.ok(await page.getByRole('button',{name:'Copy brief',exact:true}).isDisabled());
    assert.ok(await page.getByRole('button',{name:'Download',exact:true}).isDisabled());
    assert.ok(await page.getByRole('button',{name:'Print / PDF',exact:true}).isDisabled());
    assert.ok(await page.getByLabel('Export format',{exact:true}).isDisabled());
    await exportOptions.click();
    for(const width of [768,320]){
      await page.setViewportSize({width,height:900});
      await assertReflow(page,name+' workspace overflow at '+width);
    }
    await audit(page,name,'320px workspace');
    assert.equal(await nav.evaluate(el=>getComputedStyle(el).display),'grid');
    for(const button of await nav.getByRole('button').all()){
      const dimensions=await button.boundingBox();
      assert.ok(dimensions&&dimensions.height>=40&&dimensions.width>=100,name+' mobile navigation target size');
    }
    await page.screenshot({path:'test-results/accessibility-'+name+'-320.png',fullPage:true});
    await page.getByRole('link',{name:'Home',exact:true}).click();
    await wait(page.getByRole('heading',{name:'Review client requests.'}));
    await assertReflow(page,name+' landing overflow at 320');
    await audit(page,name,'320px landing');
    assert.deepEqual(errors,[],name+' runtime errors');
    await ctx.close();
  }finally{
    await browser.close();
    await writeFile('test-results/accessibility-results.json',JSON.stringify(output,null,2)+'\n');
  }
}
const violations=output.flatMap(x=>x.violations.map(v=>({...v,browser:x.browser,state:x.state})));
if(violations.length)console.log(JSON.stringify(violations,null,2));
assert.equal(violations.length,0,'WCAG automated rule violations');
console.log('ACCESSIBILITY ACCEPTANCE PASSED: 3 browser engines, '+output.length+' audited states, keyboard navigation, focus recovery, stale guard and 320px reflow.');
