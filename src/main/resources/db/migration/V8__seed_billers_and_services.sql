-- Seed the three mandatory billers, their services, fields and fee rules.
-- Uses NOT EXISTS guards so existing rows created by the demo/E2E script are not duplicated.

INSERT INTO biller (code, name, protocol_type, active)
VALUES
    ('ELECTROCO', 'ElectroCo', 'REST_JSON', TRUE),
    ('AQUACO',    'AquaCo',    'SOAP_XML',  TRUE),
    ('TOPUPNET',  'TopUpNet',  'REST_JSON', TRUE)
    ON CONFLICT (code) DO NOTHING;

-- ElectroCo / Electricity
INSERT INTO biller_service (biller_id, name, service_type, min_amount, max_amount, active)
SELECT b.id, 'Electricity', 'ELECTRICITY', 5.00, 10000.00, TRUE
FROM biller b
WHERE b.code = 'ELECTROCO'
  AND NOT EXISTS (
    SELECT 1 FROM biller_service bs
    WHERE bs.biller_id = b.id AND bs.service_type = 'ELECTRICITY'
);

INSERT INTO biller_service_field (biller_service_id, field_name, label, format, required)
SELECT bs.id, 'meterNumber', 'Meter number', '.*', TRUE
FROM biller_service bs
         JOIN biller b ON b.id = bs.biller_id
WHERE b.code = 'ELECTROCO' AND bs.service_type = 'ELECTRICITY'
  AND NOT EXISTS (
    SELECT 1 FROM biller_service_field f
    WHERE f.biller_service_id = bs.id AND f.field_name = 'meterNumber'
);

INSERT INTO fee_rule (biller_service_id, strategy_type, fixed_fee)
SELECT bs.id, 'FIXED', 2.50
FROM biller_service bs
         JOIN biller b ON b.id = bs.biller_id
WHERE b.code = 'ELECTROCO' AND bs.service_type = 'ELECTRICITY'
  AND NOT EXISTS (
    SELECT 1 FROM fee_rule r WHERE r.biller_service_id = bs.id
);

-- AquaCo / Water
INSERT INTO biller_service (biller_id, name, service_type, min_amount, max_amount, active)
SELECT b.id, 'Water', 'WATER', 5.00, 10000.00, TRUE
FROM biller b
WHERE b.code = 'AQUACO'
  AND NOT EXISTS (
    SELECT 1 FROM biller_service bs
    WHERE bs.biller_id = b.id AND bs.service_type = 'WATER'
);

INSERT INTO biller_service_field (biller_service_id, field_name, label, format, required)
SELECT bs.id, 'AccountNumber', 'Account number', '.*', TRUE
FROM biller_service bs
         JOIN biller b ON b.id = bs.biller_id
WHERE b.code = 'AQUACO' AND bs.service_type = 'WATER'
  AND NOT EXISTS (
    SELECT 1 FROM biller_service_field f
    WHERE f.biller_service_id = bs.id AND f.field_name = 'AccountNumber'
);

INSERT INTO fee_rule (biller_service_id, strategy_type, fixed_fee)
SELECT bs.id, 'FIXED', 2.50
FROM biller_service bs
         JOIN biller b ON b.id = bs.biller_id
WHERE b.code = 'AQUACO' AND bs.service_type = 'WATER'
  AND NOT EXISTS (
    SELECT 1 FROM fee_rule r WHERE r.biller_service_id = bs.id
);

-- TopUpNet / Mobile (FR-7: requires phoneNumber field)
INSERT INTO biller_service (biller_id, name, service_type, min_amount, max_amount, active)
SELECT b.id, 'Mobile', 'MOBILE', 5.00, 10000.00, TRUE
FROM biller b
WHERE b.code = 'TOPUPNET'
  AND NOT EXISTS (
    SELECT 1 FROM biller_service bs
    WHERE bs.biller_id = b.id AND bs.service_type = 'MOBILE'
);

INSERT INTO biller_service_field (biller_service_id, field_name, label, format, required)
SELECT bs.id, 'phoneNumber', 'Phone number', '.*', TRUE
FROM biller_service bs
         JOIN biller b ON b.id = bs.biller_id
WHERE b.code = 'TOPUPNET' AND bs.service_type = 'MOBILE'
  AND NOT EXISTS (
    SELECT 1 FROM biller_service_field f
    WHERE f.biller_service_id = bs.id AND f.field_name = 'phoneNumber'
);

INSERT INTO fee_rule (biller_service_id, strategy_type, percent_rate, min_fee)
SELECT bs.id, 'PERCENTAGE', 0.0150, 1.00
FROM biller_service bs
         JOIN biller b ON b.id = bs.biller_id
WHERE b.code = 'TOPUPNET' AND bs.service_type = 'MOBILE'
  AND NOT EXISTS (
    SELECT 1 FROM fee_rule r WHERE r.biller_service_id = bs.id
);