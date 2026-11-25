CREATE TABLE metrics.course_quality_gates (
    policy_id UUID PRIMARY KEY,
    course_id UUID NOT NULL UNIQUE,
    payload JSONB NOT NULL
);

ALTER TABLE metrics.evaluation_configurations ADD COLUMN course_policy_id UUID;
