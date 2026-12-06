package service_administration_api.controller;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.*;
import service_administration_api.service.RcAuditService;
@RestController @RequestMapping("/certificates/rc-audit")
public class RcAuditController {
    private final RcAuditService audit;
    public RcAuditController(RcAuditService audit) { this.audit=audit; }
    @GetMapping("/offices")
    public java.util.List<RcAuditService.DirectoryOption> offices(@RequestParam String username) {
        return audit.offices(username);
    }
    @GetMapping("/producers")
    public java.util.List<RcAuditService.DirectoryOption> producers(@RequestParam String username,@RequestParam String office) {
        return audit.producers(username,office);
    }
    @GetMapping("/history")
    public java.util.List<RcAuditService.Entry> history(@RequestParam String username,@RequestParam String context,@RequestParam String sourceKey) {
        return audit.history(username,context,sourceKey);
    }
    @GetMapping
    public RcAuditService.Report report(@RequestParam String username,@RequestParam LocalDate from,@RequestParam LocalDate to,
        @RequestParam(required=false) String office,@RequestParam(required=false) String producer) {
        return audit.report(username,from,to,office,producer);
    }
}
