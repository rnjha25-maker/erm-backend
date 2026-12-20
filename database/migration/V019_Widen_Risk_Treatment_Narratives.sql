-- Apply once to the MySQL database before deploying the updated backend.
-- Preserve full treatment narratives, including multi-line control descriptions.
ALTER TABLE risk_risponse_treatment
    MODIFY COLUMN control_description TEXT,
    MODIFY COLUMN control_gaps_identified TEXT,
    MODIFY COLUMN recommended_control TEXT,
    MODIFY COLUMN management_action_plan TEXT,
    MODIFY COLUMN contingency_plans TEXT,
    MODIFY COLUMN supporting_evidence_artifacts_description TEXT;
