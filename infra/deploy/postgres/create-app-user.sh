#!/bin/bash
# Выполняется один раз, при создании пустой базы.
set -euo pipefail
psql -v ON_ERROR_STOP=1 -v password="$MEZUN_PASSWORD" --username postgres <<'SQL'
create role mezun login password :'password';
create database mezun owner mezun;
revoke connect on database mezun from public;
SQL
