package dev.canary.backend.controller;

import dev.canary.backend.soc.SocCopilotService;
import dev.canary.backend.soc.SocModels.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/soc")
public class SocController {

    private final SocCopilotService service;

    public SocController(SocCopilotService service) {
        this.service = service;
    }

    @GetMapping("/summary")
    public SocSummary summary() {
        return service.summary();
    }

    @GetMapping("/tools")
    public List<ToolConnection> tools() {
        return service.tools();
    }

    @PostMapping("/tools")
    public ToolConnection addTool(@RequestBody ToolConnectionRequest request) {
        return service.addTool(request);
    }

    @DeleteMapping("/tools/{id}")
    public void deleteTool(@PathVariable String id) {
        service.deleteTool(id);
    }

    @PostMapping("/tools/{id}/test")
    public ToolTestResult testTool(@PathVariable String id) {
        return service.testTool(id);
    }

    @PostMapping("/tools/{id}/sync")
    public ToolSyncResult syncTool(@PathVariable String id) {
        return service.syncTool(id);
    }

    @GetMapping("/alerts")
    public List<SocAlert> alerts() {
        return service.alerts();
    }

    @PostMapping("/alerts")
    public SocAlert ingestAlert(@RequestBody AlertIngestRequest request) {
        return service.ingest(request);
    }

    @GetMapping("/cases/{caseId}")
    public SocCase caseDetail(@PathVariable String caseId) {
        return service.caseFor(caseId);
    }

    @PostMapping("/actions")
    public ActionResult decide(@RequestBody ActionRequest request) {
        return service.decide(request);
    }

    @GetMapping("/actions")
    public List<ActionResult> actions() {
        return service.actions();
    }
}
