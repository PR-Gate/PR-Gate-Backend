package com.prgate.metrics.infrastructure.inbound.rest;

import com.prgate.metrics.application.service.RubricEvaluationService;
import com.prgate.metrics.infrastructure.inbound.rest.EvaluationController.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/internal/v1/courses/{courseId}/rubrics")
public class CourseRubricController {
    private final RubricEvaluationService service;
    private final com.prgate.metrics.infrastructure.outbound.ai.AiGradeEstimatorHttpAdapter ai;
    public CourseRubricController(RubricEvaluationService service,
            com.prgate.metrics.infrastructure.outbound.ai.AiGradeEstimatorHttpAdapter ai) {
        this.service = service;
        this.ai = ai;
    }

    @PostMapping("/{rubricId}/versions/{version}/technical-proposal")
    public com.fasterxml.jackson.databind.JsonNode propose(@RequestAttribute("verifiedActorId") UUID actor,
            @PathVariable UUID courseId, @PathVariable UUID rubricId, @PathVariable int version,
            @Valid @RequestBody ProposalRequest request) {
        return ai.propose(service.rubricForProposal(actor, courseId, rubricId, version), request.language());
    }

    public record ProposalRequest(
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=40) String language) { }

    @PostMapping("/document-analysis")
    public com.fasterxml.jackson.databind.JsonNode analyzeDocument(@RequestAttribute("verifiedActorId") UUID actor,
            @PathVariable UUID courseId, @Valid @RequestBody DocumentRequest request) {
        service.requireCourseTeacher(actor, courseId);
        return ai.analyzeDocument(request.text());
    }

    public record DocumentRequest(
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=100000) String text) { }

    @GetMapping("/quality-gate")
    public List<ConfigurationResource> qualityGate(@RequestAttribute("verifiedActorId") UUID actor,
            @PathVariable UUID courseId) {
        return service.courseGate(actor, courseId).stream().map(ConfigurationResource::from).toList();
    }

    @PostMapping("/quality-gate")
    @ResponseStatus(HttpStatus.CREATED)
    public ConfigurationResource approveGate(@RequestAttribute("verifiedActorId") UUID actor,
            @PathVariable UUID courseId, @Valid @RequestBody CourseGateRequest request) {
        return ConfigurationResource.from(service.approveCourseGate(actor, courseId, request.rubricId(),
                request.rubricVersion(), request.checks().stream().map(CheckRequest::definition).toList()));
    }

    public record CourseGateRequest(@jakarta.validation.constraints.NotNull UUID rubricId,
            @jakarta.validation.constraints.Min(1) int rubricVersion,
            @jakarta.validation.constraints.NotEmpty @jakarta.validation.constraints.Size(max=100)
            List<@Valid CheckRequest> checks) { }

    @GetMapping
    public List<RubricResource> list(@RequestAttribute("verifiedActorId") UUID actor,
            @PathVariable UUID courseId, @RequestParam(defaultValue="0") int page) {
        return service.courseRubrics(actor, courseId, page, 100).stream().map(RubricResource::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RubricResource create(@RequestAttribute("verifiedActorId") UUID actor,
            @PathVariable UUID courseId, @Valid @RequestBody PublishRequest request) {
        return version(actor, courseId, null, request);
    }

    @PostMapping("/{rubricId}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    public RubricResource version(@RequestAttribute("verifiedActorId") UUID actor,
            @PathVariable UUID courseId, @PathVariable UUID rubricId, @Valid @RequestBody PublishRequest request) {
        return RubricResource.from(service.publishCourse(actor, courseId, rubricId, request.title(),
                request.criteria().stream().map(CriterionRequest::domain).toList()));
    }

    @PostMapping("/{rubricId}/archive")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archive(@RequestAttribute("verifiedActorId") UUID actor,
            @PathVariable UUID courseId, @PathVariable UUID rubricId) {
        service.archiveCourseRubric(actor, courseId, rubricId);
    }
}
