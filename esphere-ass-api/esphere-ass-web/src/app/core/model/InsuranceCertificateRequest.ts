import { ProductionRequest } from "./ProductionRequest";

export interface InsuranceCertificateRequest {
  rc_audit_context?: string;
  office_code:       string;
  organization_code: string;
  certificate_type:  string;
  //channel:           string;
  productions:       ProductionRequest[];
}