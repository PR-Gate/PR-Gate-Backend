package com.prgate.metrics.infrastructure.outbound.projects;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.prgate.metrics.application.port.out.ProjectAccessPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.UUID;

@Component
public class ProjectsAccessHttpAdapter implements ProjectAccessPort {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final String baseUrl;
    private final String token;
    private final ObjectMapper json;
    public ProjectsAccessHttpAdapter(ObjectMapper json,
            @Value("${app.projects.base-url:http://localhost:8083}") String baseUrl,
            @Value("${app.projects.token:}") String token) {
        URI uri = URI.create(baseUrl);
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null
                || uri.getFragment() != null || !java.util.Set.of("http","https").contains(uri.getScheme())) {
            throw new IllegalArgumentException("Invalid Projects URL");
        }
        this.baseUrl = baseUrl.replaceAll("/+$", ""); this.token = token; this.json = json;
    }
    public Access check(UUID projectId, UUID actorId) {
        return lookup(projectId + "/evaluation-access", actorId);
    }
    public Access checkCourse(UUID courseId, UUID actorId) {
        return lookup("catalog/courses/" + courseId + "/access", actorId);
    }
    public java.util.List<CourseProject> courseProjects(UUID courseId, UUID actorId) {
        var projects = new java.util.ArrayList<CourseProject>();
        for (int page = 0; ; page++) {
            try {
                var request = HttpRequest.newBuilder(URI.create(baseUrl + "/internal/v1/projects/catalog/courses/"
                        + courseId + "/projects?userId=" + actorId + "&size=100&page=" + page))
                        .timeout(Duration.ofSeconds(8)).header("Authorization", "Bearer " + token).GET().build();
                var response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) throw new IllegalStateException("Course projects unavailable");
                var value = json.readTree(response.body());
                if (!value.path("items").isArray() || !value.path("hasNext").isBoolean())
                    throw new IllegalStateException("Invalid course projects response");
                for (var project : value.path("items")) {
                    if (!courseId.equals(UUID.fromString(project.path("courseId").asText())))
                        throw new IllegalStateException("Unexpected project course");
                    projects.add(new CourseProject(UUID.fromString(project.path("id").asText()),
                            project.path("organizationLogin").asText(null)));
                }
                if (!value.path("hasNext").asBoolean()) return java.util.List.copyOf(projects);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Course projects check interrupted", exception);
            } catch (java.io.IOException exception) {
                throw new IllegalStateException("Course projects unavailable", exception);
            }
        }
    }
    private Access lookup(String path, UUID actorId) {
        if (token.isBlank()) throw new IllegalStateException("Projects service credentials are not configured");
        try {
            var request = HttpRequest.newBuilder(URI.create(baseUrl + "/internal/v1/projects/" + path
                    + "?userId=" + actorId)).timeout(Duration.ofSeconds(8))
                    .header("Authorization", "Bearer " + token).GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 403 || response.statusCode() == 404) return new Access(false, false, null);
            if (response.statusCode() != 200) throw new IllegalStateException("Projects access check unavailable");
            var value = json.readTree(response.body());
            if (!value.path("mayRead").isBoolean() || !value.path("mayManage").isBoolean()) {
                throw new IllegalStateException("Invalid Projects access response");
            }
            return new Access(value.path("mayRead").asBoolean(), value.path("mayManage").asBoolean(),
                    value.path("organization").isTextual() ? value.path("organization").asText() : null,
                    value.path("courseId").isTextual() ? UUID.fromString(value.path("courseId").asText()) : null);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt(); throw new IllegalStateException("Projects access check interrupted");
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Projects access check unavailable");
        }
    }
}
