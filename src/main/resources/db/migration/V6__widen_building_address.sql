-- API 500 karaktere kadar adres kabul ediyor; 255 sinirinda kayit hata veriyordu.
ALTER TABLE building
    ALTER COLUMN address TYPE VARCHAR(500);
