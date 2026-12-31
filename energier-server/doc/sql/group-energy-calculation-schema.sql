-- Additive migration only. Existing groups remain disabled (NULL is interpreted as false).
-- Does not enable any customer, change memberships or rewrite meter/solar readings.
ALTER TABLE energir.group_node
    ADD COLUMN IF NOT EXISTS energy_calculation_enabled boolean,
    ADD COLUMN IF NOT EXISTS energy_calculation_json varchar(16000);
