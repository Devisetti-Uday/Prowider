-- Idempotent initial seed data for services, providers, and provider-service mappings

INSERT INTO services (code, name, rotation_index) VALUES
    ('SERVICE_1', 'Service 1', 0),
    ('SERVICE_2', 'Service 2', 0),
    ('SERVICE_3', 'Service 3', 0)
ON CONFLICT (code) DO NOTHING;

INSERT INTO providers (name, email, monthly_quota, leads_received, active, subscription_status) VALUES
    ('Provider 1', 'provider1@prowider.example', 10, 0, TRUE, 'ACTIVE'),
    ('Provider 2', 'provider2@prowider.example', 10, 0, TRUE, 'ACTIVE'),
    ('Provider 3', 'provider3@prowider.example', 10, 0, TRUE, 'ACTIVE'),
    ('Provider 4', 'provider4@prowider.example', 10, 0, TRUE, 'ACTIVE'),
    ('Provider 5', 'provider5@prowider.example', 10, 0, TRUE, 'ACTIVE'),
    ('Provider 6', 'provider6@prowider.example', 10, 0, TRUE, 'ACTIVE'),
    ('Provider 7', 'provider7@prowider.example', 10, 0, TRUE, 'ACTIVE'),
    ('Provider 8', 'provider8@prowider.example', 10, 0, TRUE, 'ACTIVE')
ON CONFLICT (name) DO NOTHING;

-- Providers 1, 2, 3, 4 -> Service 1 and Service 3
INSERT INTO provider_services (provider_id, service_id)
SELECT p.id, s.id
FROM providers p
CROSS JOIN services s
WHERE p.name IN ('Provider 1', 'Provider 2', 'Provider 3', 'Provider 4')
  AND s.code IN ('SERVICE_1', 'SERVICE_3')
ON CONFLICT (provider_id, service_id) DO NOTHING;

-- Providers 5, 6, 7, 8 -> Service 2 and Service 3
INSERT INTO provider_services (provider_id, service_id)
SELECT p.id, s.id
FROM providers p
CROSS JOIN services s
WHERE p.name IN ('Provider 5', 'Provider 6', 'Provider 7', 'Provider 8')
  AND s.code IN ('SERVICE_2', 'SERVICE_3')
ON CONFLICT (provider_id, service_id) DO NOTHING;
