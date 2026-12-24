import {readFileSync,writeFileSync} from 'node:fs';
import path from 'node:path';

export default class ProductExecutionReporter {
  constructor(_options) {this.cases=[];}
  onBegin(config) {
    this.directory=process.env.SIS_PRODUCT_E2E_RUN_DIR;
    this.manifest=JSON.parse(readFileSync(path.join(this.directory,'run.json'),'utf8'));
    this.retries=config.projects[0].retries;this.workers=config.workers;
    if(this.retries!==0 || this.workers!==1)throw new Error('Product evidence requires zero retries and one worker');
  }
  onTestEnd(test,result) {
    this.cases.push({title:test.title,project:test.parent.project().name,retry:result.retry,status:result.status});
  }
  onEnd(result) {
    writeFileSync(path.join(this.directory,'execution.json'),JSON.stringify({schemaVersion:1,kind:this.manifest.kind,
      runId:this.manifest.runId,invocationId:this.manifest.invocationId,headSha:this.manifest.headSha,sourceDigest:this.manifest.sourceDigest,
      executed:!process.argv.includes('--list') && this.cases.length>0,status:result.status,
      retries:this.retries,workers:this.workers,completedAt:new Date().toISOString(),cases:this.cases},null,2),{flag:'wx'});
  }
}
