import {Component,OnInit,OnDestroy} from '@angular/core';
import {CommonModule} from '@angular/common';
import {TranslatePipe} from '@ngx-translate/core';
import {Subscription} from 'rxjs';
import {StockMonitorService} from '../../core/services/stock-monitor.service';
import {OfficeStockControl} from '../../core/services/stock.service';

@Component({selector:'app-stock-notice',standalone:true,imports:[CommonModule,TranslatePipe],
  templateUrl:'./stock-notice.component.html',styleUrls:['./stock-notice.component.css']})
export class StockNoticeComponent implements OnInit,OnDestroy {
  state:OfficeStockControl|null=null; visible=false; private severity=''; private subscription?:Subscription;
  constructor(public monitor:StockMonitorService) {}
  ngOnInit():void {
    this.subscription=this.monitor.state$.subscribe(state=>{
      this.state=state;
      if(!state) {this.visible=false;this.severity='';return;}
      if(state.status!=='NORMAL' && state.status!==this.severity) this.visible=true;
      this.severity=state.status;
    });
    this.subscription.add(this.monitor.openNotice$.subscribe(()=>{if(this.state) this.visible=true;}));
    this.monitor.start();
  }
  ngOnDestroy():void {this.subscription?.unsubscribe();}
}
