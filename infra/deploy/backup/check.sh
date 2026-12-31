#!/bin/sh
# Есть ли копия не старше 26 часов, и ушла ли она на другой сервер, если он задан.
fresh() { [ -n "$(find /backups -name "$1" -mmin -1560 | head -1)" ]; }
fresh 'mezun-*.tar.bin' && { [ -z "${OFFSITE_S3_BUCKET:-}" ] || fresh .offsite-sent; }
