-- ===========================================================================
-- 4. DEMO DATA (fictional people, example prices; do not use in production)
-- Rows are linked by natural keys (slug, sku...) instead of fixed ids, because
-- generated ids can differ. Existing rows are skipped, never overwritten.
-- ===========================================================================

-- Run after schema.sql, with psql.
\set ON_ERROR_STOP on
\connect pharmacy_db
BEGIN;

INSERT INTO categories (name, slug, description) VALUES
('Pain Relief',    'pain-relief',    'Painkillers and fever reducers'),
('Antibiotics',    'antibiotics',    'Treatments for bacterial infections'),
('Allergy',        'allergy',        'Antihistamines'),
('Respiratory',    'respiratory',    'Asthma and breathing treatments'),
('Digestive Care', 'digestive-care', 'Stomach and digestion treatments')
ON CONFLICT DO NOTHING;

INSERT INTO medicines (name, generic_name, strength, form, units_per_pack, description,
                       price, sku, requires_prescription, reorder_level, category_id)
SELECT v.name, v.generic_name, v.strength, v.form, v.units, v.description,
       v.price, v.sku, v.rx, v.reorder_level, c.id
FROM (VALUES
    ('Doliprane', 'Paracetamol', '500 mg',      'TABLET',   16, 'Pain and fever relief',         2.50, 'PAIN-DOL-500',  FALSE, 30, 'pain-relief'),
    ('Doliprane', 'Paracetamol', '1000 mg',     'TABLET',    8, 'Pain and fever relief',         2.80, 'PAIN-DOL-1000', FALSE, 30, 'pain-relief'),
    ('Advil',     'Ibuprofen',   '200 mg',      'TABLET',   20, 'Anti-inflammatory pain relief', 4.20, 'PAIN-ADV-200',  FALSE, 20, 'pain-relief'),
    ('Amoxil',    'Amoxicillin', '500 mg',      'CAPSULE',  12, 'Penicillin antibiotic',         6.90, 'ANTI-AMX-500',  TRUE,  15, 'antibiotics'),
    ('Amoxil',    'Amoxicillin', '125 mg/5 ml', 'SYRUP',    60, 'Penicillin antibiotic, 60 ml',  5.40, 'ANTI-AMX-125',  TRUE,  10, 'antibiotics'),
    ('Zyrtec',    'Cetirizine',  '10 mg',       'TABLET',   15, 'Allergy relief',                5.10, 'ALLG-ZYR-010',  FALSE, 15, 'allergy'),
    ('Ventolin',  'Salbutamol',  '100 mcg',     'INHALER', 200, 'Asthma reliever, 200 doses',    7.60, 'RESP-VEN-100',  TRUE,  10, 'respiratory'),
    ('Mopral',    'Omeprazole',  '20 mg',       'CAPSULE',  14, 'Reduces stomach acid',          8.30, 'DIGE-MOP-020',  TRUE,  10, 'digestive-care')
) AS v (name, generic_name, strength, form, units, description, price, sku, rx, reorder_level, category_slug)
JOIN categories c ON c.slug = v.category_slug
ON CONFLICT DO NOTHING;

-- Expiry dates are calculated from the day the script first runs.
-- DOL-A1 is already expired, to test that it cannot be sold.
-- AMX-A1 has one pack left and expires soon, to test a sale using two batches.
INSERT INTO medicine_batches (medicine_id, batch_number, expiry_date, quantity_received,
                              quantity_remaining, purchase_price, received_at)
SELECT m.id, v.batch_number, (CURRENT_DATE + v.expires_in)::date, v.received,
       v.remaining, v.purchase_price, now() - v.received_ago
FROM (VALUES
    ('PAIN-DOL-500',  'DOL-A1', INTERVAL '-10 days',   50,  12, 1.40, INTERVAL '18 months'),
    ('PAIN-DOL-500',  'DOL-A2', INTERVAL '14 months', 100, 100, 1.45, INTERVAL '1 month'),
    ('PAIN-DOL-1000', 'DOL-B1', INTERVAL '18 months',  80,  80, 1.60, INTERVAL '1 month'),
    ('PAIN-ADV-200',  'ADV-A1', INTERVAL '20 months',  60,  60, 2.50, INTERVAL '2 months'),
    ('ANTI-AMX-500',  'AMX-A1', INTERVAL '25 days',    40,   1, 4.10, INTERVAL '12 months'),
    ('ANTI-AMX-500',  'AMX-A2', INTERVAL '16 months',  50,  50, 4.20, INTERVAL '1 month'),
    ('ANTI-AMX-125',  'AMS-A1', INTERVAL '9 months',   30,  30, 3.20, INTERVAL '1 month'),
    ('ALLG-ZYR-010',  'ZYR-A1', INTERVAL '22 months',  40,  40, 3.00, INTERVAL '2 months'),
    ('RESP-VEN-100',  'VEN-A1', INTERVAL '12 months',  25,  25, 4.80, INTERVAL '1 month'),
    ('DIGE-MOP-020',  'MOP-A1', INTERVAL '15 months',  30,  30, 5.00, INTERVAL '1 month')
) AS v (sku, batch_number, expires_in, received, remaining, purchase_price, received_ago)
JOIN medicines m ON m.sku = v.sku
ON CONFLICT DO NOTHING;

INSERT INTO staff (first_name, last_name, email, role) VALUES
('Nadia', 'Berrada', 'nadia.berrada@example.com', 'ADMIN'),
('Karim', 'Tazi',    'karim.tazi@example.com',    'PHARMACIST'),
('Lina',  'Fassi',   'lina.fassi@example.com',    'CASHIER')
ON CONFLICT DO NOTHING;

INSERT INTO doctors (first_name, last_name, license_number, specialty, phone) VALUES
('Sara',   'Alami',   'DOC-10234', 'General Practice', '+1-202-555-0110'),
('Yassin', 'Bennani', 'DOC-20871', 'Pulmonology',      '+1-202-555-0127')
ON CONFLICT DO NOTHING;

-- patients has no unique key, so ON CONFLICT cannot detect duplicates here.
INSERT INTO patients (first_name, last_name, date_of_birth, phone)
SELECT v.first_name, v.last_name, v.date_of_birth, v.phone
FROM (VALUES
    ('Omar', 'Idrissi', DATE '1985-04-12', '+1-202-555-0153'),
    ('Jane', 'Smith',   DATE '1992-09-30', NULL)
) AS v (first_name, last_name, date_of_birth, phone)
WHERE NOT EXISTS (
    SELECT 1 FROM patients p
    WHERE p.first_name = v.first_name
      AND p.last_name = v.last_name
      AND p.date_of_birth = v.date_of_birth
);

-- One pending prescription, ready to dispense.
-- LIMIT 1 in case several patients share this name and birth date.
INSERT INTO prescriptions (prescription_number, doctor_id, patient_id, issued_date, valid_until)
SELECT 'RX-2026-0001', d.id, p.id, CURRENT_DATE - 2, (CURRENT_DATE + INTERVAL '3 months')::date
FROM doctors d
CROSS JOIN patients p
WHERE d.license_number = 'DOC-10234'
  AND p.first_name = 'Omar' AND p.last_name = 'Idrissi' AND p.date_of_birth = DATE '1985-04-12'
ORDER BY p.id
LIMIT 1
ON CONFLICT DO NOTHING;

-- Added only if this prescription has no items yet.
INSERT INTO prescription_items (prescription_id, prescribed_name, prescribed_dose,
                                prescribed_form, medicine_id, quantity_prescribed)
SELECT p.id, v.name, v.dose, v.form, m.id, v.quantity
FROM (VALUES
    ('Amoxil',    '500 mg', 'CAPSULE', 'ANTI-AMX-500', 3),
    ('Doliprane', '500 mg', 'TABLET',  'PAIN-DOL-500', 2)
) AS v (name, dose, form, sku, quantity)
JOIN medicines m     ON m.sku = v.sku
JOIN prescriptions p ON p.prescription_number = 'RX-2026-0001'
WHERE NOT EXISTS (SELECT 1 FROM prescription_items i WHERE i.prescription_id = p.id);

-- sales, sale_items and payments stay empty on purpose. Create them through
-- the API, so stock and dispensed quantities are updated in one transaction.

COMMIT;