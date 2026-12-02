-- Lets searches for names ignore accents, so "nis" finds "Niš". unaccent ships with PostgreSQL
-- and is a trusted extension, so the owner of the database may enable it.
create extension if not exists unaccent;
