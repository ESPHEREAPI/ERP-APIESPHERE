import { AfterViewChecked, Directive, ElementRef, Input, OnDestroy, Renderer2, RendererStyleFlags2 } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';

/** Presents locked form values as text while preserving their form controls and payloads. */
@Directive({ selector: '[appConsultationValue]', standalone: true })
export class ConsultationValueDirective implements AfterViewChecked, OnDestroy {
  @Input() appConsultationValue = false;
  private textNode: HTMLElement | null = null;
  private previousDisplay = '';
  private previousPriority = '';
  private previousAria: string | null = null;
  private renderedText = '';

  constructor(private host: ElementRef<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>,
    private renderer: Renderer2, private translate: TranslateService) {}

  ngAfterViewChecked(): void {
    if (!this.appConsultationValue) { this.restoreControl(); return; }
    const control = this.host.nativeElement;
    const isSwitch = control instanceof HTMLInputElement && control.type === 'checkbox';
    if (!this.textNode) {
      this.previousDisplay = control.style.getPropertyValue('display');
      this.previousPriority = control.style.getPropertyPriority('display');
      this.previousAria = control.getAttribute('aria-hidden');
      this.textNode = this.renderer.createElement('span');
      this.renderer.addClass(this.textNode, 'consultation-value');
      this.renderer.setStyle(this.textNode, 'display', isSwitch ? 'inline' : 'block');
      this.renderer.setStyle(this.textNode, 'padding', isSwitch ? '0 0 0 .5rem' : '.375rem 0');
      this.renderer.setStyle(this.textNode, 'min-height', isSwitch ? 'auto' : '2rem');
      this.renderer.setStyle(this.textNode, 'overflow-wrap', 'anywhere');
      this.renderer.setStyle(this.textNode, 'font-weight', '500');
      if (isSwitch) {
        this.renderer.addClass(control.parentElement, 'consultation-switch');
        this.renderer.appendChild(control.parentElement, this.textNode);
      } else {
        this.renderer.insertBefore(control.parentElement, this.textNode, control.nextSibling);
      }
      this.renderer.setStyle(control, 'display', 'none', RendererStyleFlags2.Important);
      this.renderer.setAttribute(control, 'aria-hidden', 'true');
    }
    // Read after Angular's value accessors, including asynchronous ngModel updates and option labels.
    const value = this.displayValue();
    if (value !== this.renderedText) {
      this.renderer.setProperty(this.textNode, 'textContent', value);
      this.renderedText = value;
    }
  }

  private displayValue(): string {
    const control = this.host.nativeElement;
    const missing = this.translate.instant('CERT_FORM.FINANCE.NOT_PROVIDED');
    if (control instanceof HTMLInputElement && control.type === 'checkbox') {
      return this.translate.instant(control.checked ? 'COMMON.YES' : 'COMMON.NO');
    }
    const value = control.value.trim();
    if (!value) return missing;
    if (control instanceof HTMLSelectElement) {
      return control.selectedOptions[0]?.textContent?.trim() || missing;
    }
    const locale = this.translate.getCurrentLang() || 'fr';
    if (control instanceof HTMLInputElement && control.type === 'date' && /^\d{4}-\d{2}-\d{2}$/.test(value)) {
      return new Intl.DateTimeFormat(locale, { timeZone: 'UTC' }).format(new Date(value + 'T00:00:00Z'));
    }
    if (control instanceof HTMLInputElement && control.type === 'number' && Number.isFinite(Number(value))) {
      return new Intl.NumberFormat(locale, { maximumFractionDigits: 20 }).format(Number(value));
    }
    return value;
  }

  private restoreControl(): void {
    if (!this.textNode) return;
    const control = this.host.nativeElement;
    if (this.previousDisplay) {
      this.renderer.setStyle(control, 'display', this.previousDisplay,
        this.previousPriority === 'important' ? RendererStyleFlags2.Important : undefined);
    } else this.renderer.removeStyle(control, 'display');
    if (this.previousAria === null) this.renderer.removeAttribute(control, 'aria-hidden');
    else this.renderer.setAttribute(control, 'aria-hidden', this.previousAria);
    this.renderer.removeClass(control.parentElement, 'consultation-switch');
    this.renderer.removeChild(this.textNode.parentNode, this.textNode);
    this.textNode = null;
    this.renderedText = '';
  }

  ngOnDestroy(): void { this.restoreControl(); }
}
