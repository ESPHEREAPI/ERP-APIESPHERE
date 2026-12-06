import { Component, OnDestroy, OnInit, ViewEncapsulation } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { Subject, finalize, takeUntil, timeout } from 'rxjs';
import { RcAuditService, RcAuditEntry, RcAuditReport, RcAuditOption } from './rc-audit.service';

@Component({selector:'app-rc-audit-report',standalone:true,imports:[CommonModule,FormsModule,TranslatePipe],
  templateUrl:'./rc-audit-report.component.html',styleUrl:'./rc-audit-report.component.css',encapsulation:ViewEncapsulation.None})
export class RcAuditReportComponent implements OnInit,OnDestroy {
  private destroyed$=new Subject<void>();
  private version=0;
  private producerVersion=0;
  private iso(date:Date) { return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`; }
  from=this.iso(new Date(new Date().getFullYear(),new Date().getMonth(),1)); to=this.iso(new Date());
  office='';producer='';loading=false;historyLoading=false;error='';historyError='';
  offices:RcAuditOption[]=[]; producers:RcAuditOption[]=[]; officesLoading=false; producersLoading=false; directoryError=''; producerError='';
  report:RcAuditReport|null=null; printedFilters={from:'',to:'',office:'',producer:'',officeName:'',producerName:''};
  selected:RcAuditEntry|null=null;history:RcAuditEntry[]=[];
  constructor(private service:RcAuditService) {}
  ngOnInit() { this.loadOffices();this.load(); }
  loadOffices() {
    if(this.officesLoading)return;
    this.officesLoading=true;this.directoryError='';
    this.service.offices().pipe(timeout(45000),takeUntil(this.destroyed$),finalize(()=>this.officesLoading=false)).subscribe({
      next:offices=>this.offices=offices,error:()=>this.directoryError='RC_AUDIT.DIRECTORY_ERROR'
    });
  }
  onOfficeChange() {
    const version=++this.producerVersion;this.producer='';this.producers=[];this.producerError='';this.producersLoading=false;
    if(!this.office)return;
    this.producersLoading=true;
    this.service.producers(this.office).pipe(timeout(45000),takeUntil(this.destroyed$)).subscribe({
      next:producers=>{if(version===this.producerVersion){this.producers=producers;this.producersLoading=false;}},
      error:()=>{if(version===this.producerVersion){this.producerError='RC_AUDIT.DIRECTORY_ERROR';this.producersLoading=false;}}
    });
  }
  producerName(id:string,fallback='') { return this.report?.producerNames?.[id] || this.producers.find(option=>option.id===id)?.name || fallback || id; }

  ngOnDestroy() { this.destroyed$.next();this.destroyed$.complete(); }
  delta(row:RcAuditEntry) { return row.outcome==='ACCEPTED' && row.initialRc!==null && row.submittedRc!==null ? row.submittedRc-row.initialRc : 0; }
  get accepted() { return this.report?.entries.filter(row=>row.outcome==='ACCEPTED') || []; }
  get unknownBaselineCount() { return this.accepted.filter(row=>row.initialRc===null).length; }
  get pendingCount() { return this.report?.entries.filter(row=>row.outcome==='PENDING'||row.outcome==='UNCONFIRMED').length || 0; }
  get groups() {
    const groups=new Map<string,{office:string;producer:string;count:number;due:number;actor:string}>();
    for(const row of this.accepted) {
      const key=row.office+'|'+row.producer;const group=groups.get(key)||{office:row.office,producer:row.producer,actor:row.actor,count:0,due:0};
      group.count++;group.due+=Math.max(0,this.delta(row));groups.set(key,group);
    }
    return Array.from(groups.values());
  }
  get attempts() { return this.report?.entries.filter(row=>row.outcome!=='ACCEPTED') || []; }
  load() {
    if(this.loading)return;
    if(!this.from||!this.to||this.to<this.from){this.error='RC_AUDIT.INVALID_PERIOD';return;}
    const filters={from:this.from,to:this.to,office:this.office,producer:this.producer,officeName:this.offices.find(option=>option.id===this.office)?.name || this.office,producerName:this.producers.find(option=>option.id===this.producer)?.name || this.producer};
    this.version++;this.loading=true;this.error='';this.selected=null;this.history=[];this.report=null;
    this.service.report(filters.from,filters.to,filters.office,filters.producer).pipe(timeout(45000),takeUntil(this.destroyed$),finalize(()=>this.loading=false)).subscribe({
      next:report=>{this.report=report;this.printedFilters=filters;},error:()=>this.error='RC_AUDIT.LOAD_ERROR'
    });
  }
  showHistory(row:RcAuditEntry) {
    const version=++this.version;this.selected=row;this.history=[];this.historyError='';this.historyLoading=true;
    this.service.history(row.context,row.sourceKey).pipe(timeout(45000),takeUntil(this.destroyed$)).subscribe({
      next:rows=>{if(version===this.version){this.history=rows;this.historyLoading=false;}},
      error:()=>{if(version===this.version){this.historyError='RC_AUDIT.LOAD_ERROR';this.historyLoading=false;}}
    });
  }
  print() { if(this.report&&!this.loading&&!this.error)window.print(); }
}
