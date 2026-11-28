ALTER TABLE rule ADD COLUMN risk_characteristic_id bigint;
ALTER TABLE rule ADD CONSTRAINT fk_rule_risk_characteristic
    FOREIGN KEY (risk_characteristic_id) REFERENCES risk_characteristic(id);