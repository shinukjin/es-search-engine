IF DB_ID('searchdb') IS NULL
BEGIN
    CREATE DATABASE searchdb COLLATE Korean_Wansung_CI_AS;
END
GO
