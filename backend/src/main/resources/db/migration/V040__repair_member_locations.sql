-- V040__repair_member_locations.sql
-- Description: Put right member registration points that were stored with latitude and longitude swapped (#484)

UPDATE members m
SET registration_location = ST_FlipCoordinates(m.registration_location::geometry)::geography
FROM sectors s
WHERE s.id = m.sector_id
  AND ST_Distance(ST_FlipCoordinates(m.registration_location::geometry)::geography, s.center)
    < ST_Distance(m.registration_location, s.center);
