import { fakeAsync, tick } from '@angular/core/testing';
import { of } from 'rxjs';
import { TokenTimerService } from './token-timer.service';

describe('Real session expiry remains enforced', () => {
 function make(ttl: number) {
   const token='header.'+btoa(JSON.stringify({exp:Math.floor(Date.now()/1000)+ttl}))+'.signature';
   const auth:any={getToken:()=>token,logout:jasmine.createSpy().and.returnValue(of(null))};
   const router:any={navigate:jasmine.createSpy()};
   const trace:any={cause:jasmine.createSpy()};
   return {timer:new TokenTimerService(auth,router,trace),auth,router,trace};
 }
 it('does not navigate after six minutes with a valid token',fakeAsync(()=>{
   const s=make(3600);tick(361000);expect(s.router.navigate).not.toHaveBeenCalled();expect(s.auth.logout).not.toHaveBeenCalled();s.timer.ngOnDestroy();
 }));
 it('logs out once when the token really expires',fakeAsync(()=>{
   const s=make(2);tick(5000);expect(s.auth.logout).toHaveBeenCalledTimes(1);expect(s.trace.cause).toHaveBeenCalledWith('token-expired');
   expect(s.router.navigate).toHaveBeenCalledWith(['/login'],{queryParams:{raison:'session_expiree'}});s.timer.ngOnDestroy();
 }));
});
