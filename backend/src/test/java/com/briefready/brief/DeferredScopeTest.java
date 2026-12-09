package com.briefready.brief;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DeferredScopeTest {
 @Test void implicitAndDeferredScopeCannotBeConfirmed(){
  for(String q:new String[]{"The portal must use industry standard controls.","The app must support exports as needed.","The dashboard must work as discussed.","The delivery date is TBD.","The system must have low latency."}){
   assertTrue(RequirementClarity.deferred(q),q);
   assertTrue(RequirementClarity.blocked(q),q);
  }
 }
 @Test void concreteScopeRemainsEligible(){
  assertFalse(RequirementClarity.blocked("The portal must export CSV files."));
  assertFalse(RequirementClarity.blocked("The API must respond within 200 ms."));
 }
}
