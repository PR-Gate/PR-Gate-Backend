package com.prgate.metrics.application.port.out;
import java.util.UUID;

public interface ProjectAccessPort {
    Access check(UUID projectId, UUID actorId);
    default Access checkCourse(UUID courseId, UUID actorId) { return new Access(false, false, null); }
    default java.util.List<CourseProject> courseProjects(UUID courseId, UUID actorId) { return java.util.List.of(); }
    record CourseProject(UUID id, String organization) { }
    record Access(boolean mayRead, boolean mayManage, String organization, UUID courseId) {
        public Access(boolean mayRead, boolean mayManage, String organization) {
            this(mayRead, mayManage, organization, null);
        }
    }
}
