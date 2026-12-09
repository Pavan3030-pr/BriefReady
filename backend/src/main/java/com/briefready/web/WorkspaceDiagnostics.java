package com.briefready.web;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
final class WorkspaceDiagnostics {
 private static final Logger LOG=LoggerFactory.getLogger(WorkspaceDiagnostics.class);
 private long last=System.nanoTime(),completed,clientErrors,serverErrors,slow;
 synchronized void record(int status,long elapsed){
  completed++;if(status>=500)serverErrors++;else if(status>=400)clientErrors++;
  if(elapsed>1_000_000_000L)slow++;
  long now=System.nanoTime();
  if(now-last>=60_000_000_000L){last=now;LOG.info("workspace_metrics completed={} clientErrors={} serverErrors={} latencyGt1s={}",completed,clientErrors,serverErrors,slow);}
 }
}
