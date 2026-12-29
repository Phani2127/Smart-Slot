-- =============================================================================
-- V7: Seed Core Business Categories (Idempotent)
-- =============================================================================

INSERT INTO categories (name, slug, description, is_active)
VALUES
    ('Salon & Barber Shop', 'salon-barber',     'Haircuts, styling, grooming, and beard care services.', TRUE),
    ('Beauty Parlour',      'beauty-parlour',   'Facials, makeup, threading, waxing, and skincare.',     TRUE),
    ('Spa & Wellness',      'spa-wellness',     'Massages, aromatherapy, body treatments, and relaxation.', TRUE),
    ('Clinic',              'clinic',           'Medical consultations, dental, skin, and diagnostic visits.', TRUE),
    ('Gym & Fitness',       'gym-fitness',      'Personal training, physiotherapy, and fitness sessions.', TRUE),
    ('Other Services',      'other-services',   'Other appointment-based local businesses.',             TRUE)
ON CONFLICT (slug) DO NOTHING;
