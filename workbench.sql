-- Выполните в MySQL Workbench под администратором для локального MySQL 8.
-- Сохраните сгенерированный пароль из результата CREATE USER.
CREATE DATABASE IF NOT EXISTS investments CHARACTER SET utf8mb4;
CREATE USER IF NOT EXISTS 'investor'@'localhost' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, CREATE, REFERENCES ON investments.* TO 'investor'@'localhost';
