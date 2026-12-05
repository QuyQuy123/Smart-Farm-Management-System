-- Plain PostgreSQL SQL: no DO blocks or dollar-quoted strings.
-- Run ALL statements and STOP on the first error.
ROLLBACK;
SET search_path TO public;
SELECT current_database(), current_schema(), inet_server_addr(), inet_server_port();
BEGIN;
SET LOCAL lock_timeout = '10s';

ALTER TABLE public.barns DROP CONSTRAINT IF EXISTS barns_status_check;
ALTER TABLE public.barns ADD CONSTRAINT barns_status_check
    CHECK (status IN ('INACTIVE', 'ACTIVE'));

ALTER TABLE public.cycle_carried_expenses DROP CONSTRAINT IF EXISTS cycle_carried_expenses_category_check;
ALTER TABLE public.cycle_carried_expenses ADD CONSTRAINT cycle_carried_expenses_category_check
    CHECK (category IN ('ELECTRICITY', 'WATER', 'LABOR', 'MEDICINE', 'OTHER'));

ALTER TABLE public.cycle_diseases DROP CONSTRAINT IF EXISTS cycle_diseases_status_check;
ALTER TABLE public.cycle_diseases ADD CONSTRAINT cycle_diseases_status_check
    CHECK (status IN ('ACTIVE', 'RECOVERED'));

ALTER TABLE public.cycle_expenses DROP CONSTRAINT IF EXISTS cycle_expenses_category_check;
ALTER TABLE public.cycle_expenses ADD CONSTRAINT cycle_expenses_category_check
    CHECK (category IN ('ELECTRICITY', 'WATER', 'LABOR', 'MEDICINE', 'OTHER'));

ALTER TABLE public.daily_task_logs DROP CONSTRAINT IF EXISTS daily_task_logs_category_check;
ALTER TABLE public.daily_task_logs ADD CONSTRAINT daily_task_logs_category_check
    CHECK (category IN ('FEED', 'VACCINE', 'MEDICINE', 'DRINKING_MEDICINE', 'CARE_PROCEDURE', 'TEMPERATURE', 'WORK'));

ALTER TABLE public.daily_task_logs DROP CONSTRAINT IF EXISTS daily_task_logs_usage_unit_check;
ALTER TABLE public.daily_task_logs ADD CONSTRAINT daily_task_logs_usage_unit_check
    CHECK (usage_unit IN ('KG', 'G', 'L', 'ML', 'DOSE', 'PACK'));

ALTER TABLE public.disease_treatment_logs DROP CONSTRAINT IF EXISTS disease_treatment_logs_method_check;
ALTER TABLE public.disease_treatment_logs ADD CONSTRAINT disease_treatment_logs_method_check
    CHECK (method IN ('EYE_NOSE', 'MOUTH', 'DRINKING_WATER', 'INJECTION', 'WING_WEB', 'MIX_FEED', 'MIX_WATER', 'HAND_DRINKER', 'AUTO_DRINKER', 'PROCEDURE'));

ALTER TABLE public.farming_cycles DROP CONSTRAINT IF EXISTS farming_cycles_status_check;
ALTER TABLE public.farming_cycles ADD CONSTRAINT farming_cycles_status_check
    CHECK (status IN ('ACTIVE', 'CLOSED'));

ALTER TABLE public.farming_program_steps DROP CONSTRAINT IF EXISTS farming_program_steps_category_check;
ALTER TABLE public.farming_program_steps ADD CONSTRAINT farming_program_steps_category_check
    CHECK (category IN ('FEED', 'VACCINE', 'MEDICINE', 'DRINKING_MEDICINE', 'CARE_PROCEDURE', 'TEMPERATURE', 'WORK'));

ALTER TABLE public.farming_program_steps DROP CONSTRAINT IF EXISTS farming_program_steps_method_check;
ALTER TABLE public.farming_program_steps ADD CONSTRAINT farming_program_steps_method_check
    CHECK (method IN ('EYE_NOSE', 'MOUTH', 'DRINKING_WATER', 'INJECTION', 'WING_WEB', 'MIX_FEED', 'MIX_WATER', 'HAND_DRINKER', 'AUTO_DRINKER', 'PROCEDURE'));

ALTER TABLE public.flocks DROP CONSTRAINT IF EXISTS flocks_gender_check;
ALTER TABLE public.flocks ADD CONSTRAINT flocks_gender_check
    CHECK (gender IN ('MALE', 'FEMALE', 'MIXED'));

ALTER TABLE public.flocks DROP CONSTRAINT IF EXISTS flocks_source_type_check;
ALTER TABLE public.flocks ADD CONSTRAINT flocks_source_type_check
    CHECK (source_type IN ('PURCHASE', 'TRANSFER'));

ALTER TABLE public.flocks DROP CONSTRAINT IF EXISTS flocks_status_check;
ALTER TABLE public.flocks ADD CONSTRAINT flocks_status_check
    CHECK (status IN ('ACTIVE', 'ARCHIVED'));

ALTER TABLE public.flock_movements DROP CONSTRAINT IF EXISTS flock_movements_type_check;
ALTER TABLE public.flock_movements ADD CONSTRAINT flock_movements_type_check
    CHECK (type IN ('IMPORT', 'TRANSFER_IN', 'TRANSFER_OUT', 'DEATH', 'CULL', 'HARVEST'));

ALTER TABLE public.measurement_units DROP CONSTRAINT IF EXISTS measurement_units_content_unit_check;
ALTER TABLE public.measurement_units ADD CONSTRAINT measurement_units_content_unit_check
    CHECK (content_unit IN ('KG', 'G', 'L', 'ML', 'DOSE', 'PACK'));

COMMIT;

SELECT conrelid::regclass AS table_name, conname, pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE connamespace = 'public'::regnamespace AND contype = 'c'
ORDER BY conrelid::regclass::text, conname;
