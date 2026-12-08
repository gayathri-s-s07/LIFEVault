CREATE DATABASE IF NOT EXISTS lifevault
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

-- Create a least-privilege application account separately for each environment.
-- Do not put database credentials in this script or commit production secrets.
