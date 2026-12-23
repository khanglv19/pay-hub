#!/bin/bash
# Chạy một lần khi container Oracle khởi tạo dữ liệu lần đầu.
# PAYHUB_OWNER sở hữu bảng (Flyway dùng); PAYHUB_APP là user backend dùng khi chạy,
# chỉ có những quyền được cấp trong các file migration.
set -euo pipefail
: "${PAYHUB_OWNER_PASSWORD:?thiếu PAYHUB_OWNER_PASSWORD}"
: "${PAYHUB_APP_PASSWORD:?thiếu PAYHUB_APP_PASSWORD}"

sqlplus -s / as sysdba <<SQL
WHENEVER SQLERROR EXIT FAILURE
ALTER SESSION SET CONTAINER = FREEPDB1;
CREATE USER payhub_owner IDENTIFIED BY "${PAYHUB_OWNER_PASSWORD}" QUOTA UNLIMITED ON users DEFAULT TABLESPACE users;
GRANT CREATE SESSION, CREATE TABLE, CREATE SEQUENCE, CREATE VIEW TO payhub_owner;
CREATE USER payhub_app IDENTIFIED BY "${PAYHUB_APP_PASSWORD}" DEFAULT TABLESPACE users;
GRANT CREATE SESSION, ALTER SESSION TO payhub_app;
EXIT
SQL
