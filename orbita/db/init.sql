-- Создание пользователя и базы данных PostgreSQL для Orbita.
-- Выполни от имени администратора PostgreSQL (пользователь postgres):
--   pgAdmin: Tools > Query Tool, вставь и выполни;  или:  psql -U postgres -f db/init.sql
-- Таблицы приложение создаст само при первом запуске.
CREATE USER orbita WITH PASSWORD 'orbita';
CREATE DATABASE orbita OWNER orbita ENCODING 'UTF8';
