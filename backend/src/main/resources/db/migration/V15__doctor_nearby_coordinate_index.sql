-- The bounding-box filters constrain both numeric axes. btree_gist is installed by V1.
CREATE INDEX ix_doctors_nearby_coords_gist
    ON doctors USING gist (latitude, longitude)
    WHERE verification_status = 'VERIFIED'
      AND latitude IS NOT NULL
      AND longitude IS NOT NULL;