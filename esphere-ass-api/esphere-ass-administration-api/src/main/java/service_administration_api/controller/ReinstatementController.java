package service_administration_api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import service_administration_api.DTO.pooltpv.ReinstateRequest;
import service_administration_api.service.ReinstatementService;

@RestController @RequestMapping("/certificates")
public class ReinstatementController {
    private final ReinstatementService service;
    private final service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository agents;
    public ReinstatementController(ReinstatementService service,
            service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository agents) { this.service = service; this.agents=agents; }
    private String actor(String requested, java.security.Principal principal) {
        if (principal==null) throw new service_administration_api.exception.ReinstatementException(403,"FORBIDDEN");
        // A login may be linked to several ASAC accounts; resolve the selected unique account first.
        var agent=agents.findByUsername(requested).orElseThrow(() ->
            new service_administration_api.exception.ReinstatementException(403,"FORBIDDEN"));
        if (agent.getLogin()==null || !agent.getLogin().equalsIgnoreCase(principal.getName()))
            throw new service_administration_api.exception.ReinstatementException(403,"FORBIDDEN");
        return agent.getUsername();
    }
    @GetMapping("/{reference}/reinstate/context")
    public ReinstatementService.Context context(@PathVariable String reference, @RequestParam String username, java.security.Principal principal) {
        return service.context(reference, actor(username,principal));
    }
    @PostMapping("/{reference}/reinstate")
    public ResponseEntity<JsonNode> reinstate(@PathVariable String reference, @RequestParam String username,
                                             @RequestBody @Valid ReinstateRequest body, java.security.Principal principal) {
        return ResponseEntity.status(201).body(service.reinstate(reference, actor(username,principal), body));
    }
}
