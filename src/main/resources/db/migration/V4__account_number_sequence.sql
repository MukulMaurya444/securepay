-- V4: Generates unique account numbers for new signups.
-- Seed data already uses SP1000000001 and SP1000000002, so start after them.
CREATE SEQUENCE account_no_seq START WITH 1000000003 INCREMENT BY 1;