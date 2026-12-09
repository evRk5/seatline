INSERT INTO shows VALUES (1,'Opening night');
INSERT INTO inventory SELECT 1,'A'||i FROM generate_series(1,100) i;
